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
import java.util.HashSet;
import java.util.Set;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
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

    private final JLabel status = new JLabel("Market data is disabled. Enable it in Steezy Flips settings.");
    private final JLabel scannerStatus = new JLabel("Waiting for market data...");
    private final JLabel capitalStatus = new JLabel("Available GP: waiting for RuneLite account data...");
    private final JLabel periodProfitLabel = new JLabel("— GP");
    private final JLabel hourlyTargetLabel = new JLabel("Tracked 1H realized: waiting for matched sales • target 1,000,000 GP/hr");
    private final JLabel threeHourTargetLabel = new JLabel("3H average: waiting for observed sell fills");
    private final JLabel unrealizedLabel = new JLabel("Unrealized: awaiting tracked purchases");
    private String strategyTimeframe = "2h";
    private String strategyRisk = "Medium";
    private long availableCapitalGp;
    private int availableGeSlots;
    private boolean bankCapitalObserved;
    private boolean buyLimitHistoryReady;
    private volatile Map<Integer, Integer> latestRemainingLimits = Collections.emptyMap();
    private Runnable profitTimeframeAction = () -> { };
    private java.util.function.BiConsumer<String, String> strategySettingsAction = (timeframe, risk) -> { };
    private JPanel timeframeButtons;
    private JPanel riskButtons;
    private final JPanel scannerRows = new JPanel();
    private final JPanel slotRotationRows = new JPanel();
    private final JTextField itemSearch = new JTextField();
    private final JTextField bankrollInput = new JTextField("1,000,000,000", 12);
    private final JComboBox<Integer> slotSelector = new JComboBox<>(new Integer[]{4, 6, 8});
    private final JComboBox<String> riskSelector = new JComboBox<>(new String[]{"Low", "Balanced", "Aggressive"});
    private long bankrollGp = 1_000_000_000L;
    private int plannedSlots = 8;
    private CapitalPlanner.Risk plannedRisk = CapitalPlanner.Risk.BALANCED;
    private volatile List<Opportunity> latestOpportunities = Collections.emptyList();
    private final Set<Integer> skippedRecommendationIds = new HashSet<>();
    private int currentRecommendationItemId = -1;
    private volatile Map<Integer, ItemMetadata> latestMetadata = Collections.emptyMap();
    private volatile Map<Integer, MarketObservation> latestObservations = Collections.emptyMap();
    private volatile Map<Integer, MarketActivityAnalyzer.Signal> latestActivitySignals = Collections.emptyMap();
    private volatile Map<Integer, Map<String, MarketTrendAnalyzer.Signal>> latestTrendSignals = Collections.emptyMap();
    private final JTextArea output = new JTextArea();
    private final JTextArea fillsOutput = new JTextArea();
    private final JTextArea offersOutput = new JTextArea();
    private volatile List<ActiveOfferReview> latestActiveOffers = Collections.emptyList();
    private final JTextArea ownedOutput = new JTextArea();
    private final JPanel riskRows = new JPanel();
    private IntConsumer ignoreRiskAction = itemId -> { };
    private IntFunction<BufferedImage> itemIconProvider = itemId -> null;
    private final JButton refreshButton = new JButton("Refresh market data");
    private Runnable refreshAction = () -> { };
    private BiConsumer<Integer, String> historyAction = (itemId, lookback) -> { };
    private Consumer<QuickSetTrade> quickSetAction = trade -> { };

    public HeoaFlipsPanel()
    {
        super(false);
        setLayout(new BorderLayout(6, 6));
        setBorder(BorderFactory.createEmptyBorder(7, 7, 7, 7));
        setPreferredSize(new Dimension(320, 650));
        JLabel heading = new JLabel("STEEZY FLIPS");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 17f));
        output.setEditable(false);
        fillsOutput.setEditable(false);
        offersOutput.setEditable(false);
        ownedOutput.setEditable(false);
        scannerRows.setLayout(new BoxLayout(scannerRows, BoxLayout.Y_AXIS));
        scannerRows.add(new JLabel("Waiting for fresh market prices..."));
        slotRotationRows.setLayout(new BoxLayout(slotRotationRows, BoxLayout.Y_AXIS));
        slotRotationRows.add(new JLabel("Waiting for live GE slot review..."));
        riskRows.setLayout(new BoxLayout(riskRows, BoxLayout.Y_AXIS));

        JPanel profitBlock = new JPanel();
        profitBlock.setLayout(new BoxLayout(profitBlock, BoxLayout.Y_AXIS));
        profitBlock.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createEtchedBorder(),
            BorderFactory.createEmptyBorder(6, 7, 6, 7)));
        JLabel profitCaption = new JLabel("REALIZED PROFIT / LOSS");
        profitCaption.setFont(profitCaption.getFont().deriveFont(Font.BOLD, 10f));
        periodProfitLabel.setFont(periodProfitLabel.getFont().deriveFont(Font.BOLD, 21f));
        unrealizedLabel.setFont(unrealizedLabel.getFont().deriveFont(10f));
        profitBlock.add(profitCaption);
        profitBlock.add(periodProfitLabel);
        hourlyTargetLabel.setFont(hourlyTargetLabel.getFont().deriveFont(Font.BOLD, 11f));
        profitBlock.add(hourlyTargetLabel);
        threeHourTargetLabel.setFont(threeHourTargetLabel.getFont().deriveFont(Font.PLAIN, 10f));
        profitBlock.add(threeHourTargetLabel);
        profitBlock.add(unrealizedLabel);

        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(heading);
        header.add(Box.createVerticalStrut(5));
        header.add(profitBlock);
        header.add(Box.createVerticalStrut(5));
        header.add(status);
        header.add(refreshButton);
        refreshButton.setAlignmentX(LEFT_ALIGNMENT);
        refreshButton.addActionListener(event -> refreshAction.run());

        itemSearch.setToolTipText("Search an item by name or exact item ID.");
        itemSearch.setMaximumSize(new Dimension(Integer.MAX_VALUE, 27));
        itemSearch.getDocument().addDocumentListener(new DocumentListener()
        {
            @Override public void insertUpdate(DocumentEvent event) { applyScannerFilter(); }
            @Override public void removeUpdate(DocumentEvent event) { applyScannerFilter(); }
            @Override public void changedUpdate(DocumentEvent event) { applyScannerFilter(); }
        });

        JPanel recommendationPanel = new JPanel(new BorderLayout(4, 4));
        recommendationPanel.setBorder(BorderFactory.createTitledBorder("BEST CURRENT TRADES"));
        JPanel recommendationHeader = new JPanel();
        recommendationHeader.setLayout(new BoxLayout(recommendationHeader, BoxLayout.Y_AXIS));
        recommendationHeader.add(scannerStatus);
        recommendationHeader.add(capitalStatus);
        recommendationHeader.add(itemSearch);
        recommendationPanel.add(recommendationHeader, BorderLayout.NORTH);
        JPanel scannerContent = new JPanel();
        scannerContent.setLayout(new BoxLayout(scannerContent, BoxLayout.Y_AXIS));
        slotRotationRows.setBorder(BorderFactory.createTitledBorder("GE SLOT ROTATION WATCH"));
        scannerContent.add(slotRotationRows);
        scannerContent.add(scannerRows);
        recommendationPanel.add(scannerContent, BorderLayout.CENTER);
        riskRows.add(new JLabel("No open-position loss alerts."));
        JScrollPane riskScroll = new JScrollPane(riskRows);
        riskScroll.setBorder(BorderFactory.createTitledBorder("OPEN POSITION EXIT ALERTS"));
        riskScroll.setPreferredSize(new Dimension(300, 105));
        recommendationPanel.add(riskScroll, BorderLayout.SOUTH);
        JScrollPane recommendationsScroll = new JScrollPane(recommendationPanel);
        recommendationsScroll.setBorder(null);
        recommendationsScroll.getVerticalScrollBar().setUnitIncrement(14);

        JPanel strategyPane = new JPanel();
        strategyPane.setLayout(new BoxLayout(strategyPane, BoxLayout.Y_AXIS));
        strategyPane.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createTitledBorder("TRADE STRATEGY SETTINGS"),
            BorderFactory.createEmptyBorder(3, 4, 4, 4)));
        timeframeButtons = new JPanel(new GridLayout(1, 5, 3, 0));
        String[] timeframes = {"5m", "30m", "2h", "8h", "24h"};
        javax.swing.ButtonGroup timeframeGroup = new javax.swing.ButtonGroup();
        for (String timeframe : timeframes)
        {
            javax.swing.JToggleButton button = new javax.swing.JToggleButton(timeframe);
            button.setMargin(new java.awt.Insets(3, 2, 3, 2));
            button.setFocusable(false);
            button.setSelected(timeframe.equals(strategyTimeframe));
            button.addActionListener(event ->
            {
                strategyTimeframe = timeframe;
                updateStrategyButtonSelection(timeframeButtons, timeframe);
                strategySettingsAction.accept(strategyTimeframe, strategyRisk);
                profitTimeframeAction.run();
                applyScannerFilter();
            });
            timeframeGroup.add(button);
            timeframeButtons.add(button);
        }
        riskButtons = new JPanel(new GridLayout(1, 3, 3, 0));
        javax.swing.ButtonGroup riskGroup = new javax.swing.ButtonGroup();
        String[] riskLevels = {"Low", "Medium", "High"};
        for (String level : riskLevels)
        {
            javax.swing.JToggleButton button = new javax.swing.JToggleButton(level);
            button.setMargin(new java.awt.Insets(3, 3, 3, 3));
            button.setFocusable(false);
            button.setSelected(level.equals(strategyRisk));
            button.addActionListener(event ->
            {
                strategyRisk = level;
                updateStrategyButtonSelection(riskButtons, level);
                strategySettingsAction.accept(strategyTimeframe, strategyRisk);
                applyScannerFilter();
            });
            riskGroup.add(button);
            riskButtons.add(button);
        }
        strategyPane.add(new JLabel("Trade window"));
        strategyPane.add(timeframeButtons);
        strategyPane.add(Box.createVerticalStrut(5));
        strategyPane.add(new JLabel("Risk tolerance"));
        strategyPane.add(riskButtons);
        JLabel note = new JLabel("Targets guide ranking; fills and returns are not guaranteed.");
        note.setFont(note.getFont().deriveFont(9f));
        strategyPane.add(note);

        JPanel main = new JPanel(new BorderLayout(5, 5));
        main.add(header, BorderLayout.NORTH);
        main.add(recommendationsScroll, BorderLayout.CENTER);
        main.add(strategyPane, BorderLayout.SOUTH);
        add(main, BorderLayout.CENTER);
    }

    private static void updateStrategyButtonSelection(JPanel buttons, String selected)
    {
        for (java.awt.Component component : buttons.getComponents())
        {
            if (component instanceof javax.swing.JToggleButton)
            {
                javax.swing.JToggleButton button = (javax.swing.JToggleButton) component;
                button.setSelected(button.getText().equals(selected));
            }
        }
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

    public void setCapitalSnapshot(long availableGp, int freeSlots, boolean bankSnapshotObserved)
    {
        setCapitalSnapshot(availableGp, freeSlots, bankSnapshotObserved,
            Collections.emptyMap(), false);
    }

    public void setCapitalSnapshot(long availableGp, int freeSlots, boolean bankSnapshotObserved,
                                   Map<Integer, Integer> remainingLimits, boolean limitHistoryReady)
    {
        availableCapitalGp = Math.max(0L, availableGp);
        availableGeSlots = Math.max(0, Math.min(8, freeSlots));
        bankCapitalObserved = bankSnapshotObserved;
        latestRemainingLimits = remainingLimits == null
            ? Collections.emptyMap() : Collections.unmodifiableMap(new java.util.HashMap<>(remainingLimits));
        buyLimitHistoryReady = limitHistoryReady;
        SwingUtilities.invokeLater(() ->
        {
            capitalStatus.setText("INVENTORY CASH: " + formatPrice(availableCapitalGp)
                + " • free GE slots: " + availableGeSlots
                + (bankCapitalObserved ? " • bank holdings tracked separately" : " • inventory snapshot only")
                + (buyLimitHistoryReady ? " • buy limits tracked" : " • buy-limit history warming"));
            applyScannerFilter();
        });
    }

    public void setProfitTimeframeAction(Runnable action)
    {
        this.profitTimeframeAction = action == null ? () -> { } : action;
    }

    public void setStrategySettingsAction(java.util.function.BiConsumer<String, String> action)
    {
        strategySettingsAction = action == null ? (timeframe, risk) -> { } : action;
    }

    public void setStrategySettings(String timeframe, String risk)
    {
        if (timeframe != null && java.util.Arrays.asList("5m", "30m", "2h", "8h", "24h").contains(timeframe))
        {
            strategyTimeframe = timeframe;
            updateStrategyButtonSelection(timeframeButtons, timeframe);
        }
        if (risk != null && java.util.Arrays.asList("Low", "Medium", "High").contains(risk))
        {
            strategyRisk = risk;
            updateStrategyButtonSelection(riskButtons, risk);
        }
        SwingUtilities.invokeLater(this::applyScannerFilter);
    }

    public long getProfitTimeframeMillis()
    {
        return getStrategyTimeframeMillis();
    }

    public long getStrategyTimeframeMillis()
    {
        if ("5m".equals(strategyTimeframe)) return TimeUnit.MINUTES.toMillis(5);
        if ("30m".equals(strategyTimeframe)) return TimeUnit.MINUTES.toMillis(30);
        if ("8h".equals(strategyTimeframe)) return TimeUnit.HOURS.toMillis(8);
        if ("24h".equals(strategyTimeframe)) return TimeUnit.HOURS.toMillis(24);
        return TimeUnit.HOURS.toMillis(2);
    }

    public String getStrategyTimeframeLabel() { return strategyTimeframe; }
    public String getStrategyRisk() { return strategyRisk; }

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


    public void showHourlyPerformance(long realizedLastHourGp, int oneHourSellFills,
                                      long realizedLastThreeHoursGp, int threeHourSellFills)
    {
        SwingUtilities.invokeLater(() ->
        {
            String oneHour = oneHourSellFills > 0 ? formatSignedGp(realizedLastHourGp)
                : "No completed sell fills";
            long progress = Math.round((double) realizedLastHourGp / 1_000_000.0d * 100.0d);
            hourlyTargetLabel.setText("Tracked 1H realized: " + oneHour + " • target 1,000,000 GP/hr"
                + (oneHourSellFills > 0 ? " (" + progress + "%)" : ""));
            hourlyTargetLabel.setForeground(oneHourSellFills > 0 && realizedLastHourGp >= 1_000_000L
                ? new java.awt.Color(35, 145, 75) : javax.swing.UIManager.getColor("Label.foreground"));
            String threeHour = threeHourSellFills > 0
                ? formatSignedGp(realizedLastThreeHoursGp / 3L) + "/hr average"
                : "No matched sales in 3h";
            threeHourTargetLabel.setText("Tracked 3H average: " + threeHour);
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
                    JLabel title = itemNameLabel(alert.getItemId(), name + " • " + String.format("%,d", alert.getQuantity()));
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

    public void setQuickSetAction(Consumer<QuickSetTrade> action)
    {
        this.quickSetAction = action == null ? trade -> { } : action;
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
                "Steezy Flips — " + itemName + " (" + lookback + ")", JOptionPane.INFORMATION_MESSAGE);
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
            scannerRows.add(new JLabel("Enable 'Market data' in Steezy Flips settings."));
            scannerRows.revalidate();
            scannerRows.repaint();
            output.setText("Enable 'Market data' in Steezy Flips settings to connect.\n"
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
        showData(metadata, observations, activitySignals, Collections.emptyMap(), Collections.emptyMap());
    }

    public void showData(Map<Integer, ItemMetadata> metadata,
                         Map<Integer, MarketObservation> observations,
                         Map<Integer, MarketActivityAnalyzer.Signal> activitySignals,
                         Map<Integer, Map<String, MarketTrendAnalyzer.Signal>> trendSignals)
    {
        showData(metadata, observations, activitySignals, trendSignals, Collections.emptyMap());
    }

    public void showData(Map<Integer, ItemMetadata> metadata,
                         Map<Integer, MarketObservation> observations,
                         Map<Integer, MarketActivityAnalyzer.Signal> activitySignals,
                         Map<Integer, Map<String, MarketTrendAnalyzer.Signal>> trendSignals,
                         Map<Integer, MarketVolumeObservation> hourlyVolumes)
    {
        Map<Integer, ItemMetadata> safeMetadata = metadata == null ? Collections.emptyMap() : metadata;
        Map<Integer, MarketObservation> safeObservations =
            observations == null ? Collections.emptyMap() : observations;
        Map<Integer, MarketActivityAnalyzer.Signal> safeSignals =
            activitySignals == null ? Collections.emptyMap() : activitySignals;
        Map<Integer, Map<String, MarketTrendAnalyzer.Signal>> safeTrendSignals =
            trendSignals == null ? Collections.emptyMap() : trendSignals;
        Map<Integer, MarketVolumeObservation> safeHourlyVolumes =
            hourlyVolumes == null ? Collections.emptyMap() : hourlyVolumes;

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
            long netPerItem = MarketMath.calculateNetProfit(buyPrice, sellPrice, item == null ? null : item.getName());
            opportunities.add(new Opportunity(
                observation.getItemId(),
                item == null ? "Item " + observation.getItemId() : item.getName(),
                buyPrice,
                sellPrice,
                netPerItem,
                item == null ? null : item.getBuyLimit(),
                Math.max(observation.getBuyAgeSeconds(now), observation.getSellAgeSeconds(now)),
                safeHourlyVolumes.get(observation.getItemId())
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
            latestTrendSignals = safeTrendSignals;
            scannerStatus.setText(opportunities.size() + " items with two fresh price sides • horizon trend filters applied");
            renderOpportunities(opportunities);
            renderSlotRotation(latestActiveOffers);
            output.setText(renderedFeed);
            output.setCaretPosition(0);
        });
    }

    public void advanceRecommendationAfterBuyPlaced(int itemId)
    {
        SwingUtilities.invokeLater(() ->
        {
            if (currentRecommendationItemId == itemId)
            {
                skippedRecommendationIds.add(itemId);
                currentRecommendationItemId = -1;
                quickSetAction.accept(null);
                applyScannerFilter();
            }
        });
    }

    public void advanceRecommendationAfterBuyFill(int itemId)
    {
        advanceRecommendationAfterBuyPlaced(itemId);
    }

    private void applyScannerFilter()
    {
        String query = itemSearch.getText() == null ? "" : itemSearch.getText().trim().toLowerCase(java.util.Locale.ROOT);
        if (query.isEmpty())
        {
            scannerStatus.setText(latestOpportunities.size()
                + " items with two fresh price sides • selected horizon and risk applied");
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
                    long estimate = MarketMath.calculateNetProfit(lowPrice, highPrice, item.getName());
                    JLabel estimateLabel = new JLabel(formatSignedGp(estimate));
                    estimateLabel.setFont(estimateLabel.getFont().deriveFont(Font.BOLD, 12f));
                    estimateLabel.setForeground(estimate > 0L
                        ? new java.awt.Color(35, 145, 75)
                        : estimate < 0L ? new java.awt.Color(190, 55, 55)
                            : javax.swing.UIManager.getColor("Label.foreground"));
                    card.add(estimateLabel);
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

    private MarketTrendAnalyzer.Signal trendSignal(int itemId)
    {
        Map<String, MarketTrendAnalyzer.Signal> byHorizon = latestTrendSignals.get(itemId);
        return byHorizon == null ? null : byHorizon.get(strategyTimeframe);
    }

    private void renderOpportunities(List<Opportunity> opportunities)
    {
        scannerRows.removeAll();
        List<Opportunity> ranked = new ArrayList<>();
        for (Opportunity opportunity : opportunities)
        {
            MarketTrendAnalyzer.Signal signal = trendSignal(opportunity.itemId);
            if (StrategyAdvisor.isAllowedTrend(opportunity.netPerItem, signal,
                strategyTimeframe, strategyRisk))
            {
                ranked.add(opportunity);
            }
        }
        Map<Integer, HourlyOpportunityEstimator.Estimate> hourlyEstimates = new java.util.HashMap<>();
        long nowEpochSeconds = Instant.now().getEpochSecond();
        CapitalPlanner.Risk sizingRisk = "Low".equals(strategyRisk) ? CapitalPlanner.Risk.LOW
            : "High".equals(strategyRisk) ? CapitalPlanner.Risk.AGGRESSIVE : CapitalPlanner.Risk.BALANCED;
        for (Opportunity opportunity : ranked)
        {
            Integer remaining = latestRemainingLimits.get(opportunity.itemId);
            Integer sizingLimit = buyLimitHistoryReady ? remaining : opportunity.buyLimit;
            CapitalPlanner.Plan plan = sizingLimit != null && sizingLimit > 0
                ? CapitalPlanner.plan(availableCapitalGp, availableGeSlots, sizingRisk,
                    opportunity.buyPrice, sizingLimit) : null;
            long plannedQuantity = plan == null ? 0L : plan.getQuantity();
            long perHourLimit = sizingLimit == null ? 0L : Math.max(1L, (sizingLimit.longValue() + 3L) / 4L);
            hourlyEstimates.put(opportunity.itemId, HourlyOpportunityEstimator.estimate(
                opportunity.netPerItem, plannedQuantity, opportunity.hourlyVolume,
                nowEpochSeconds, strategyRisk, perHourLimit));
        }
        ranked.sort((left, right) ->
        {
            HourlyOpportunityEstimator.Estimate le = hourlyEstimates.get(left.itemId);
            HourlyOpportunityEstimator.Estimate re = hourlyEstimates.get(right.itemId);
            boolean la = le != null && le.isAvailable();
            boolean ra = re != null && re.isAvailable();
            if (la != ra) return la ? -1 : 1;
            if (la)
            {
                int byHourlyGp = Long.compare(re.getEstimatedNetGp(), le.getEstimatedNetGp());
                if (byHourlyGp != 0) return byHourlyGp;
            }
            double leftScore = StrategyAdvisor.scoreTrend(left.netPerItem, trendSignal(left.itemId), strategyTimeframe);
            double rightScore = StrategyAdvisor.scoreTrend(right.netPerItem, trendSignal(right.itemId), strategyTimeframe);
            return Double.compare(rightScore, leftScore);
        });

        boolean allRecommendationsReviewed = false;
        if (!ranked.isEmpty())
        {
            Opportunity selected = null;
            if (currentRecommendationItemId > 0)
            {
                for (Opportunity candidate : ranked)
                {
                    if (candidate.itemId == currentRecommendationItemId)
                    {
                        selected = candidate;
                        break;
                    }
                }
            }
            if (selected == null)
            {
                for (Opportunity candidate : ranked)
                {
                    if (!skippedRecommendationIds.contains(candidate.itemId))
                    {
                        selected = candidate;
                        break;
                    }
                }
            }
            if (selected == null)
            {
                allRecommendationsReviewed = true;
            }
            else
            {
                currentRecommendationItemId = selected.itemId;
                ranked = Collections.singletonList(selected);
            }
        }

        if (ranked.isEmpty())
        {
            if (allRecommendationsReviewed)
            {
                scannerRows.add(new JLabel("You've reviewed every current suggestion."));
                JButton restart = new JButton("Restart suggestions");
                restart.addActionListener(event ->
                {
                    skippedRecommendationIds.clear();
                    currentRecommendationItemId = -1;
                    applyScannerFilter();
                });
                scannerRows.add(restart);
            }
            else
            {
                scannerRows.add(new JLabel("No trades currently match " + strategyRisk.toLowerCase()
                    + " risk for the " + strategyTimeframe + " window."));
                scannerRows.add(new JLabel("The selected horizon may still be warming up; stronger matching trend data is required for this risk setting."));
            }
        }
        else
        {
            int count = 1;
            for (int i = 0; i < count; i++)
            {
                Opportunity opportunity = ranked.get(i);
                MarketTrendAnalyzer.Signal activity = trendSignal(opportunity.itemId);
                JPanel card = new JPanel();
                card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
                card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createEtchedBorder(),
                    BorderFactory.createEmptyBorder(5, 6, 5, 6)));

                JLabel name = itemNameLabel(opportunity.itemId, opportunity.name);
                name.setFont(name.getFont().deriveFont(Font.BOLD, 13f));
                JLabel buy = new JLabel("BUY at: " + formatPrice(opportunity.buyPrice));
                buy.setFont(buy.getFont().deriveFont(Font.BOLD, 12f));
                Integer remainingLimit = latestRemainingLimits.get(opportunity.itemId);
                Integer sizingLimit = buyLimitHistoryReady ? remainingLimit : opportunity.buyLimit;
                CapitalPlanner.Plan sizing = sizingLimit != null && sizingLimit > 0
                    ? CapitalPlanner.plan(availableCapitalGp, availableGeSlots, sizingRisk,
                        opportunity.buyPrice, sizingLimit)
                    : null;
                long quantity = sizing == null ? 0L : sizing.getQuantity();
                long totalProfit = quantity > 0L && opportunity.netPerItem > Long.MAX_VALUE / quantity
                    ? Long.MAX_VALUE : opportunity.netPerItem * quantity;
                JLabel profit = new JLabel(quantity > 0L
                    ? formatSignedGp(totalProfit) : "Total profit: unavailable");
                profit.setFont(profit.getFont().deriveFont(Font.BOLD, 13f));
                profit.setForeground(quantity > 0L
                    ? new java.awt.Color(35, 145, 75)
                    : javax.swing.UIManager.getColor("Label.foreground"));
                card.add(name);
                card.add(buy);
                card.add(profit);
                card.add(new JLabel("Suggested quantity: "
                    + (quantity > 0L ? String.format("%,d", quantity) : "unavailable")));
                card.add(new JLabel("Estimated buy cost: "
                    + (sizing == null || quantity <= 0L ? "unavailable" : formatPrice(sizing.getCapitalGp()))));
                card.add(new JLabel("Recent sell reference: " + formatPrice(opportunity.sellPrice)));
                long taxPerItem = MarketMath.calculateTax(opportunity.sellPrice, opportunity.name);
                long totalTax = quantity > 0L && taxPerItem > Long.MAX_VALUE / quantity
                    ? Long.MAX_VALUE : taxPerItem * quantity;
                card.add(new JLabel("Estimated GE tax: " + formatPrice(taxPerItem)
                    + "/item • " + formatPrice(totalTax) + " at suggested quantity"));

                HourlyOpportunityEstimator.Estimate hourlyEstimate = hourlyEstimates.get(opportunity.itemId);
                card.add(new JLabel(hourlyEstimate == null || !hourlyEstimate.isAvailable()
                    ? "Hourly GP potential: unavailable (" + (hourlyEstimate == null ? "no volume data" : hourlyEstimate.getReason()) + ")"
                    : "Volume-based estimate (not a fill prediction): " + formatSignedGp(hourlyEstimate.getEstimatedNetGp())
                        + "/hr • ~" + String.format("%,d", hourlyEstimate.getEstimatedQuantity())
                        + " items/hr (" + hourlyEstimate.getParticipationPercent() + "% volume share)"));
                String limitText = opportunity.buyLimit == null || opportunity.buyLimit <= 0
                    ? "unknown"
                    : !buyLimitHistoryReady
                        ? String.format("prior usage unknown; provisional cap %,d", opportunity.buyLimit)
                    : remainingLimit == null ? "unavailable"
                    : String.format("%,d remaining in current window", remainingLimit);
                card.add(new JLabel("Buy-limit allowance: " + limitText));
                card.add(new JLabel("Market horizon: " + strategyTimeframe
                    + " (not a fill-time prediction)"));
                String trendLabel = activity == null || !activity.hasData()
                    ? "warming up horizon history"
                    : activity.getLevel().name().replace('_', ' ').toLowerCase(java.util.Locale.ROOT)
                        + String.format(" (%.2f%% trend)", activity.getPriceChangePercent());
                card.add(new JLabel("Risk: " + strategyRisk + " • " + trendLabel));
                card.add(new JLabel("Market data age: " + opportunity.ageSeconds + "s"
                    + (opportunity.buyLimit == null ? " • buy limit unknown"
                        : " • 4h limit " + String.format("%,d", opportunity.buyLimit))));
                JButton copyBuyPriceButton = new JButton("Copy buy price");
                copyBuyPriceButton.setMargin(new java.awt.Insets(2, 6, 2, 6));
                copyBuyPriceButton.setEnabled(quantity > 0L);
                copyBuyPriceButton.addActionListener(event ->
                    copyToClipboard(String.valueOf(opportunity.buyPrice), "Buy price copied."));
                JButton historyButton = new JButton("Price history");
                historyButton.setMargin(new java.awt.Insets(2, 6, 2, 6));
                historyButton.addActionListener(event -> historyAction.accept(opportunity.itemId, "7d"));
                JButton skipButton = new JButton("Skip → Next");
                skipButton.setMargin(new java.awt.Insets(2, 6, 2, 6));
                skipButton.addActionListener(event ->
                {
                    skippedRecommendationIds.add(opportunity.itemId);
                    currentRecommendationItemId = -1;
                    quickSetAction.accept(null);
                    applyScannerFilter();
                });
                JPanel actions = new JPanel(new FlowLayout(FlowLayout.LEFT, 0, 1));
                actions.add(copyBuyPriceButton);
                actions.add(skipButton);
                actions.add(historyButton);
                card.add(actions);
                if (quantity > 0L)
                {
                    quickSetAction.accept(new QuickSetTrade(opportunity.itemId, opportunity.name,
                        opportunity.buyPrice, opportunity.sellPrice, quantity,
                        Math.max(0L, Instant.now().getEpochSecond() - opportunity.ageSeconds)));
                }
                card.setAlignmentX(LEFT_ALIGNMENT);
                scannerRows.add(card);
                scannerRows.add(Box.createVerticalStrut(5));
            }
        }
        scannerStatus.setText(ranked.size() + " matches • " + strategyTimeframe
            + " market horizon • " + strategyRisk + " risk");
        scannerRows.revalidate();
        scannerRows.repaint();
    }

    /**
     * Compares full GE slots against newly scanned opportunities. This is a
     * human-reviewed rotation suggestion only; it never cancels or submits offers.
     */
    private void renderSlotRotation(List<ActiveOfferReview> activeOffers)
    {
        slotRotationRows.removeAll();
        List<ActiveOfferReview> safeOffers = activeOffers == null
            ? Collections.emptyList() : activeOffers;
        for (ActiveOfferReview offer : safeOffers)
        {
            JPanel offerCard = createOfferStatusCard(offer);
            offerCard.setAlignmentX(LEFT_ALIGNMENT);
            slotRotationRows.add(offerCard);
            slotRotationRows.add(Box.createVerticalStrut(3));
        }
        if (availableGeSlots > 0)
        {
            slotRotationRows.add(new JLabel(availableGeSlots
                + " GE slot(s) currently free. No replacement is needed to open a slot."));
            slotRotationRows.revalidate();
            slotRotationRows.repaint();
            return;
        }

        Opportunity selectedReplacement = null;
        long selectedReplacementGpPerHour = 0L;
        for (Opportunity candidate : latestOpportunities)
        {
            if (!isRotationCandidate(candidate)) continue;
            long estimate = estimateHourlyGp(candidate);
            if (estimate > selectedReplacementGpPerHour)
            {
                selectedReplacement = candidate;
                selectedReplacementGpPerHour = estimate;
            }
        }

        if (safeOffers.isEmpty())
        {
            slotRotationRows.add(new JLabel("All slots appear occupied, but no active offers were readable yet."));
        }
        else if (selectedReplacement == null)
        {
            slotRotationRows.add(new JLabel("All slots are occupied. No fresh, buy-limit-aware replacement has enough volume evidence yet."));
        }
        else
        {
            final Opportunity replacementChoice = selectedReplacement;
            final long replacementGpPerHour = selectedReplacementGpPerHour;
            int suggestions = 0;
            for (ActiveOfferReview offer : safeOffers)
            {
                if (offer.getSide() != OfferAdvisor.Side.BUY
                    || offer.getItemId() == replacementChoice.itemId
                    || !isSlowBuyOffer(offer))
                {
                    continue;
                }
                long currentEstimate = estimateForItem(offer.getItemId());
                if (currentEstimate > 0L
                    && replacementGpPerHour < currentEstimate + Math.max(100_000L, currentEstimate / 4L))
                {
                    continue;
                }

                JPanel suggestion = new JPanel();
                suggestion.setLayout(new BoxLayout(suggestion, BoxLayout.Y_AXIS));
                suggestion.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createEtchedBorder(),
                    BorderFactory.createEmptyBorder(4, 5, 4, 5)));
                JLabel current = itemNameLabel(offer.getItemId(),
                    "Review slot " + (offer.getSlot() + 1) + ": " + offer.getItemName());
                current.setFont(current.getFont().deriveFont(Font.BOLD, 11f));
                suggestion.add(current);
                suggestion.add(new JLabel("Active for: " + formatAge(offer.getAgeSeconds())
                    + " • " + offer.getAdvice().getExplanation()));
                JLabel replacement = itemNameLabel(replacementChoice.itemId,
                    "Possible replacement: " + replacementChoice.name);
                replacement.setFont(replacement.getFont().deriveFont(Font.BOLD, 11f));
                suggestion.add(replacement);
                suggestion.add(new JLabel("Volume-based estimate: "
                    + formatSignedGp(replacementGpPerHour) + "/hr (not a fill prediction)"));
                if (currentEstimate > 0L)
                {
                    suggestion.add(new JLabel("Current item's comparable estimate: "
                        + formatSignedGp(currentEstimate) + "/hr"));
                }
                suggestion.add(new JLabel("Only consider switching after checking the live offer and any partial fills."));
                JButton select = new JButton("Select replacement trade");
                select.setToolTipText("Selects the replacement for quick-entry; it does not cancel the current offer.");
                select.addActionListener(event ->
                {
                    Integer limit = latestRemainingLimits.get(replacementChoice.itemId);
                    Integer sizingLimit = buyLimitHistoryReady ? limit : replacementChoice.buyLimit;
                    CapitalPlanner.Risk risk = "Low".equals(strategyRisk) ? CapitalPlanner.Risk.LOW
                        : "High".equals(strategyRisk) ? CapitalPlanner.Risk.AGGRESSIVE : CapitalPlanner.Risk.BALANCED;
                    CapitalPlanner.Plan plan = sizingLimit != null && sizingLimit > 0
                        ? CapitalPlanner.plan(availableCapitalGp, 1, risk,
                            replacementChoice.buyPrice, sizingLimit) : null;
                    long quantity = plan == null ? 0L : plan.getQuantity();
                    if (quantity > 0L)
                    {
                        quickSetAction.accept(new QuickSetTrade(replacementChoice.itemId,
                            replacementChoice.name, replacementChoice.buyPrice, replacementChoice.sellPrice,
                            quantity, Instant.now().getEpochSecond()));
                        status.setText("Replacement selected. Review/cancel the old GE offer yourself before creating the new one.");
                    }
                });
                suggestion.add(select);
                suggestion.setAlignmentX(LEFT_ALIGNMENT);
                slotRotationRows.add(suggestion);
                slotRotationRows.add(Box.createVerticalStrut(4));
                suggestions++;
            }
            if (suggestions == 0)
            {
                slotRotationRows.add(new JLabel("All 8 slots are occupied, but none of the current buy offers has a clear, evidence-backed replacement advantage."));
                slotRotationRows.add(new JLabel("The scanner continues refreshing in the background; no offer will be changed automatically."));
            }
        }
        slotRotationRows.revalidate();
        slotRotationRows.repaint();
    }

    private JPanel createOfferStatusCard(ActiveOfferReview offer)
    {
        java.awt.Color accent;
        java.awt.Color tint;
        String statusText;
        String detail = offer.getAdvice() == null ? "Review offer details." : offer.getAdvice().getExplanation();
        if (offer.getState() == ActiveOfferReview.State.COMPLETED)
        {
            accent = new java.awt.Color(35, 155, 85);
            tint = new java.awt.Color(35, 155, 85, 24);
            statusText = "COMPLETED";
        }
        else if (offer.getState() == ActiveOfferReview.State.CANCELLED)
        {
            accent = new java.awt.Color(220, 165, 25);
            tint = new java.awt.Color(245, 195, 45, 35);
            statusText = "CANCELLED • REVIEW / REPLACE";
        }
        else if (offer.getAdvice() != null
            && (offer.getAdvice().getAction() == OfferAdvisor.Action.BUY_PRICE_ABOVE_RECENT_RANGE
                || offer.getAdvice().getAction() == OfferAdvisor.Action.SELL_PRICE_BELOW_RECENT_RANGE))
        {
            accent = new java.awt.Color(215, 55, 55);
            tint = new java.awt.Color(220, 45, 45, 28);
            statusText = "CANCEL / REPRICE REVIEW";
        }
        else if (offer.getAdvice() != null
            && offer.getAdvice().getAction() == OfferAdvisor.Action.BUY_REPRICE_SUGGESTED)
        {
            accent = new java.awt.Color(35, 145, 105);
            tint = new java.awt.Color(35, 145, 105, 28);
            statusText = "PROFIT-CHECKED REPRICE OPTION";
        }
        else if (offer.getAgeSeconds() >= 600L
            || (offer.getAdvice() != null
                && (offer.getAdvice().getAction() == OfferAdvisor.Action.BUY_PRICE_BELOW_RECENT_RANGE
                    || offer.getAdvice().getAction() == OfferAdvisor.Action.SELL_PRICE_ABOVE_RECENT_RANGE
                    || offer.getAdvice().getAction() == OfferAdvisor.Action.WAIT_FOR_FRESH_DATA
                    || offer.getAdvice().getAction() == OfferAdvisor.Action.REVIEW_BUY_RISK
                    || offer.getAdvice().getAction() == OfferAdvisor.Action.REVIEW_SELL_PRESSURE)))
        {
            accent = new java.awt.Color(220, 165, 25);
            tint = new java.awt.Color(245, 195, 45, 35);
            statusText = "SLOW / FAILED-FILL • REVIEW REPLACE";
        }
        else
        {
            accent = javax.swing.UIManager.getColor("Component.border");
            if (accent == null) accent = java.awt.Color.GRAY;
            tint = javax.swing.UIManager.getColor("Panel.background");
            statusText = "ACTIVE • MONITORING";
        }

        JPanel card = new JPanel();
        card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
        card.setBackground(tint);
        card.setOpaque(true);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(accent, 2, true),
                BorderFactory.createLineBorder(new java.awt.Color(accent.getRed(), accent.getGreen(),
                    accent.getBlue(), 90), 3, true)),
            BorderFactory.createEmptyBorder(4, 6, 4, 6)));
        JLabel title = itemNameLabel(offer.getItemId(),
            "GE " + (offer.getSlot() + 1) + " • " + offer.getSide() + " • " + offer.getItemName());
        title.setFont(title.getFont().deriveFont(Font.BOLD, 11f));
        JLabel state = new JLabel(statusText);
        state.setFont(state.getFont().deriveFont(Font.BOLD, 10f));
        state.setForeground(accent);
        card.add(title);
        card.add(state);
        card.add(new JLabel("Offer " + formatPrice(offer.getOfferPrice())
            + " • filled " + offer.getFilledQuantity() + "/" + offer.getTotalQuantity()
            + " • age " + formatAge(offer.getAgeSeconds())));
        card.add(new JLabel(detail));
        if (offer.getAdvice() != null && offer.getAdvice().getSuggestedPrice() != null)
        {
            card.add(new JLabel("Indicative buy review: " + formatPrice(offer.getAdvice().getSuggestedPrice())
                + " • recent trade reference only; manually review before changing the offer."));
        }
        return card;
    }

    private boolean isRotationCandidate(Opportunity candidate)
    {
        if (candidate == null || candidate.netPerItem <= 0L
            || candidate.ageSeconds > 180L
            || !StrategyAdvisor.isAllowedTrend(candidate.netPerItem,
                trendSignal(candidate.itemId), strategyTimeframe, strategyRisk)) return false;
        for (ActiveOfferReview offer : latestActiveOffers)
        {
            if (offer.getItemId() == candidate.itemId) return false;
        }
        return estimateHourlyGp(candidate) > 0L;
    }

    private boolean isSlowBuyOffer(ActiveOfferReview offer)
    {
        OfferAdvisor.Action action = offer.getAdvice() == null
            ? OfferAdvisor.Action.CHECK_INPUT : offer.getAdvice().getAction();
        return offer.getAgeSeconds() >= 600L
            || action == OfferAdvisor.Action.BUY_PRICE_BELOW_RECENT_RANGE
            || action == OfferAdvisor.Action.WAIT_FOR_FRESH_DATA;
    }

    private long estimateForItem(int itemId)
    {
        for (Opportunity opportunity : latestOpportunities)
        {
            if (opportunity.itemId == itemId) return estimateHourlyGp(opportunity);
        }
        return 0L;
    }

    private long estimateHourlyGp(Opportunity opportunity)
    {
        Integer remaining = latestRemainingLimits.get(opportunity.itemId);
        Integer sizingLimit = buyLimitHistoryReady ? remaining : opportunity.buyLimit;
        CapitalPlanner.Risk risk = "Low".equals(strategyRisk) ? CapitalPlanner.Risk.LOW
            : "High".equals(strategyRisk) ? CapitalPlanner.Risk.AGGRESSIVE : CapitalPlanner.Risk.BALANCED;
        CapitalPlanner.Plan plan = sizingLimit != null && sizingLimit > 0
            ? CapitalPlanner.plan(availableCapitalGp, Math.max(1, availableGeSlots), risk,
                opportunity.buyPrice, sizingLimit) : null;
        long plannedQuantity = plan == null ? 0L : plan.getQuantity();
        long perHourLimit = sizingLimit == null ? 0L : Math.max(1L, (sizingLimit.longValue() + 3L) / 4L);
        HourlyOpportunityEstimator.Estimate estimate = HourlyOpportunityEstimator.estimate(
            opportunity.netPerItem, plannedQuantity, opportunity.hourlyVolume,
            Instant.now().getEpochSecond(), strategyRisk, perHourLimit);
        return estimate.isAvailable() ? estimate.getEstimatedNetGp() : 0L;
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
        latestActiveOffers = Collections.unmodifiableList(new ArrayList<>(safeOffers));
        SwingUtilities.invokeLater(() -> renderSlotRotation(latestActiveOffers));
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
        private final MarketVolumeObservation hourlyVolume;

        private Opportunity(int itemId, String name, long buyPrice, long sellPrice,
                            long netPerItem, Integer buyLimit, long ageSeconds,
                            MarketVolumeObservation hourlyVolume)
        {
            this.itemId = itemId;
            this.name = name;
            this.buyPrice = buyPrice;
            this.sellPrice = sellPrice;
            this.netPerItem = netPerItem;
            this.buyLimit = buyLimit;
            this.ageSeconds = ageSeconds;
            this.hourlyVolume = hourlyVolume;
        }

        private long getNetPerItem()
        {
            return netPerItem;
        }
    }
}
