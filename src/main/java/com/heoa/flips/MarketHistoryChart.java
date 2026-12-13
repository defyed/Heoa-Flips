package com.heoa.flips;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import javax.swing.JPanel;

/** Lightweight local chart for historical average prices and traded volumes. */
public final class MarketHistoryChart extends JPanel
{
    private static final DateTimeFormatter DATE_FORMAT =
        DateTimeFormatter.ofPattern("MMM d HH:mm").withZone(ZoneId.systemDefault());
    private final List<MarketHistoryPoint> points;

    public MarketHistoryChart(List<MarketHistoryPoint> points)
    {
        List<MarketHistoryPoint> safe = points == null
            ? Collections.emptyList() : new ArrayList<>(points);
        safe.sort(Comparator.comparingLong(MarketHistoryPoint::getTimestamp));
        this.points = Collections.unmodifiableList(safe);
        setPreferredSize(new Dimension(740, 430));
        setBackground(Color.WHITE);
        setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 11));
    }

    @Override
    protected void paintComponent(Graphics graphics)
    {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        try
        {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            int left = 66;
            int right = Math.max(left + 80, getWidth() - 22);
            int top = 28;
            int priceBottom = Math.max(top + 80, (int) (getHeight() * 0.59));
            int volumeTop = priceBottom + 55;
            int volumeBottom = Math.max(volumeTop + 45, getHeight() - 48);
            g.setColor(Color.DARK_GRAY);
            g.drawString("Average price (GP)", left, 16);
            g.drawString("Observed traded volume", left, volumeTop - 27);

            if (points.isEmpty())
            {
                g.drawString("No chart data available.", left, top + 25);
                return;
            }

            double minPrice = Double.POSITIVE_INFINITY;
            double maxPrice = Double.NEGATIVE_INFINITY;
            long maxVolume = 0L;
            for (MarketHistoryPoint point : points)
            {
                if (point.getAverageHighPrice() != null)
                {
                    double value = point.getAverageHighPrice().doubleValue();
                    minPrice = Math.min(minPrice, value);
                    maxPrice = Math.max(maxPrice, value);
                }
                if (point.getAverageLowPrice() != null)
                {
                    double value = point.getAverageLowPrice().doubleValue();
                    minPrice = Math.min(minPrice, value);
                    maxPrice = Math.max(maxPrice, value);
                }
                maxVolume = Math.max(maxVolume, safeVolume(point.getHighPriceVolume()));
                maxVolume = Math.max(maxVolume, safeVolume(point.getLowPriceVolume()));
            }

            if (!Double.isFinite(minPrice) || !Double.isFinite(maxPrice))
            {
                g.drawString("No valid price observations in this history response.", left, top + 25);
                return;
            }
            if (maxPrice <= minPrice)
            {
                double padding = Math.max(1.0, Math.abs(maxPrice) * 0.02);
                minPrice -= padding;
                maxPrice += padding;
            }
            double pricePadding = (maxPrice - minPrice) * 0.08;
            minPrice = Math.max(0.0, minPrice - pricePadding);
            maxPrice += pricePadding;

            g.setStroke(new BasicStroke(1f));
            g.setColor(new Color(225, 228, 232));
            for (int i = 0; i <= 4; i++)
            {
                int y = top + (priceBottom - top) * i / 4;
                g.drawLine(left, y, right, y);
                double label = maxPrice - (maxPrice - minPrice) * i / 4.0;
                g.setColor(Color.DARK_GRAY);
                g.drawString(String.format(java.util.Locale.US, "%.0f", label), 8, y + 4);
                g.setColor(new Color(225, 228, 232));
            }
            g.setColor(new Color(225, 228, 232));
            g.drawLine(left, volumeBottom, right, volumeBottom);
            if (maxVolume == 0L)
            {
                maxVolume = 1L;
            }
            g.setColor(Color.DARK_GRAY);
            g.drawString("0", 42, volumeBottom + 4);
            g.drawString(String.valueOf(maxVolume), 8, volumeTop + 4);

            drawPriceLine(g, left, right, top, priceBottom, minPrice, maxPrice, true,
                new Color(36, 115, 190));
            drawPriceLine(g, left, right, top, priceBottom, minPrice, maxPrice, false,
                new Color(35, 145, 92));
            drawVolumeBars(g, left, right, volumeTop, volumeBottom, maxVolume);

            g.setColor(new Color(36, 115, 190));
            g.fillRect(left, getHeight() - 18, 10, 3);
            g.setColor(Color.DARK_GRAY);
            g.drawString("High-side average", left + 15, getHeight() - 14);
            g.setColor(new Color(35, 145, 92));
            g.fillRect(left + 155, getHeight() - 18, 10, 3);
            g.setColor(Color.DARK_GRAY);
            g.drawString("Low-side average", left + 170, getHeight() - 14);
            if (points.size() > 1)
            {
                g.drawString(DATE_FORMAT.format(Instant.ofEpochSecond(points.get(0).getTimestamp())),
                    left, volumeBottom + 19);
                String last = DATE_FORMAT.format(Instant.ofEpochSecond(
                    points.get(points.size() - 1).getTimestamp()));
                int labelWidth = g.getFontMetrics().stringWidth(last);
                g.drawString(last, right - labelWidth, volumeBottom + 19);
            }
        }
        finally
        {
            g.dispose();
        }
    }

    private void drawPriceLine(Graphics2D g, int left, int right, int top, int bottom,
                               double min, double max, boolean highSide, Color color)
    {
        Path2D path = new Path2D.Double();
        boolean started = false;
        for (int i = 0; i < points.size(); i++)
        {
            MarketHistoryPoint point = points.get(i);
            java.math.BigDecimal raw = highSide
                ? point.getAverageHighPrice() : point.getAverageLowPrice();
            if (raw == null)
            {
                started = false;
                continue;
            }
            double value = raw.doubleValue();
            double x = points.size() == 1 ? (left + right) / 2.0
                : left + (right - left) * (double) i / (points.size() - 1);
            double y = bottom - (value - min) / (max - min) * (bottom - top);
            if (!started)
            {
                path.moveTo(x, y);
                started = true;
            }
            else
            {
                path.lineTo(x, y);
            }
        }
        g.setColor(color);
        g.setStroke(new BasicStroke(2f));
        g.draw(path);
    }

    private void drawVolumeBars(Graphics2D g, int left, int right, int top, int bottom, long maxVolume)
    {
        int count = points.size();
        int groupWidth = Math.max(2, (right - left) / Math.max(1, count));
        int barWidth = Math.max(1, Math.min(5, groupWidth / 3));
        for (int i = 0; i < count; i++)
        {
            MarketHistoryPoint point = points.get(i);
            int center = count == 1 ? (left + right) / 2
                : left + (right - left) * i / (count - 1);
            long high = safeVolume(point.getHighPriceVolume());
            long low = safeVolume(point.getLowPriceVolume());
            int highHeight = (int) Math.min(bottom - top, (double) high / maxVolume * (bottom - top));
            int lowHeight = (int) Math.min(bottom - top, (double) low / maxVolume * (bottom - top));
            g.setColor(new Color(36, 115, 190, 150));
            g.fillRect(center - barWidth, bottom - highHeight, barWidth, highHeight);
            g.setColor(new Color(35, 145, 92, 150));
            g.fillRect(center, bottom - lowHeight, barWidth, lowHeight);
        }
    }

    private static long safeVolume(Long volume)
    {
        return volume == null ? 0L : Math.max(0L, volume);
    }
}
