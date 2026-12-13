package com.heoa.flips;

import com.google.inject.Provides;
import java.awt.image.BufferedImage;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import javax.inject.Inject;
import net.runelite.api.Client;
import net.runelite.api.GameState;
import net.runelite.api.GrandExchangeOffer;
import net.runelite.api.GrandExchangeOfferState;
import net.runelite.api.events.GrandExchangeOfferChanged;
import net.runelite.api.events.GameTick;
import net.runelite.client.config.ConfigManager;
import net.runelite.client.eventbus.Subscribe;
import net.runelite.client.events.ConfigChanged;
import net.runelite.client.plugins.Plugin;
import net.runelite.client.plugins.PluginDescriptor;
import net.runelite.client.ui.ClientToolbar;
import net.runelite.client.ui.NavigationButton;

@PluginDescriptor(
    name = "Heoa-Flips",
    description = "OSRS Grand Exchange market intelligence and flipping research.",
    tags = {"grandexchange", "prices", "flipping", "market"},
    configName = "heoa-flips",
    enabledByDefault = true,
    internalName = "heoa_flips"
)
public class HeoaFlipsPlugin extends Plugin
{
    private static final int MAX_SESSION_FILLS = 100;

    @Inject
    private Client client;

    @Inject
    private ClientToolbar clientToolbar;

    @Inject
    private HeoaFlipsConfig config;

    @Inject
    private MarketDataClient marketDataClient;

    private final GeFillTracker fillTracker = new GeFillTracker();
    private final MarketActivityAnalyzer activityAnalyzer = new MarketActivityAnalyzer();
    private final Deque<GeFillTracker.FillDelta> recentFills = new ArrayDeque<>();

    private HeoaFlipsPanel panel;
    private NavigationButton navigationButton;
    private ScheduledExecutorService scheduler;
    private volatile Map<Integer, ItemMetadata> metadata = Collections.emptyMap();
    private volatile Map<Integer, MarketObservation> observations = Collections.emptyMap();
    private volatile Map<Integer, MarketActivityAnalyzer.Signal> activitySignals = Collections.emptyMap();
    private volatile boolean mappingLoaded;
    private volatile boolean requestInFlight;
    private long lastOfferUiUpdateMillis;

    @Provides
    HeoaFlipsConfig provideConfig(ConfigManager configManager)
    {
        return configManager.getConfig(HeoaFlipsConfig.class);
    }

    @Override
    protected void startUp()
    {
        fillTracker.clear();
        activityAnalyzer.clear();
        recentFills.clear();
        seedExistingOffers();

        panel = new HeoaFlipsPanel();
        panel.setRefreshAction(this::refreshNow);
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

        BufferedImage icon = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        navigationButton = NavigationButton.builder()
            .tooltip("Heoa-Flips")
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
        stopScheduler();
        fillTracker.clear();
        activityAnalyzer.clear();
        recentFills.clear();
        if (navigationButton != null)
        {
            clientToolbar.removeNavigation(navigationButton);
            navigationButton = null;
        }
        panel = null;
        requestInFlight = false;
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
    }

    @Subscribe
    public void onGameTick(GameTick event)
    {
        long now = System.currentTimeMillis();
        if (now - lastOfferUiUpdateMillis >= 1000L)
        {
            lastOfferUiUpdateMillis = now;
            refreshActiveOfferReviews();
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
        if (offers != null)
        {
            long now = System.currentTimeMillis() / 1000L;
            for (int slot = 0; slot < offers.length; slot++)
            {
                GrandExchangeOffer offer = offers[slot];
                if (offer == null)
                {
                    continue;
                }

                OfferAdvisor.Side side;
                if (offer.getState() == GrandExchangeOfferState.BUYING)
                {
                    side = OfferAdvisor.Side.BUY;
                }
                else if (offer.getState() == GrandExchangeOfferState.SELLING)
                {
                    side = OfferAdvisor.Side.SELL;
                }
                else
                {
                    continue;
                }

                int itemId = offer.getItemId();
                ItemMetadata item = metadata.get(itemId);
                OfferAdvisor.Advice advice = OfferAdvisor.evaluate(
                    itemId, side, offer.getPrice(), observations.get(itemId),
                    activitySignals.get(itemId), now);
                reviews.add(new ActiveOfferReview(slot, itemId,
                    item == null ? "Item " + itemId : item.getName(),
                    side, offer.getPrice(), offer.getTotalQuantity(),
                    offer.getQuantitySold(), advice));
            }
        }
        currentPanel.showActiveOffers(reviews);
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
            observations = Collections.emptyMap();
            activityAnalyzer.clear();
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
                if (config.enableMarketData())
                {
                    Map<Integer, MarketActivityAnalyzer.Signal> updatedSignals = new java.util.HashMap<>();
                    for (MarketVolumeObservation volume : volumeResult.values())
                    {
                        updatedSignals.put(volume.getItemId(), activityAnalyzer.observe(volume));
                    }
                    activitySignals = Collections.unmodifiableMap(updatedSignals);
                }
                requestInFlight = false;
                if (panel != null && config.enableMarketData())
                {
                    panel.showData(metadata, observations, activitySignals);
                }
            }, volumeError ->
            {
                requestInFlight = false;
                if (panel != null && config.enableMarketData())
                {
                    panel.showData(metadata, observations, activitySignals);
                    panel.setSecondaryStatus("Volume feed unavailable; activity signals may be stale.");
                }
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
