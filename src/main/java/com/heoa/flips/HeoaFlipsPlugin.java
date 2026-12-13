package com.heoa.flips;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.awt.event.KeyEvent;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.ScriptID;
import net.runelite.api.events.GameStateChanged;
import net.runelite.api.events.ItemContainerChanged;
import net.runelite.api.InventoryID;
import net.runelite.api.ItemContainer;
import net.runelite.api.Item;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.VarClientInt;
import net.runelite.api.VarClientStr;
import net.runelite.api.VarPlayer;
import net.runelite.api.Varbits;
import net.runelite.api.widgets.ComponentID;
import net.runelite.api.widgets.Widget;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.client.ui.overlay.OverlayManager;
import net.runelite.api.events.GrandExchangeOfferChanged;
import net.runelite.api.events.GameTick;
import net.runelite.api.events.ScriptPostFired;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.input.KeyListener;
import net.runelite.client.input.KeyManager;
import net.runelite.client.callback.ClientThread;
import net.runelite.client.game.ItemManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@PluginDescriptor(
    name = "Steezy Flips",
    description = "OSRS Grand Exchange market intelligence and flipping research.",
    tags = {"grandexchange", "prices", "flipping", "market"},
    configName = "heoa-flips",
    enabledByDefault = true,
    developerPlugin = true,
    internalName = "heoa_flips"
)
public class HeoaFlipsPlugin extends Plugin
{
    private static final int MAX_SESSION_FILLS = 100;
    private static final int MAX_HISTORY_SEED_ITEMS = 30;

    @Inject
    private Client client;

    @Inject
    private ClientToolbar clientToolbar;

    @Inject
    private OverlayManager overlayManager;

    @Inject
    private HeoaFlipsConfig config;

    @Inject
    private MarketDataClient marketDataClient;

    @Inject
    private ItemManager itemManager;

    @Inject
    private ConfigManager configManager;

    @Inject
    private KeyManager keyManager;

    @Inject
    private ClientThread clientThread;

    private final GeFillTracker fillTracker = new GeFillTracker();
    private final ProfitLossTracker profitLossTracker = new ProfitLossTracker();
    private final BuyLimitTracker buyLimitTracker = new BuyLimitTracker();
    private final MarketActivityAnalyzer activityAnalyzer = new MarketActivityAnalyzer();
    private final MarketTrendAnalyzer trendAnalyzer = new MarketTrendAnalyzer();
    private final OwnedItemTracker ownedItemTracker = new OwnedItemTracker();
    private final Deque<GeFillTracker.FillDelta> recentFills = new ArrayDeque<>();
    private final Set<Integer> ignoredRiskItems = new HashSet<>();
    private final Set<Integer> trendHistoryRequested = new HashSet<>();
    private final Deque<Integer> trendHistoryQueue = new ArrayDeque<>();

    private HeoaFlipsPanel panel;
    private NavigationButton navigationButton;
    private ScheduledExecutorService scheduler;
    private volatile Map<Integer, ItemMetadata> metadata = Collections.emptyMap();
    private volatile Map<Integer, MarketObservation> observations = Collections.emptyMap();
    private volatile Map<Integer, MarketVolumeObservation> hourlyVolumes = Collections.emptyMap();
    private volatile Map<Integer, MarketActivityAnalyzer.Signal> activitySignals = Collections.emptyMap();
    private volatile Map<Integer, Map<String, MarketTrendAnalyzer.Signal>> trendSignals = Collections.emptyMap();
    private volatile boolean mappingLoaded;
    private volatile boolean requestInFlight;
    private long lastOfferUiUpdateMillis;
    private long lastOwnedUiUpdateMillis;
    private boolean ownedContainersSeeded;
    private boolean trendHistoryFetchInFlight;
    private String loadedLedgerAccount;
    private volatile QuickSetTrade activeQuickSetTrade;
    private GeRecommendationOverlay geRecommendationOverlay;
    private final Map<Integer, String> activeOfferIdentities = new java.util.HashMap<>();
    private final Map<Integer, Long> activeOfferFirstSeenMillis = new java.util.HashMap<>();

    private final KeyListener quickSetKeyListener = new KeyListener()
    {
        @Override public void keyTyped(java.awt.event.KeyEvent event) { }

        @Override
        public void keyPressed(java.awt.event.KeyEvent event)
        {
            if (event.getKeyCode() == KeyEvent.VK_ENTER || !config.enableQuickSet())
            {
                return;
            }
            net.runelite.client.config.Keybind keybind = config.quickSetKeybind();
            if (keybind != null && keybind.matches(event))
            {
                clientThread.invokeLater(HeoaFlipsPlugin.this::applyQuickSet);
            }
        }

        @Override public void keyReleased(java.awt.event.KeyEvent event) { }
    };

    @Provides
    HeoaFlipsConfig provideConfig(ConfigManager configManager)
    {
        return configManager.getConfig(HeoaFlipsConfig.class);
    }

    @Override
    protected void startUp()
    {
        keyManager.registerKeyListener(quickSetKeyListener);
        geRecommendationOverlay = new GeRecommendationOverlay(client, () -> activeQuickSetTrade);
        overlayManager.add(geRecommendationOverlay);
        fillTracker.clear();
        profitLossTracker.clear();
        buyLimitTracker.clear();
        activityAnalyzer.clear();
        trendAnalyzer.clear();
        hourlyVolumes = Collections.emptyMap();
        trendSignals = Collections.emptyMap();
        ownedItemTracker.clear();
        ownedContainersSeeded = false;
        recentFills.clear();
        ignoredRiskItems.clear();
        trendHistoryRequested.clear();
        trendHistoryQueue.clear();
        trendHistoryFetchInFlight = false;
        seedExistingOffers();

        panel = new HeoaFlipsPanel();
        panel.setRefreshAction(this::refreshNow);
        panel.setItemIconProvider(itemId -> itemManager.getImage(itemId));
        panel.setStrategySettings(config.strategyTimeframe(), config.strategyRisk());
        panel.setStrategySettingsAction((timeframe, risk) ->
        {
            configManager.setConfiguration("heoa-flips", "strategyTimeframe", timeframe);
            configManager.setConfiguration("heoa-flips", "strategyRisk", risk);
        });
        panel.setProfitTimeframeAction(this::refreshProfitLoss);
        panel.setIgnoreRiskAction(itemId ->
        {
            ignoredRiskItems.add(itemId);
            refreshProfitLoss();
        });
        panel.setQuickSetAction(trade ->
        {
            activeQuickSetTrade = trade;
            panel.setSecondaryStatus("Active quick-entry: " + trade.getItemName()
                + " • buy " + String.format("%,d", trade.getBuyPrice())
                + " / sell " + String.format("%,d", trade.getSellPrice())
                + " • quantity " + String.format("%,d", trade.getBuyQuantity())
                + ". Open its GE offer and use the configured key.");
        });
        panel.setHistoryAction((itemId, lookback) -> marketDataClient.fetchTimeseries(itemId, lookback,
            points ->
            {
                HeoaFlipsPanel currentPanel = panel;
                if (currentPanel != null)
                {
                    ItemMetadata item = metadata.get(itemId);
                    currentPanel.showHistory(itemId,
                        item == null ? "Item " + itemId : item.getName(), lookback, points);
                }
            },
            error ->
            {
                HeoaFlipsPanel currentPanel = panel;
                if (currentPanel != null)
                {
                    currentPanel.showHistoryError(error);
                }
            }));
        panel.showRecentFills(new ArrayList<>(recentFills), metadata);
        panel.showActiveOffers(Collections.emptyList());
        panel.showOwnedItems(Collections.emptyList(), false, 0L);
        refreshProfitLoss();

        BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        navigationButton = NavigationButton.builder()
            .tooltip("Steezy Flips")
            .icon(icon)
            .priority(5)
            .panel(panel)
            .build();

        clientToolbar.addNavigation(navigationButton);
        updateMarketDataState();
    }

    @Override
    protected void shutDown()
    {
        keyManager.unregisterKeyListener(quickSetKeyListener);
        if (geRecommendationOverlay != null)
        {
            overlayManager.remove(geRecommendationOverlay);
            geRecommendationOverlay = null;
        }
        activeQuickSetTrade = null;
        stopScheduler();
        saveLedger();
        loadedLedgerAccount = null;
        fillTracker.clear();
        profitLossTracker.clear();
        activityAnalyzer.clear();
        trendAnalyzer.clear();
        trendSignals = Collections.emptyMap();
        ownedItemTracker.clear();
        ownedContainersSeeded = false;
        recentFills.clear();
        ignoredRiskItems.clear();
        trendHistoryRequested.clear();
        trendHistoryQueue.clear();
        trendHistoryFetchInFlight = false;
        buyLimitTracker.clear();
        if (navigationButton != null)
        {
            clientToolbar.removeNavigation(navigationButton);
            navigationButton = null;
        }
        panel = null;
        requestInFlight = false;
    }

    private void applyQuickSet()
    {
        HeoaFlipsPanel currentPanel = panel;
        QuickSetTrade trade = activeQuickSetTrade;
        if (currentPanel == null || trade == null || client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }

        long now = System.currentTimeMillis() / 1000L;
        if (now < trade.getObservedAtEpochSeconds()
            || now - trade.getObservedAtEpochSeconds() > 180L)
        {
            currentPanel.setSecondaryStatus("Quick-entry stopped: selected market recommendation is older than 3 minutes. Select a refreshed trade.");
            return;
        }

        Widget titleWidget = client.getWidget(ComponentID.CHATBOX_TITLE);
        Widget offerContainer = client.getWidget(ComponentID.GRAND_EXCHANGE_OFFER_CONTAINER);
        if (titleWidget == null || offerContainer == null || offerContainer.isHidden())
        {
            return;
        }

        int inputType = client.getVarcIntValue(VarClientInt.INPUT_TYPE);
        if (inputType != 7 && inputType != 30)
        {
            return;
        }

        int currentItemId = client.getVarpValue(VarPlayer.CURRENT_GE_ITEM);
        if (currentItemId != trade.getItemId())
        {
            currentPanel.setSecondaryStatus("Quick-entry not used: the open GE item does not match the active Steezy recommendation.");
            return;
        }

        String prompt = titleWidget.getText() == null ? "" : titleWidget.getText().trim();
        long value;
        if ("How many do you wish to buy?".equals(prompt))
        {
            value = trade.getBuyQuantity();
        }
        else if ("How many do you wish to sell?".equals(prompt))
        {
            value = Math.min(getInventoryQuantity(trade.getItemId()), trade.getBuyQuantity());
            if (value <= 0L)
            {
                currentPanel.setSecondaryStatus("Quick-entry stopped: no matching items are currently in your inventory to sell.");
                return;
            }
        }
        else if ("Set a price for each item:".equals(prompt))
        {
            Widget offerTypeWidget = offerContainer.getChild(20);
            String offerType = offerTypeWidget == null || offerTypeWidget.getText() == null
                ? "" : offerTypeWidget.getText().trim();
            int side = client.getVarbitValue(Varbits.GE_OFFER_CREATION_TYPE);
            if (side == 0 && "Buy offer".equals(offerType))
            {
                value = trade.getBuyPrice();
            }
            else if (side == 1 && "Sell offer".equals(offerType))
            {
                value = trade.getSellPrice();
            }
            else
            {
                return;
            }
        }
        else
        {
            return;
        }

        if (value <= 0L)
        {
            return;
        }
        Widget inputWidget = client.getWidget(ComponentID.CHATBOX_FULL_INPUT);
        if (inputWidget == null)
        {
            return;
        }

        String numericValue = Long.toString(value);
        inputWidget.setText(numericValue + "*");
        client.setVarcStrValue(VarClientStr.INPUT_TEXT, numericValue);
        currentPanel.setSecondaryStatus("Entered " + String.format("%,d", value)
            + " for " + trade.getItemName() + ". Review it carefully, then confirm the offer yourself.");
    }

    private long getInventoryQuantity(int itemId)
    {
        ItemContainer inventory = client.getItemContainer(InventoryID.INVENTORY);
        if (inventory == null)
        {
            return 0L;
        }
        long quantity = 0L;
        for (Item item : inventory.getItems())
        {
            if (item != null && item.getId() == itemId && item.getQuantity() > 0)
            {
                quantity += item.getQuantity();
            }
        }
        return quantity;
    }

    private void seedExistingOffers()
    {
        if (client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }
        GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
        if (offers == null)
        {
            return;
        }
        for (int slot = 0; slot < offers.length; slot++)
        {
            GeFillTracker.OfferSnapshot snapshot = toSnapshot(offers[slot]);
            if (snapshot != null)
            {
                fillTracker.seed(slot, snapshot);
            }
        }
    }

    @Subscribe
    public void onGrandExchangeOfferChanged(GrandExchangeOfferChanged event)
    {
        ensureLedgerLoaded();
        if (event == null || event.getOffer() == null)
        {
            return;
        }
        GeFillTracker.OfferSnapshot snapshot = toSnapshot(event.getOffer());
        if (snapshot == null)
        {
            return;
        }

        GeFillTracker.FillDelta fill = fillTracker.observe(
            event.getSlot(), snapshot, System.currentTimeMillis());
        if (fill != null)
        {
            ItemMetadata filledItem = metadata.get(fill.getItemId());
            profitLossTracker.record(fill, filledItem == null ? null : filledItem.getName());
            if (fill.getSide() == GeFillTracker.Side.BUY)
            {
                buyLimitTracker.record(fill.getItemId(), fill.getQuantity(), fill.getObservedAtEpochMillis());
            }
            saveLedger();
            refreshProfitLoss();
            recentFills.addLast(fill);
            while (recentFills.size() > MAX_SESSION_FILLS)
            {
                recentFills.removeFirst();
            }
            if (panel != null)
            {
                panel.showRecentFills(new ArrayList<>(recentFills), metadata);
            }
        }
        refreshActiveOfferReviews();
        refreshCapitalSnapshot();
    }

    /**
     * When the GE item-search interface is built, seed its result list with the
     * currently selected Steezy recommendation. This gives the player a single
     * obvious item to click instead of requiring a manual name search.
     *
     * The client still requires the player to click the result and confirm any offer.
     */
    @Subscribe
    public void onScriptPostFired(ScriptPostFired event)
    {
        if (event == null || event.getScriptId() != ScriptID.GE_ITEM_SEARCH)
        {
            return;
        }

        QuickSetTrade trade = activeQuickSetTrade;
        if (trade == null || client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }

        long now = System.currentTimeMillis() / 1000L;
        if (trade.getObservedAtEpochSeconds() <= 0L
            || now < trade.getObservedAtEpochSeconds()
            || now - trade.getObservedAtEpochSeconds() > 180L
            || trade.getItemId() <= 0 || trade.getItemId() > 65535)
        {
            return;
        }

        // The GE search result API accepts item IDs as shorts (unsigned IDs are
        // represented by their low 16 bits, matching the client protocol).
        client.setGeSearchResultIndex(0);
        client.setGeSearchResultIds(new short[] {(short) trade.getItemId()});
        client.setGeSearchResultCount(1);
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        ensureLedgerLoaded();
        if (!ownedContainersSeeded && client.getGameState() == GameState.LOGGED_IN)
        {
            seedOwnedContainers();
        }
        long now = System.currentTimeMillis();
        if (now - lastOfferUiUpdateMillis >= 1000L)
        {
            lastOfferUiUpdateMillis = now;
            refreshActiveOfferReviews();
        }
        if (now - lastOwnedUiUpdateMillis >= 5000L)
        {
            lastOwnedUiUpdateMillis = now;
            refreshOwnedItemReviews();
            refreshCapitalSnapshot();
        }
    }

    private void refreshActiveOfferReviews()
    {
        HeoaFlipsPanel currentPanel = panel;
        if (currentPanel == null)
        {
            return;
        }

        GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
        List<ActiveOfferReview> reviews = new ArrayList<>();
        Set<Integer> activeSlots = new HashSet<>();
        long nowMillis = System.currentTimeMillis();
        if (offers != null)
        {
            long now = nowMillis / 1000L;
            for (int slot = 0; slot < offers.length; slot++)
            {
                GrandExchangeOffer offer = offers[slot];
                if (offer == null)
                {
                    continue;
                }

                OfferAdvisor.Side side;
                ActiveOfferReview.State reviewState = ActiveOfferReview.State.ACTIVE;
                if (offer.getState() == GrandExchangeOfferState.BUYING
                    || offer.getState() == GrandExchangeOfferState.BOUGHT
                    || offer.getState() == GrandExchangeOfferState.CANCELLED_BUY)
                {
                    side = OfferAdvisor.Side.BUY;
                    if (offer.getState() == GrandExchangeOfferState.BOUGHT)
                        reviewState = ActiveOfferReview.State.COMPLETED;
                    else if (offer.getState() == GrandExchangeOfferState.CANCELLED_BUY)
                        reviewState = ActiveOfferReview.State.CANCELLED;
                }
                else if (offer.getState() == GrandExchangeOfferState.SELLING
                    || offer.getState() == GrandExchangeOfferState.SOLD
                    || offer.getState() == GrandExchangeOfferState.CANCELLED_SELL)
                {
                    side = OfferAdvisor.Side.SELL;
                    if (offer.getState() == GrandExchangeOfferState.SOLD)
                        reviewState = ActiveOfferReview.State.COMPLETED;
                    else if (offer.getState() == GrandExchangeOfferState.CANCELLED_SELL)
                        reviewState = ActiveOfferReview.State.CANCELLED;
                }
                else
                {
                    continue;
                }

                int itemId = offer.getItemId();
                activeSlots.add(slot);
                String identity = itemId + ":" + side.name() + ":" + offer.getPrice() + ":" + reviewState.name();
                String previousIdentity = activeOfferIdentities.put(slot, identity);
                if (!identity.equals(previousIdentity))
                {
                    activeOfferFirstSeenMillis.put(slot, nowMillis);
                }
                long firstSeen = activeOfferFirstSeenMillis.getOrDefault(slot, nowMillis);
                long ageSeconds = Math.max(0L, (nowMillis - firstSeen) / 1000L);
                ItemMetadata item = metadata.get(itemId);
                OfferAdvisor.Advice advice = OfferAdvisor.evaluate(
                    itemId, side, offer.getPrice(), observations.get(itemId),
                    activitySignals.get(itemId), now);
                reviews.add(new ActiveOfferReview(slot, itemId,
                    item == null ? "Item " + itemId : item.getName(),
                    side, offer.getPrice(), offer.getTotalQuantity(),
                    offer.getQuantitySold(), ageSeconds, reviewState, advice));
            }
        }
        activeOfferIdentities.keySet().removeIf(slot -> !activeSlots.contains(slot));
        activeOfferFirstSeenMillis.keySet().removeIf(slot -> !activeSlots.contains(slot));
        currentPanel.showActiveOffers(reviews);
    }

    private void seedOwnedContainers()
    {
        ItemContainer inventory = client.getItemContainer(InventoryID.INVENTORY);
        ItemContainer equipment = client.getItemContainer(InventoryID.EQUIPMENT);
        if (inventory != null)
        {
            updateOwnedContainer(OwnedItemTracker.Kind.INVENTORY, inventory.getItems());
        }
        if (equipment != null)
        {
            updateOwnedContainer(OwnedItemTracker.Kind.EQUIPMENT, equipment.getItems());
        }
        ownedContainersSeeded = inventory != null || equipment != null;
        refreshOwnedItemReviews();
        refreshCapitalSnapshot();
    }

    @Subscribe
    public void onItemContainerChanged(ItemContainerChanged event)
    {
        if (event == null || event.getItemContainer() == null)
        {
            return;
        }
        int containerId = event.getContainerId();
        if (containerId == InventoryID.INVENTORY.getId())
        {
            updateOwnedContainer(OwnedItemTracker.Kind.INVENTORY, event.getItemContainer().getItems());
            ownedContainersSeeded = true;
        }
        else if (containerId == InventoryID.EQUIPMENT.getId())
        {
            updateOwnedContainer(OwnedItemTracker.Kind.EQUIPMENT, event.getItemContainer().getItems());
            ownedContainersSeeded = true;
        }
        else if (containerId == InventoryID.BANK.getId())
        {
            updateOwnedContainer(OwnedItemTracker.Kind.BANK, event.getItemContainer().getItems());
        }
        refreshOwnedItemReviews();
        refreshCapitalSnapshot();
    }

    @Subscribe
    public void onGameStateChanged(GameStateChanged event)
    {
        if (event != null && event.getGameState() == GameState.LOGIN_SCREEN)
        {
            saveLedger();
            loadedLedgerAccount = null;
            profitLossTracker.clear();
            buyLimitTracker.clear();
            ignoredRiskItems.clear();
            ownedItemTracker.clear();
            ownedContainersSeeded = false;
            refreshOwnedItemReviews();
        }
    }

    private void updateOwnedContainer(OwnedItemTracker.Kind kind, Item[] items)
    {
        Map<Integer, Integer> quantities = new java.util.HashMap<>();
        if (items != null)
        {
            for (Item item : items)
            {
                if (item == null || item.getId() <= 0 || item.getQuantity() <= 0)
                {
                    continue;
                }
                int current = quantities.getOrDefault(item.getId(), 0);
                int quantity = item.getQuantity();
                quantities.put(item.getId(), Integer.MAX_VALUE - current < quantity
                    ? Integer.MAX_VALUE : current + quantity);
            }
        }
        ownedItemTracker.update(kind, quantities, System.currentTimeMillis());
    }



    private void refreshCapitalSnapshot()
    {
        HeoaFlipsPanel currentPanel = panel;
        if (currentPanel == null || client.getGameState() != GameState.LOGGED_IN)
        {
            return;
        }
        long availableGp = Math.max(0, ownedItemTracker.getCombinedQuantities().getOrDefault(995, 0));
        int freeSlots = 0;
        GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
        if (offers != null)
        {
            for (GrandExchangeOffer offer : offers)
            {
                if (offer == null || offer.getState() == GrandExchangeOfferState.EMPTY)
                {
                    freeSlots++;
                }
            }
        }
        Map<Integer, Long> pendingBuys = new java.util.HashMap<>();
        if (offers != null)
        {
            for (GrandExchangeOffer offer : offers)
            {
                if (offer != null && offer.getState() == GrandExchangeOfferState.BUYING
                    && offer.getItemId() > 0)
                {
                    long remaining = Math.max(0, offer.getTotalQuantity() - offer.getQuantitySold());
                    pendingBuys.merge(offer.getItemId(), remaining,
                        (left, right) -> Long.MAX_VALUE - left < right ? Long.MAX_VALUE : left + right);
                }
            }
        }
        long now = System.currentTimeMillis();
        Map<Integer, Integer> remainingLimits = new java.util.HashMap<>();
        for (ItemMetadata item : metadata.values())
        {
            long remaining = buyLimitTracker.getRemainingAllowance(item.getBuyLimit(), item.getId(),
                pendingBuys.getOrDefault(item.getId(), 0L), now);
            remainingLimits.put(item.getId(), (int) Math.min(Integer.MAX_VALUE, remaining));
        }
        currentPanel.setCapitalSnapshot(availableGp, freeSlots, ownedItemTracker.hasBankSnapshot(),
            remainingLimits, buyLimitTracker.isHistoryReady(now));
    }

    private void ensureLedgerLoaded()
    {
        if (client.getGameState() != GameState.LOGGED_IN || client.getLocalPlayer() == null)
        {
            return;
        }
        String account = client.getLocalPlayer().getName();
        if (account == null || account.trim().isEmpty() || account.equals(loadedLedgerAccount))
        {
            return;
        }
        saveLedger();
        profitLossTracker.clear();
        buyLimitTracker.clear();
        String safeAccount = account.toLowerCase(java.util.Locale.ROOT)
            .replaceAll("[^a-z0-9_-]", "_");
        File ledger = new File(new File(System.getProperty("user.home"), ".runelite/heoa-flips"),
            "ledger_" + safeAccount + ".properties");
        File buyLimitFile = new File(new File(System.getProperty("user.home"), ".runelite/heoa-flips"),
            "buy_limits_" + safeAccount + ".properties");
        try
        {
            buyLimitTracker.loadFrom(buyLimitFile, System.currentTimeMillis());
        }
        catch (IOException ex)
        {
            System.err.println("Steezy Flips: could not read local buy-limit history: " + ex.getMessage());
            buyLimitTracker.startTracking(System.currentTimeMillis());
        }
        try
        {
            if (ledger.isFile())
            {
                boolean loaded = profitLossTracker.loadFrom(ledger);
                if (!loaded)
                {
                    System.err.println("Steezy Flips: local ledger was invalid; starting a clean ledger for this account.");
                }
            }
        }
        catch (IOException ex)
        {
            System.err.println("Steezy Flips: could not read local ledger: " + ex.getMessage());
        }
        loadedLedgerAccount = account;
        saveLedger();
        refreshProfitLoss();
    }

    private void saveLedger()
    {
        if (loadedLedgerAccount == null || loadedLedgerAccount.trim().isEmpty())
        {
            return;
        }
        String safeAccount = loadedLedgerAccount.toLowerCase(java.util.Locale.ROOT)
            .replaceAll("[^a-z0-9_-]", "_");
        File ledger = new File(new File(System.getProperty("user.home"), ".runelite/heoa-flips"),
            "ledger_" + safeAccount + ".properties");
        try
        {
            profitLossTracker.saveTo(ledger);
        }
        catch (IOException ex)
        {
            System.err.println("Steezy Flips: could not save local profit ledger: " + ex.getMessage());
        }
        File buyLimitFile = new File(new File(System.getProperty("user.home"), ".runelite/heoa-flips"),
            "buy_limits_" + safeAccount + ".properties");
        try
        {
            buyLimitTracker.saveTo(buyLimitFile);
        }
        catch (IOException ex)
        {
            System.err.println("Steezy Flips: could not save local buy-limit history: " + ex.getMessage());
        }
    }

    private void refreshProfitLoss()
    {
        HeoaFlipsPanel currentPanel = panel;
        if (currentPanel == null)
        {
            return;
        }
        long nowMillis = System.currentTimeMillis();
        long timeframeMillis = currentPanel.getProfitTimeframeMillis();
        Map<Integer, Long> sellPrices = new java.util.HashMap<>();
        long nowSeconds = nowMillis / 1000L;
        for (Map.Entry<Integer, MarketObservation> entry : observations.entrySet())
        {
            MarketObservation observation = entry.getValue();
            if (observation != null && observation.isSellFresh(nowSeconds)
                && observation.getInstantSellPrice() != null && observation.getInstantSellPrice() > 0L)
            {
                sellPrices.put(entry.getKey(), observation.getInstantSellPrice());
            }
        }
        Map<Integer, String> itemNames = new java.util.HashMap<>();
        for (Map.Entry<Integer, ItemMetadata> entry : metadata.entrySet())
            if (entry.getValue() != null) itemNames.put(entry.getKey(), entry.getValue().getName());
        ProfitLossTracker.Snapshot snapshot = profitLossTracker.snapshot(nowMillis, timeframeMillis, sellPrices, itemNames);
        currentPanel.showProfitLoss(snapshot, !sellPrices.isEmpty());
        ProfitLossTracker.Snapshot hourly = profitLossTracker.snapshot(nowMillis, TimeUnit.HOURS.toMillis(1), sellPrices, itemNames);
        ProfitLossTracker.Snapshot threeHours = profitLossTracker.snapshot(nowMillis, TimeUnit.HOURS.toMillis(3), sellPrices, itemNames);
        currentPanel.showHourlyPerformance(hourly.getRealizedNetGp(), hourly.getRealizedFillCount(),
            threeHours.getRealizedNetGp(), threeHours.getRealizedFillCount());
        List<PositionRiskAdvisor.Alert> riskAlerts = PositionRiskAdvisor.evaluate(
            profitLossTracker.getOpenPositions(), sellPrices);
        riskAlerts.removeIf(alert -> ignoredRiskItems.contains(alert.getItemId()));
        currentPanel.showRiskAlerts(riskAlerts, metadata);
    }

    private void refreshOwnedItemReviews()
    {
        HeoaFlipsPanel currentPanel = panel;
        if (currentPanel == null)
        {
            return;
        }

        long now = System.currentTimeMillis() / 1000L;
        List<OwnedItemReview> reviews = new ArrayList<>();
        for (Map.Entry<Integer, Integer> entry : ownedItemTracker.getCombinedQuantities().entrySet())
        {
            int itemId = entry.getKey();
            int quantity = entry.getValue();
            ItemMetadata item = metadata.get(itemId);
            MarketObservation observation = observations.get(itemId);
            boolean fresh = observation != null && observation.isSellFresh(now)
                && observation.getInstantSellPrice() != null && observation.getInstantSellPrice() > 0L;
            Long sellReference = fresh ? observation.getInstantSellPrice() : null;
            Long estimatedNet = null;
            long age = observation == null ? Long.MAX_VALUE : observation.getSellAgeSeconds(now);
            if (fresh)
            {
                long netPerItem = Math.max(0L, sellReference - MarketMath.calculateTax(sellReference, item == null ? null : item.getName()));
                estimatedNet = quantity > 0 && netPerItem > Long.MAX_VALUE / quantity
                    ? Long.MAX_VALUE : netPerItem * quantity;
            }
            reviews.add(new OwnedItemReview(itemId,
                item == null ? "Item " + itemId : item.getName(),
                quantity, sellReference, estimatedNet, age));
        }
        reviews.sort((left, right) ->
        {
            long leftValue = left.getEstimatedNetValue() == null ? -1L : left.getEstimatedNetValue();
            long rightValue = right.getEstimatedNetValue() == null ? -1L : right.getEstimatedNetValue();
            return Long.compare(rightValue, leftValue);
        });
        currentPanel.showOwnedItems(reviews, ownedItemTracker.hasBankSnapshot(),
            ownedItemTracker.getBankSnapshotAtMillis());
    }

    private static GeFillTracker.OfferSnapshot toSnapshot(GrandExchangeOffer offer)
    {
        if (offer == null)
        {
            return null;
        }
        GrandExchangeOfferState state = offer.getState();
        if (state == GrandExchangeOfferState.EMPTY)
        {
            return new GeFillTracker.OfferSnapshot(offer.getItemId(), offer.getPrice(),
                offer.getTotalQuantity(), offer.getQuantitySold(), offer.getSpent(),
                GeFillTracker.Side.BUY, false);
        }

        GeFillTracker.Side side;
        switch (state)
        {
            case BUYING:
            case BOUGHT:
            case CANCELLED_BUY:
                side = GeFillTracker.Side.BUY;
                break;
            case SELLING:
            case SOLD:
            case CANCELLED_SELL:
                side = GeFillTracker.Side.SELL;
                break;
            default:
                return null;
        }

        return new GeFillTracker.OfferSnapshot(offer.getItemId(), offer.getPrice(),
            offer.getTotalQuantity(), offer.getQuantitySold(), offer.getSpent(), side, true);
    }

    private void seedHistoricalTrends()
    {
        if (panel == null || !config.enableMarketData() || metadata.isEmpty() || observations.isEmpty())
        {
            return;
        }
        List<OpportunitySeed> candidates = new ArrayList<>();
        long now = System.currentTimeMillis() / 1000L;
        for (MarketObservation observation : observations.values())
        {
            if (observation == null || !observation.isBuyFresh(now) || !observation.isSellFresh(now)
                || observation.getInstantBuyPrice() == null || observation.getInstantSellPrice() == null)
            {
                continue;
            }
            ItemMetadata item = metadata.get(observation.getItemId());
            long net = MarketMath.calculateNetProfit(observation.getInstantSellPrice(),
                observation.getInstantBuyPrice(), item == null ? null : item.getName());
            if (net > 0L && !trendHistoryRequested.contains(observation.getItemId()))
            {
                candidates.add(new OpportunitySeed(observation.getItemId(), net));
            }
        }
        candidates.sort((left, right) -> Long.compare(right.netPerItem, left.netPerItem));
        for (OpportunitySeed candidate : candidates)
        {
            if (trendHistoryRequested.size() >= MAX_HISTORY_SEED_ITEMS)
            {
                break;
            }
            if (trendHistoryRequested.add(candidate.itemId))
            {
                trendHistoryQueue.addLast(candidate.itemId);
            }
        }
        startNextTrendHistorySeed();
    }

    private void startNextTrendHistorySeed()
    {
        if (trendHistoryFetchInFlight || trendHistoryQueue.isEmpty() || panel == null
            || !config.enableMarketData())
        {
            return;
        }
        Integer itemId = trendHistoryQueue.pollFirst();
        if (itemId == null)
        {
            return;
        }
        trendHistoryFetchInFlight = true;
        marketDataClient.fetchTimeseries(itemId, "7d", points ->
        {
            trendAnalyzer.seedHourlyHistory(itemId, points);
            fetchShortTrendHistory(itemId);
        }, error -> fetchShortTrendHistory(itemId));
    }

    private void fetchShortTrendHistory(int itemId)
    {
        if (panel == null || !config.enableMarketData())
        {
            trendHistoryFetchInFlight = false;
            return;
        }
        marketDataClient.fetchTimeseries(itemId, "24h", points ->
        {
            trendAnalyzer.seedFiveMinuteHistory(itemId, points);
            completeTrendHistorySeed();
        }, error -> completeTrendHistorySeed());
    }

    private void completeTrendHistorySeed()
    {
        trendHistoryFetchInFlight = false;
        refreshTrendSignals();
        HeoaFlipsPanel currentPanel = panel;
        if (currentPanel != null && config.enableMarketData())
        {
            currentPanel.showData(metadata, observations, activitySignals, trendSignals, hourlyVolumes);
        }
        startNextTrendHistorySeed();
    }

    private static final class OpportunitySeed
    {
        private final int itemId;
        private final long netPerItem;

        private OpportunitySeed(int itemId, long netPerItem)
        {
            this.itemId = itemId;
            this.netPerItem = netPerItem;
        }
    }

    private void refreshTrendSignals()
    {
        Map<Integer, Map<String, MarketTrendAnalyzer.Signal>> updated = new java.util.HashMap<>();
        for (Integer itemId : metadata.keySet())
        {
            updated.put(itemId, trendAnalyzer.getSignals(itemId));
        }
        trendSignals = Collections.unmodifiableMap(updated);
    }

    private void finishMarketRefresh(boolean partial)
    {
        requestInFlight = false;
        if (panel != null && config.enableMarketData())
        {
            panel.showData(metadata, observations, activitySignals, trendSignals, hourlyVolumes);
            refreshOwnedItemReviews();
            refreshProfitLoss();
            if (partial)
            {
                panel.setSecondaryStatus("Some trend data could not refresh; using the last valid observations.");
            }
            seedHistoricalTrends();
        }
    }

    @Subscribe
    public void onConfigChanged(ConfigChanged event)
    {
        if ("heoa-flips".equals(event.getGroup()) && "enableMarketData".equals(event.getKey()))
        {
            updateMarketDataState();
        }
    }

    private void updateMarketDataState()
    {
        if (config.enableMarketData())
        {
            startScheduler();
        }
        else
        {
            stopScheduler();
            activitySignals = Collections.emptyMap();
            trendSignals = Collections.emptyMap();
            observations = Collections.emptyMap();
            hourlyVolumes = Collections.emptyMap();
            activityAnalyzer.clear();
            trendAnalyzer.clear();
            if (panel != null)
            {
                panel.setDisabled();
            }
        }
    }

    private synchronized void startScheduler()
    {
        if (scheduler != null && !scheduler.isShutdown())
        {
            refreshNow();
            return;
        }

        scheduler = Executors.newSingleThreadScheduledExecutor(runnable ->
        {
            Thread thread = new Thread(runnable, "heoa-flips-market-refresh");
            thread.setDaemon(true);
            return thread;
        });

        scheduler.scheduleAtFixedRate(this::refreshNow, 0, 60, TimeUnit.SECONDS);
    }

    private synchronized void stopScheduler()
    {
        if (scheduler != null)
        {
            scheduler.shutdownNow();
            scheduler = null;
        }
    }

    private synchronized void refreshNow()
    {
        if (!config.enableMarketData() || requestInFlight)
        {
            return;
        }

        requestInFlight = true;
        if (panel != null)
        {
            panel.setLoading();
        }

        if (!mappingLoaded)
        {
            marketDataClient.fetchMapping(result ->
            {
                if (!config.enableMarketData())
                {
                    requestInFlight = false;
                    return;
                }
                metadata = result;
                mappingLoaded = true;
                requestLatest();
            }, error ->
            {
                requestInFlight = false;
                if (panel != null && config.enableMarketData())
                {
                    panel.setError(error);
                }
            });
        }
        else
        {
            requestLatest();
        }
    }

    private void requestLatest()
    {
        if (!config.enableMarketData())
        {
            requestInFlight = false;
            return;
        }

        marketDataClient.fetchLatest(result ->
        {
            observations = result;
            if (!config.enableMarketData())
            {
                requestInFlight = false;
                return;
            }

            marketDataClient.fetchFiveMinuteVolume(volumeResult ->
            {
                if (!config.enableMarketData())
                {
                    requestInFlight = false;
                    return;
                }
                Map<Integer, MarketActivityAnalyzer.Signal> updatedSignals = new java.util.HashMap<>();
                for (MarketVolumeObservation volume : volumeResult.values())
                {
                    updatedSignals.put(volume.getItemId(), activityAnalyzer.observe(volume));
                    trendAnalyzer.observeFiveMinute(volume);
                }
                activitySignals = Collections.unmodifiableMap(updatedSignals);

                marketDataClient.fetchOneHourVolume(hourResult ->
                {
                    hourlyVolumes = hourResult;
                    if (config.enableMarketData())
                    {
                        for (MarketVolumeObservation volume : hourResult.values())
                        {
                            trendAnalyzer.observeHourly(volume);
                        }
                        refreshTrendSignals();
                    }
                    finishMarketRefresh(false);
                }, hourError ->
                {
                    refreshTrendSignals();
                    finishMarketRefresh(true);
                });
            }, volumeError ->
            {
                refreshTrendSignals();
                finishMarketRefresh(true);
            });
        }, error ->
        {
            requestInFlight = false;
            if (panel != null && config.enableMarketData())
            {
                panel.setError(error);
            }
        });
    }
}
