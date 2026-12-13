package com.heoa.flips;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridLayout;
import java.awt.Font;
import java.awt.image.BufferedImage;
import javax.swing.ImageIcon;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.IntConsumer;
import java.util.function.IntFunction;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JOptionPane;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.PluginPanel;

public class HeoaFlipsPanel extends PluginPanel
{
    private static final DateTimeFormatter TIME_FORMAT =
        DateTimeFormatter.ofPattern("h:mm:ss a").withZone(ZoneId.systemDefault());
    private static final DateTimeFormatter FILL_TIME_FORMAT =
        DateTimeFormatter.ofPattern("h:mm:ss a").withZone(ZoneId.systemDefault());
    private static final int MAX_SCANNER_ROWS = 20;
    private static final int MAX_CATALOGUE_RESULTS = 30;

    private final JLabel status = new JLabel("Market data is disabled. Enable it in Heoa-Flips settings.");
    private final JLabel scannerStatus = new JLabel("Waiting for market data...");
    private final JLabel periodProfitLabel = new JLabel("— GP");
    private final JLabel unrealizedLabel = new JLabel("Unrealized: awaiting tracked purchases");
    private final JComboBox<String> profitTimeframe = new JComboBox<>(new String[]{"5 min", "30 min", "2 hours", "8 hours", "24 hours", "7 days", "All time"});
    private Runnable profitTimeframeAction = () -> { };
    private final JPanel scannerRows = new JPanel();
    private final JTextField itemSearch = new JTextField();
    private final JTextField bankrollInput = new JTextField("1,000,000,000", 12);
    private final JComboBox<Integer> slotSelector = new JComboBox<>(new Integer[]{4, 6, 8});
    private final JComboBox<String> riskSelector = new JComboBox<>(new String[]{"Low", "Balanced", "Aggressive"});
    private long bankrollGp = 1_000_000_000L;
    private int plannedSlots = 8;
    private CapitalPlanner.Risk plannedRisk = CapitalPlanner.Risk.BALANCED;
    private volatile List<Opportunity> latestOpportunities = Collections.emptyList();
    private volatile Map<Integer, ItemMetadata> latestMetadata = Collections.emptyMap();
    private volatile Map<Integer, MarketObservation> latestObservations = Collections.emptyMap();
    private volatile Map<Integer, MarketActivityAnalyzer.Signal> latestActivitySignals = Collections.emptyMap();
    private final JTextArea output = new JTextArea();
    private final JTextArea fillsOutput = new JTextArea();
    private final JTextArea offersOutput = new JTextArea();
    private final JTextArea ownedOutput = new JTextArea();
    private final JPanel riskRows = new JPanel();
    private IntConsumer ignoreRiskAction = itemId -> { };
    private IntFunction<BufferedImage> itemIconProvider = itemId -> null;
    private final JButton refreshButton = new JButton("Refresh market data");
    private Runnable refreshAction = () -> { };
    private BiConsumer<Integer, String> historyAction = (itemId, lookback) -> { };

    public HeoaFlipsPanel()
    {
        super(false);
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));
        setPreferredSize(new Dimension(320, 650));

        JLabel heading = new JLabel("HEOA-FLIPS");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 18f));

        output.setEditable(false);
        output.setLineWrap(true);
        output.setWrapStyleWord(true);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        output.setText("Public market observations will appear here.\n"
            + "These are completed-trade observations, not live GE offers.");

        fillsOutput.setEditable(false);
        fillsOutput.setLineWrap(true);
        fillsOutput.setWrapStyleWord(true);
        fillsOutput.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        fillsOutput.setText("No fills observed yet.\nThis journal records changes seen by this RuneLite client only.");

        offersOutput.setEditable(false);
        offersOutput.setLineWrap(true);
        offersOutput.setWrapStyleWord(true);
        offersOutput.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        offersOutput.setText("No active GE offers detected.\nOffer reviews update from your live client state.");

        ownedOutput.setEditable(false);
        ownedOutput.setLineWrap(true);
        ownedOutput.setWrapStyleWord(true);
        ownedOutput.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 11));
        ownedOutput.setText("Inventory and equipment holdings will appear here.\nBank holdings appear after the bank container is observed.");

        riskRows.setLayout(new BoxLayout(riskRows, BoxLayout.Y_AXIS));
        riskRows.add(new JLabel("No cost-basis downside alerts."));

        scannerRows.setLayout(new BoxLayout(scannerRows, BoxLayout.Y_AXIS));
        scannerRows.setBorder(BorderFactory.createEmptyBorder(4, 2, 4, 2));
        scannerRows.add(new JLabel("Enable market data to scan for opportunities."));

        refreshButton.addActionListener(event -> refreshAction.run());

        JPanel top = new JPanel(new BorderLayout(4, 6));
        JPanel headingBlock = new JPanel();
        headingBlock.setLayout(new BoxLayout(headingBlock, BoxLayout.Y_AXIS));
        headingBlock.add(heading);
        JPanel profitBlock = new JPanel();
        profitBlock.setLayout(new BoxLayout(profitBlock, BoxLayout.Y_AXIS));
        JLabel profitCaption = new JLabel("REALIZED PROFIT / LOSS");
        profitCaption.setFont(profitCaption.getFont().deriveFont(Font.BOLD, 10f));
        periodProfitLabel.setFont(periodProfitLabel.getFont().deriveFont(Font.BOLD, 20f));
        unrealizedLabel.setFont(unrealizedLabel.getFont().deriveFont(10f));
        JPanel periodRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 4, 0));
        periodRow.add(new JLabel("Period:"));
        profitTimeframe.setSelectedItem("8 hours");
        profitTimeframe.addActionListener(event -> profitTimeframeAction.run());
        periodRow.add(profitTimeframe);
        profitBlock.add(profitCaption);
        profitBlock.add(periodProfitLabel);
        profitBlock.add(unrealizedLabel);
        profitBlock.add(periodRow);
        headingBlock.add(profitBlock);
        top.add(headingBlock, BorderLayout.NORTH);
        top.add(status, BorderLayout.CENTER);
        top.add(refreshButton, BorderLayout.SOUTH);

        JPanel scannerPanel = new JPanel(new BorderLayout(4, 4));
        scannerPanel.setBorder(BorderFactory.createTitledBorder("MARKET SCANNER"));
        JPanel scannerHeader = new JPanel();
        scannerHeader.setLayout(new BoxLayout(scannerHeader, BoxLayout.Y_AXIS));
        scannerHeader.add(scannerStatus);
        itemSearch.setToolTipText("Search the full loaded item catalogue by name or exact item ID.");
        itemSearch.setMaximumSize(new Dimension(Integer.MAX_VALUE, 28));
        itemSearch.getDocument().addDocumentListener(new DocumentListener()
        {
            @Override
            public void insertUpdate(DocumentEvent event) { applyScannerFilter(); }
            @Override
            public void removeUpdate(DocumentEvent event) { applyScannerFilter(); }
            @Override
            public void changedUpdate(DocumentEvent event) { applyScannerFilter(); }
        });
        scannerHeader.add(Box.createVerticalStrut(4));
        scannerHeader.add(itemSearch);
        JPanel capitalControls = new JPanel(new GridLayout(0, 2, 3, 2));
        bankrollInput.setToolTipText("Your available GP bankroll, numbers only or with commas.");
        slotSelector.setSelectedItem(8);
        riskSelector.setSelectedItem("Balanced");
        JButton applyPlan = new JButton("Apply");
        applyPlan.addActionListener(event -> applyCapitalSettings());
        capitalControls.add(new JLabel("Bankroll GP"));
        capitalControls.add(bankrollInput);
        capitalControls.add(new JLabel("Slots"));
        capitalControls.add(slotSelector);
        capitalControls.add(new JLabel("Risk"));
        capitalControls.add(riskSelector);
        capitalControls.add(applyPlan);
        capitalControls.add(new JLabel(""));
        scannerHeader.add(capitalControls);
        scannerPanel.add(scannerHeader, BorderLayout.NORTH);
        scannerPanel.add(scannerRows, BorderLayout.CENTER);

        JScrollPane scannerScroll = new JScrollPane(scannerPanel);
        scannerScroll.setBorder(null);
        scannerScroll.setPreferredSize(new Dimension(300, 360));

        JScrollPane marketScroll = new JScrollPane(output);
        marketScroll.setBorder(BorderFactory.createTitledBorder("Public market feed"));
        marketScroll.setPreferredSize(new Dimension(300, 170));

        JScrollPane fillsScroll = new JScrollPane(fillsOutput);
        fillsScroll.setBorder(BorderFactory.createTitledBorder("Your observed GE fills (this session)"));
        fillsScroll.setPreferredSize(new Dimension(300, 150));

        JScrollPane offersScroll = new JScrollPane(offersOutput);
        offersScroll.setBorder(BorderFactory.createTitledBorder("Your active GE offer reviews"));
        offersScroll.setPreferredSize(new Dimension(300, 150));

        JScrollPane riskScroll = new JScrollPane(riskRows);
        riskScroll.setBorder(BorderFactory.createTitledBorder("POSITION RISK — REVIEW SELL OR HOLD"));
        riskScroll.setPreferredSize(new Dimension(300, 150));

        JScrollPane ownedScroll = new JScrollPane(ownedOutput);
        ownedScroll.setBorder(BorderFactory.createTitledBorder("Your owned item review"));
        ownedScroll.setPreferredSize(new Dimension(300, 190));

        JPanel content = new JPanel();
        content.setLayout(new BoxLayout(content, BoxLayout.Y_AXIS));
        content.add(scannerScroll);
        content.add(Box.createVerticalStrut(8));
        content.add(marketScroll);
        content.add(Box.createVerticalStrut(8));
        content.add(offersScroll);
        content.add(Box.createVerticalStrut(8));
        content.add(riskScroll);
        content.add(Box.createVerticalStrut(8));
        content.add(ownedScroll);
        content.add(Box.createVerticalStrut(8));
        content.add(fillsScroll);

        JScrollPane pageScroll = new JScrollPane(content);
        pageScroll.setBorder(null);
        pageScroll.getVerticalScrollBar().setUnitIncrement(16);

        add(top, BorderLayout.NORTH);
        add(pageScroll, BorderLayout.CENTER);
    }

    public void setItemIconProvider(IntFunction<BufferedImage> provider)
    {
        this.itemIconProvider = provider == null ? itemId -> null : provider;
    }

    private JLabel itemNameLabel(int itemId, String name)
    {
        BufferedImage image = itemIconProvider.apply(itemId);
        JLabel label = new JLabel(name);
        if (image != null)
        {
            label.setIcon(new ImageIcon(image));
            label.setIconTextGap(6);
        }
        return label;
    }

    public void setRefreshAction(Runnable refreshAction)
    {
        this.refreshAction = refreshAction;
    }

    public void setProfitTimeframeAction(Runnable action)
    {
        this.profitTimeframeAction = action == null ? () -> { } : action;
    }

    public long getProfitTimeframeMillis()
    {
        String selected = (String) profitTimeframe.getSelectedItem();
        if ("5 min".equals(selected)) return TimeUnit.MINUTES.toMillis(5);
        if ("30 min".equals(selected)) return TimeUnit.MINUTES.toMillis(30);
        if ("2 hours".equals(selected)) return TimeUnit.HOURS.toMillis(2);
        if ("24 hours".equals(selected)) return TimeUnit.HOURS.toMillis(24);
        if ("7 days".equals(selected)) return TimeUnit.DAYS.toMillis(7);
        if ("All time".equals(selected)) return 0L;
        return TimeUnit.HOURS.toMillis(8);
    }

    public void showProfitLoss(ProfitLossTracker.Snapshot snapshot, boolean marketPricesAvailable)
    {
        if (snapshot == null) return;
        SwingUtilities.invokeLater(() ->
        {
            periodProfitLabel.setText(formatSignedGp(snapshot.getRealizedNetGp()));
            unrealizedLabel.setText("Unrealized: "
                + (marketPricesAvailable && snapshot.hasCurrentPrice()
                    ? formatSignedGp(snapshot.getUnrealizedNetGp())
                    : "price data unavailable"));
        });
    }


    public void setIgnoreRiskAction(IntConsumer action)
    {
        this.ignoreRiskAction = action == null ? itemId -> { } : action;
    }

    public void showRiskAlerts(List<PositionRiskAdvisor.Alert> alerts, Map<Integer, ItemMetadata> metadata)
    {
        List<PositionRiskAdvisor.Alert> safe = alerts == null ? Collections.emptyList() : alerts;
        Map<Integer, ItemMetadata> names = metadata == null ? Collections.emptyMap() : metadata;
        SwingUtilities.invokeLater(() ->
        {
            riskRows.removeAll();
            if (safe.isEmpty())
            {
                riskRows.add(new JLabel("No current losses with fresh sell-side prices."));
            }
            else
            {
                for (PositionRiskAdvisor.Alert alert : safe)
                {
                    ItemMetadata item = names.get(alert.getItemId());
                    String name = item == null ? "Item " + alert.getItemId() : item.getName();
                    JPanel row = new JPanel();
                    row.setLayout(new BoxLayout(row, BoxLayout.Y_AXIS));
                    row.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEtchedBorder(),
                        BorderFactory.createEmptyBorder(4, 5, 4, 5)));
                    JLabel title = new JLabel(name + " • " + String.format("%,d", alert.getQuantity()));
                    title.setFont(title.getFont().deriveFont(Font.BOLD, 11f));
                    row.add(title);
                    row.add(new JLabel("Estimated loss if sold now: -" + formatPrice(alert.getEstimatedLossGp())
                        + " (" + String.format("%.1f%%", alert.getLossPercent()) + ")"));
                    row.add(new JLabel("Indicative exit after tax: " + formatPrice(alert.getEstimatedExitGp())));
                    JButton ignore = new JButton("Keep / skip this warning");
                    ignore.setToolTipText("Hide this item's downside warning for this session. The position remains tracked.");
                    ignore.addActionListener(event -> ignoreRiskAction.accept(alert.getItemId()));
                    row.add(ignore);
                    row.setAlignmentX(LEFT_ALIGNMENT);
                    riskRows.add(row);
                    riskRows.add(Box.createVerticalStrut(4));
                }
            }
            riskRows.revalidate();
            riskRows.repaint();
        });
    }

    public void setHistoryAction(BiConsumer<Integer, String> historyAction)
    {
        this.historyAction = historyAction;
    }

    public void showHistory(int itemId, String itemName, String lookback, List<MarketHistoryPoint> points)
    {
        List<MarketHistoryPoint> safePoints = points == null ? Collections.emptyList() : points;
        SwingUtilities.invokeLater(() ->
        {
            JPanel content = new JPanel(new BorderLayout(6, 6));
            content.setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
            JLabel note = new JLabel("Historical completed-trade aggregates — not live offers or guaranteed fills.");
            content.add(note, BorderLayout.NORTH);
            if (safePoints.isEmpty())
            {
                content.add(new JLabel("No historical observations were returned for this item and range."),
                    BorderLayout.CENTER);
            }
            else
            {
                content.add(new MarketHistoryChart(safePoints), BorderLayout.CENTER);
            }
            content.setPreferredSize(new Dimension(760, 470));
            JOptionPane.showMessageDialog(this, content,
                "Heoa-Flips — " + itemName + " (" + lookback + ")", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    public void showHistoryError(String message)
    {
        SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this, message,
            "Historical data unavailable", JOptionPane.WARNING_MESSAGE));
    }

    public void setDisabled()
    {
        SwingUtilities.invokeLater(() ->
        {
            status.setText("Market data disabled");
            scannerStatus.setText("Scanner paused");
            latestOpportunities = Collections.emptyList();
            latestObservations = Collections.emptyMap();
            latestMetadata = Collections.emptyMap();
            latestActivitySignals = Collections.emptyMap();
            scannerRows.removeAll();
            scannerRows.add(new JLabel("Enable 'Market data' in Heoa-Flips settings."));
            scannerRows.revalidate();
            scannerRows.repaint();
            output.setText("Enable 'Market data' in Heoa-Flips settings to connect.\n"
                + "This setting is off by default.");
        });
    }

    public void setLoading()
    {
        SwingUtilities.invokeLater(() ->
        {
            status.setText("Refreshing public market observations...");
            scannerStatus.setText("Updating opportunities...");
        });
    }

    public void setSecondaryStatus(String message)
    {
        SwingUtilities.invokeLater(() -> status.setText(message));
    }

    public void setError(String message)
    {
        SwingUtilities.invokeLater(() ->
        {
            status.setText(message);
            scannerStatus.setText("Scanner data unavailable — check feed status above.");
        });
    }

    public void showData(Map<Integer, ItemMetadata> metadata,
                         Map<Integer, MarketObservation> observations,
                         Map<Integer, MarketActivityAnalyzer.Signal> activitySignals)
    {
        Map<Integer, ItemMetadata> safeMetadata = metadata == null ? Collections.emptyMap() : metadata;
        Map<Integer, MarketObservation> safeObservations =
            observations == null ? Collections.emptyMap() : observations;
        Map<Integer, MarketActivityAnalyzer.Signal> safeSignals =
            activitySignals == null ? Collections.emptyMap() : activitySignals;

        long now = Instant.now().getEpochSecond();
        int freshSides = 0;
        int staleSides = 0;
        for (MarketObservation observation : safeObservations.values())
        {
            freshSides += (observation.isBuyFresh(now) ? 1 : 0) + (observation.isSellFresh(now) ? 1 : 0);
            staleSides += (observation.isBuyFresh(now) ? 0 : 1) + (observation.isSellFresh(now) ? 0 : 1);
        }

        List<Opportunity> opportunities = new ArrayList<>();
        for (MarketObservation observation : safeObservations.values())
        {
            if (!observation.isBuyFresh(now) || !observation.isSellFresh(now)
                || observation.getInstantBuyPrice() == null || observation.getInstantSellPrice() == null)
            {
                continue;
            }

            long buyPrice = observation.getInstantSellPrice();
            long sellPrice = observation.getInstantBuyPrice();
            if (buyPrice <= 0L || sellPrice <= 0L)
            {
                continue;
            }

            ItemMetadata item = safeMetadata.get(observation.getItemId());
            long netPerItem = MarketMath.calculateNetProfit(buyPrice, sellPrice);
            opportunities.add(new Opportunity(
                observation.getItemId(),
                item == null ? "Item " + observation.getItemId() : item.getName(),
                buyPrice,
                sellPrice,
                netPerItem,
                item == null ? null : item.getBuyLimit(),
                Math.max(observation.getBuyAgeSeconds(now), observation.getSellAgeSeconds(now))
            ));
        }
        opportunities.sort(Comparator.comparingLong(Opportunity::getNetPerItem).reversed());

        StringBuilder feedText = new StringBuilder();
        feedText.append("Tracked items: ").append(safeObservations.size()).append("\n")
            .append("Catalogue items: ").append(safeMetadata.size()).append("\n")
            .append("Fresh price sides (<= 3 min): ").append(freshSides).append("\n")
            .append("Stale/missing price sides: ").append(staleSides).append("\n")
            .append("Updated locally: ").append(TIME_FORMAT.format(Instant.now())).append("\n\n")
            .append("LATEST OBSERVATIONS (not order-book quotes)\n")
            .append("--------------------------------------\n");

        safeObservations.values().stream()
            .sorted(Comparator.comparingLong((MarketObservation observation) ->
                Math.min(observation.getBuyAgeSeconds(now), observation.getSellAgeSeconds(now))))
            .limit(35)
            .forEach(observation ->
            {
                ItemMetadata item = safeMetadata.get(observation.getItemId());
                String name = item == null ? "Item " + observation.getItemId() : item.getName();
                feedText.append(name).append("\n")
                    .append("  High-side: ").append(formatPrice(observation.getInstantBuyPrice()))
                    .append(" | ").append(formatSide(observation.isBuyFresh(now), observation.getBuyAgeSeconds(now))).append("\n")
                    .append("  Low-side:  ").append(formatPrice(observation.getInstantSellPrice()))
                    .append(" | ").append(formatSide(observation.isSellFresh(now), observation.getSellAgeSeconds(now))).append("\n");
            });

        feedText.append("\nFreshness is a filter, not a profit signal.\n")
            .append("Public prices can lag actual in-game trades.");

        final String renderedFeed = feedText.toString();
        SwingUtilities.invokeLater(() ->
        {
            status.setText("Feed received. Freshness checks applied.");
            latestOpportunities = Collections.unmodifiableList(new ArrayList<>(opportunities));
            latestMetadata = safeMetadata;
            latestObservations = safeObservations;
            latestActivitySignals = safeSignals;
            scannerStatus.setText(opportunities.size() + " items with two fresh price sides • ranked by estimated net/item");
            renderOpportunities(opportunities);
            output.setText(renderedFeed);
            output.setCaretPosition(0);
        });
    }

    private void applyScannerFilter()
    {
        String query = itemSearch.getText() == null ? "" : itemSearch.getText().trim().toLowerCase(java.util.Locale.ROOT);
        if (query.isEmpty())
        {
            scannerStatus.setText(latestOpportunities.size()
                + " items with two fresh price sides • ranked by estimated net/item");
            renderOpportunities(latestOpportunities);
            return;
        }

        renderCatalogueSearch(query, latestMetadata, latestObservations, latestActivitySignals);
    }

    private void renderCatalogueSearch(String query,
                                       Map<Integer, ItemMetadata> metadata,
                                       Map<Integer, MarketObservation> observations,
                                       Map<Integer, MarketActivityAnalyzer.Signal> activitySignals)
    {
        List<ItemMetadata> matches = new ArrayList<>();
        for (ItemMetadata item : metadata.values())
        {
            if (item.getName().toLowerCase(java.util.Locale.ROOT).contains(query)
                || String.valueOf(item.getId()).equals(query))
            {
                matches.add(item);
            }
        }
        matches.sort(Comparator.comparing(item -> item.getName().toLowerCase(java.util.Locale.ROOT)));

        scannerRows.removeAll();
        int count = Math.min(MAX_CATALOGUE_RESULTS, matches.size());
        scannerStatus.setText(matches.size() + " catalogue matches • showing "
            + count + " • fresh prices shown only");

        if (count == 0)
        {
            scannerRows.add(new JLabel("No matching items in the loaded catalogue."));
        }
        else
        {
            long now = Instant.now().getEpochSecond();
            for (int i = 0; i < count; i++)
            {
                ItemMetadata item = matches.get(i);
                MarketObservation observation = observations.get(item.getId());
                boolean lowFresh = observation != null && observation.isSellFresh(now);
                boolean highFresh = observation != null && observation.isBuyFresh(now);
                Long lowPrice = lowFresh ? observation.getInstantSellPrice() : null;
                Long highPrice = highFresh ? observation.getInstantBuyPrice() : null;

                JPanel card = new JPanel();
                card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
                card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createEtchedBorder(),
                    BorderFactory.createEmptyBorder(5, 5, 5, 5)));

                JLabel name = itemNameLabel(item.getId(), item.getName());
                name.setFont(name.getFont().deriveFont(Font.BOLD, 12f));
                card.add(name);
                card.add(new JLabel("Item ID: " + item.getId()
                    + " • " + (item.isMembers() ? "Members" : "Free-to-play")));
                card.add(new JLabel("4-hour buy limit: "
                    + (item.getBuyLimit() == null ? "unknown" : String.format("%,d", item.getBuyLimit()))));
                MarketActivityAnalyzer.Signal activity = activitySignals.get(item.getId());
                card.add(new JLabel("5-minute activity: "
                    + (activity == null ? "Building baseline" : activity.getDisplayLabel())
                    + (activity != null && activity.getLevel() != MarketActivityAnalyzer.Level.INSUFFICIENT_DATA
                        ? String.format(" (%.1fx usual)", activity.getVolumeRatio()) : "")));
                card.add(new JLabel("Low-side reference: "
                    + (lowPrice == null ? "not fresh / unavailable" : formatPrice(lowPrice))));
                card.add(new JLabel("High-side reference: "
                    + (highPrice == null ? "not fresh / unavailable" : formatPrice(highPrice))));

                if (lowFresh && highFresh)
                {
                    card.add(new JLabel("Indicative net/item: "
                        + formatSignedGp(MarketMath.calculateNetProfit(lowPrice, highPrice))));
                    card.add(new JLabel("Oldest price side: "
                        + Math.max(observation.getBuyAgeSeconds(now), observation.getSellAgeSeconds(now)) + "s"));
                }
                else
                {
                    card.add(new JLabel("Not enough fresh data for a flip estimate."));
                }

                JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 3, 2));
                JButton historyButton = new JButton("7-day history");
                historyButton.setToolTipText("Load historical average prices and traded volumes for this item.");
                historyButton.addActionListener(event -> historyAction.accept(item.getId(), "7d"));
                actions.add(historyButton);
                if (actions.getComponentCount() > 0)
                {
                    card.add(actions);
                }

                card.setAlignmentX(LEFT_ALIGNMENT);
                scannerRows.add(card);
                scannerRows.add(Box.createVerticalStrut(5));
            }
            if (matches.size() > MAX_CATALOGUE_RESULTS)
            {
                scannerRows.add(new JLabel("Refine your search to see more matches."));
            }
        }
        scannerRows.revalidate();
        scannerRows.repaint();
    }

    private void renderOpportunities(List<Opportunity> opportunities)
    {
        scannerRows.removeAll();
        if (opportunities.isEmpty())
        {
            scannerRows.add(new JLabel("No items currently have two fresh price observations."));
            scannerRows.add(Box.createVerticalStrut(6));
            scannerRows.add(new JLabel("This is safer than displaying stale or incomplete estimates."));
        }
        else
        {
            int count = Math.min(MAX_SCANNER_ROWS, opportunities.size());
            for (int i = 0; i < count; i++)
            {
                Opportunity opportunity = opportunities.get(i);
                JPanel card = new JPanel();
                card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
                card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createEtchedBorder(),
                    BorderFactory.createEmptyBorder(5, 5, 5, 5)));

                JLabel name = itemNameLabel(opportunity.itemId, opportunity.name);
                name.setFont(name.getFont().deriveFont(Font.BOLD, 12f));
                JLabel estimate = new JLabel("Est. net / item: " + formatSignedGp(opportunity.netPerItem));
                estimate.setFont(estimate.getFont().deriveFont(Font.BOLD));
                JLabel prices = new JLabel("<html>Buy ref: " + formatPrice(opportunity.buyPrice)
                    + "<br>Sell ref: " + formatPrice(opportunity.sellPrice) + "</html>");
                JLabel limit = new JLabel("4-hour buy limit: "
                    + (opportunity.buyLimit == null ? "unknown" : String.format("%,d", opportunity.buyLimit))
                    + " • data age: " + opportunity.ageSeconds + "s");
                limit.setFont(limit.getFont().deriveFont(10f));
                MarketActivityAnalyzer.Signal activity = latestActivitySignals.get(opportunity.itemId);
                JLabel activityLabel = new JLabel("Activity: "
                    + (activity == null ? "Building baseline" : activity.getDisplayLabel())
                    + (activity != null && activity.getLevel() != MarketActivityAnalyzer.Level.INSUFFICIENT_DATA
                        ? String.format(" (%.1fx usual)", activity.getVolumeRatio()) : ""));
                activityLabel.setFont(activityLabel.getFont().deriveFont(10f));

                card.add(name);
                card.add(estimate);
                card.add(prices);
                card.add(limit);
                card.add(activityLabel);
                CapitalPlanner.Plan plan = CapitalPlanner.plan(bankrollGp, plannedSlots,
                    plannedRisk, opportunity.buyPrice, opportunity.buyLimit);
                card.add(new JLabel(plan.getQuantity() > 0
                    ? "Suggested size: " + String.format("%,d", plan.getQuantity())
                        + " items • " + String.format("%,d gp", plan.getCapitalGp())
                        + " slot budget"
                    : "Suggested size: 0 • bankroll/price/buy limit too restrictive"));
                card.add(new JLabel("Planner reserves at least 20% of bankroll; size is a cap, not a fill forecast."));
                card.setAlignmentX(LEFT_ALIGNMENT);
                scannerRows.add(card);
                scannerRows.add(Box.createVerticalStrut(5));
            }
        }
        scannerRows.revalidate();
        scannerRows.repaint();
    }

    private void applyCapitalSettings()
    {
        try
        {
            String raw = bankrollInput.getText().replace(",", "").replace("_", "").trim();
            long parsed = Long.parseLong(raw);
            if (parsed <= 0L)
            {
                throw new NumberFormatException("Bankroll must be positive");
            }
            bankrollGp = parsed;
            plannedSlots = (Integer) slotSelector.getSelectedItem();
            String risk = (String) riskSelector.getSelectedItem();
            plannedRisk = "Low".equals(risk) ? CapitalPlanner.Risk.LOW
                : "Aggressive".equals(risk) ? CapitalPlanner.Risk.AGGRESSIVE
                : CapitalPlanner.Risk.BALANCED;
            status.setText("Capital plan updated. Recommendations remain estimates; review each offer manually.");
            if (itemSearch.getText().trim().isEmpty())
            {
                renderOpportunities(latestOpportunities);
            }
            else
            {
                applyScannerFilter();
            }
        }
        catch (NumberFormatException ex)
        {
            status.setText("Enter a valid positive bankroll in GP (commas are allowed).");
        }
    }

    private void copyToClipboard(String value, String successMessage)
    {
        try
        {
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(value), null);
            status.setText(successMessage + " Paste manually into the GE.");
        }
        catch (IllegalStateException | java.awt.HeadlessException ex)
        {
            status.setText("Clipboard is unavailable. Please enter the displayed value manually.");
        }
    }

    public void showOwnedItems(List<OwnedItemReview> items, boolean bankSnapshotLoaded,
                               long bankSnapshotAtMillis)
    {
        List<OwnedItemReview> safeItems = items == null ? Collections.emptyList() : items;
        StringBuilder text = new StringBuilder();
        if (bankSnapshotLoaded && bankSnapshotAtMillis > 0L)
        {
            long ageMinutes = Math.max(0L, (System.currentTimeMillis() - bankSnapshotAtMillis) / 60000L);
            text.append("Last bank snapshot: ").append(ageMinutes).append("m ago\n");
        }
        else
        {
            text.append("Bank snapshot: not observed yet (open bank to load holdings).\n");
        }

        if (safeItems.isEmpty())
        {
            text.append("No inventory, equipment, or bank items currently tracked.");
        }
        else
        {
            int count = Math.min(25, safeItems.size());
            for (int i = 0; i < count; i++)
            {
                OwnedItemReview item = safeItems.get(i);
                text.append(item.getItemName()).append(" x").append(item.getQuantity()).append("\n")
                    .append("  Sell ref: ").append(item.getSellReferencePrice() == null
                        ? "no fresh data" : formatPrice(item.getSellReferencePrice()))
                    .append(" | est. net total: ").append(item.getEstimatedNetValue() == null
                        ? "unavailable" : formatPrice(item.getEstimatedNetValue()))
                    .append(" | age: ").append(item.getDataAgeSeconds() == Long.MAX_VALUE
                        ? "unknown" : formatAge(item.getDataAgeSeconds())).append("\n");
            }
            if (safeItems.size() > count)
            {
                text.append("Showing ").append(count).append(" of ").append(safeItems.size())
                    .append(" tracked item types.\n");
            }
        }
        text.append("\nValues are rough liquidation estimates after GE tax, not profit or guaranteed sale proceeds.");
        final String rendered = text.toString();
        SwingUtilities.invokeLater(() ->
        {
            ownedOutput.setText(rendered);
            ownedOutput.setCaretPosition(0);
        });
    }

    public void showActiveOffers(List<ActiveOfferReview> offers)
    {
        List<ActiveOfferReview> safeOffers = offers == null ? Collections.emptyList() : offers;
        StringBuilder text = new StringBuilder();
        if (safeOffers.isEmpty())
        {
            text.append("No active GE offers detected.\n")
                .append("Open offers are reviewed from your live RuneLite client state.");
        }
        else
        {
            for (ActiveOfferReview offer : safeOffers)
            {
                text.append("GE slot ").append(offer.getSlot() + 1)
                    .append(" | ").append(offer.getSide())
                    .append(" | ").append(offer.getItemName()).append("\n")
                    .append("  Offer: ").append(formatPrice(offer.getOfferPrice()))
                    .append(" | filled ").append(offer.getFilledQuantity())
                    .append("/").append(offer.getTotalQuantity()).append("\n")
                    .append("  Review: ").append(offer.getAdvice().getExplanation()).append("\n\n");
            }
            text.append("Read-only advice. Prices are completed-trade references, not live GE order-book quotes.");
        }
        final String rendered = text.toString();
        SwingUtilities.invokeLater(() ->
        {
            offersOutput.setText(rendered);
            offersOutput.setCaretPosition(0);
        });
    }

    public void showRecentFills(List<GeFillTracker.FillDelta> fills, Map<Integer, ItemMetadata> metadata)
    {
        List<GeFillTracker.FillDelta> safeFills = fills == null ? Collections.emptyList() : fills;
        Map<Integer, ItemMetadata> safeMetadata = metadata == null ? Collections.emptyMap() : metadata;
        StringBuilder text = new StringBuilder();
        if (safeFills.isEmpty())
        {
            text.append("No new fills observed yet.\n")
                .append("Only updates received by this RuneLite client are recorded.\n")
                .append("The first observation of an offer is used as a baseline.");
        }
        else
        {
            for (int i = safeFills.size() - 1; i >= 0; i--)
            {
                GeFillTracker.FillDelta fill = safeFills.get(i);
                ItemMetadata item = safeMetadata.get(fill.getItemId());
                String name = item == null ? "Item " + fill.getItemId() : item.getName();
                text.append(FILL_TIME_FORMAT.format(Instant.ofEpochMilli(fill.getObservedAtEpochMillis())))
                    .append(" | ").append(fill.getSide())
                    .append(" | ").append(name).append("\n")
                    .append("  +").append(fill.getQuantity()).append(" @ ")
                    .append(String.format("%,d gp avg", fill.getAveragePrice()))
                    .append(" | ").append(String.format("%,d gp", fill.getTotalGp()))
                    .append(" | slot ").append(fill.getSlot() + 1).append("\n");
            }
            text.append("\nSession-only journal. Not uploaded or saved between sessions.");
        }
        final String rendered = text.toString();
        SwingUtilities.invokeLater(() ->
        {
            fillsOutput.setText(rendered);
            fillsOutput.setCaretPosition(0);
        });
    }

    private static String formatDecimal(java.math.BigDecimal value)
    {
        return value == null ? "n/a" : String.format("%,.2f gp", value);
    }

    private static String formatVolume(Long value)
    {
        return value == null ? "n/a" : String.format("%,d", value);
    }

    private static String formatPrice(Long value)
    {
        return value == null ? "n/a" : String.format("%,d gp", value);
    }

    private static String formatSignedGp(long value)
    {
        return (value > 0 ? "+" : "") + String.format("%,d gp", value);
    }

    private static String formatSide(boolean fresh, long seconds)
    {
        if (seconds == Long.MAX_VALUE)
        {
            return "NO TIMESTAMP / STALE";
        }
        return (fresh ? "FRESH " : "STALE ") + formatAge(seconds);
    }

    private static String formatAge(long seconds)
    {
        if (seconds == Long.MAX_VALUE)
        {
            return "unknown";
        }
        if (seconds < 60)
        {
            return seconds + "s";
        }
        return TimeUnit.SECONDS.toMinutes(seconds) + "m";
    }

    private static final class Opportunity
    {
        private final int itemId;
        private final String name;
        private final long buyPrice;
        private final long sellPrice;
        private final long netPerItem;
        private final Integer buyLimit;
        private final long ageSeconds;

        private Opportunity(int itemId, String name, long buyPrice, long sellPrice,
                            long netPerItem, Integer buyLimit, long ageSeconds)
        {
            this.itemId = itemId;
            this.name = name;
            this.buyPrice = buyPrice;
            this.sellPrice = sellPrice;
            this.netPerItem = netPerItem;
            this.buyLimit = buyLimit;
            this.ageSeconds = ageSeconds;
        }

        private long getNetPerItem()
        {
            return netPerItem;
        }
    }
}
