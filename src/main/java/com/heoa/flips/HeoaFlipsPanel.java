package com.heoa.flips;

import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.Font;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.Comparator;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import net.runelite.client.ui.PluginPanel;

public class HeoaFlipsPanel extends PluginPanel
{
    private static final DateTimeFormatter TIME_FORMAT =
        DateTimeFormatter.ofPattern("h:mm:ss a").withZone(ZoneId.systemDefault());

    private final JLabel status = new JLabel("Market data is disabled. Enable it in Heoa-Flips settings.");
    private final JTextArea output = new JTextArea();
    private final JButton refreshButton = new JButton("Refresh market data");
    private Runnable refreshAction = () -> { };

    public HeoaFlipsPanel()
    {
        super(false);
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        setPreferredSize(new Dimension(320, 500));

        JLabel heading = new JLabel("HEOA-FLIPS");
        heading.setFont(heading.getFont().deriveFont(Font.BOLD, 18f));

        output.setEditable(false);
        output.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        output.setText("Market observations will appear here.\\n\\n"
            + "Prices are completed-trade observations, not live GE offers.\\n"
            + "A missing or old timestamp is not a usable quote.");

        refreshButton.addActionListener(event -> refreshAction.run());

        JPanel top = new JPanel(new BorderLayout(4, 8));
        top.add(heading, BorderLayout.NORTH);
        top.add(status, BorderLayout.CENTER);
        top.add(refreshButton, BorderLayout.SOUTH);

        add(top, BorderLayout.NORTH);
        add(new JScrollPane(output), BorderLayout.CENTER);
    }

    public void setRefreshAction(Runnable refreshAction)
    {
        this.refreshAction = refreshAction;
    }

    public void setDisabled()
    {
        SwingUtilities.invokeLater(() ->
        {
            status.setText("Market data disabled");
            output.setText("Enable 'Market data' in Heoa-Flips settings to connect.\\n"
                + "This setting is off by default.");
        });
    }

    public void setLoading()
    {
        SwingUtilities.invokeLater(() -> status.setText("Refreshing public market observations..."));
    }

    public void setError(String message)
    {
        SwingUtilities.invokeLater(() -> status.setText(message));
    }

    public void showData(Map<Integer, ItemMetadata> metadata,
                         Map<Integer, MarketObservation> observations)
    {
        Map<Integer, ItemMetadata> safeMetadata = metadata == null ? Collections.emptyMap() : metadata;
        Map<Integer, MarketObservation> safeObservations =
            observations == null ? Collections.emptyMap() : observations;

        long now = Instant.now().getEpochSecond();
        int freshSides = 0;
        int staleSides = 0;
        for (MarketObservation observation : safeObservations.values())
        {
            freshSides += (observation.isBuyFresh(now) ? 1 : 0) + (observation.isSellFresh(now) ? 1 : 0);
            staleSides += (observation.isBuyFresh(now) ? 0 : 1) + (observation.isSellFresh(now) ? 0 : 1);
        }

        StringBuilder text = new StringBuilder();
        text.append("Tracked items: ").append(safeObservations.size()).append("\\n")
            .append("Catalogue items: ").append(safeMetadata.size()).append("\\n")
            .append("Fresh price sides (<= 3 min): ").append(freshSides).append("\\n")
            .append("Stale/missing price sides: ").append(staleSides).append("\\n")
            .append("Updated locally: ").append(TIME_FORMAT.format(Instant.now())).append("\\n\\n")
            .append("LATEST OBSERVATIONS (not order-book quotes)\\n")
            .append("Each side is judged independently.\\n")
            .append("--------------------------------------\\n");

        safeObservations.values().stream()
            .sorted(Comparator.comparingLong((MarketObservation observation) ->
                Math.min(observation.getBuyAgeSeconds(now), observation.getSellAgeSeconds(now))))
            .limit(35)
            .forEach(observation ->
            {
                ItemMetadata item = safeMetadata.get(observation.getItemId());
                String name = item == null ? "Item " + observation.getItemId() : item.getName();
                text.append(name).append("\\n")
                    .append("  Instant-buy: ")
                    .append(formatPrice(observation.getInstantBuyPrice()))
                    .append(" | ").append(formatSide(observation.isBuyFresh(now), observation.getBuyAgeSeconds(now))).append("\\n")
                    .append("  Instant-sell: ")
                    .append(formatPrice(observation.getInstantSellPrice()))
                    .append(" | ").append(formatSide(observation.isSellFresh(now), observation.getSellAgeSeconds(now))).append("\\n");
            });

        text.append("\\nFreshness is a filter, not a profit signal.\\n")
            .append("Public prices can lag actual in-game trades.");

        final String rendered = text.toString();
        SwingUtilities.invokeLater(() ->
        {
            status.setText("Feed received. Freshness checks applied.");
            output.setText(rendered);
            output.setCaretPosition(0);
        });
    }

    private static String formatPrice(Long value)
    {
        return value == null ? "n/a" : String.format("%,d gp", value);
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
}
