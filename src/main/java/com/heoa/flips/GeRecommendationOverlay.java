package com.heoa.flips;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.function.Supplier;
import net.runelite.api.Client;
import net.runelite.api.VarPlayer;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.Widget;
import net.runelite.client.ui.overlay.Overlay;
import net.runelite.client.ui.overlay.OverlayLayer;
import net.runelite.client.ui.overlay.OverlayPosition;

/**
 * Draws a yellow, in-game guide over the selected Grand Exchange offer setup.
 * It never clicks, submits, or confirms an offer.
 */
final class GeRecommendationOverlay extends Overlay
{
    private static final Color YELLOW = new Color(255, 214, 0);
    private static final Color PANEL = new Color(28, 24, 8, 235);
    private static final Color TEXT = new Color(255, 246, 190);
    private static final Color INVALID_RED = new Color(245, 55, 55);

    private final Client client;
    private final Supplier<QuickSetTrade> tradeSupplier;

    GeRecommendationOverlay(Client client, Supplier<QuickSetTrade> tradeSupplier)
    {
        this.client = client;
        this.tradeSupplier = tradeSupplier;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPriority(PRIORITY_HIGH);
    }

    @Override
    public Dimension render(Graphics2D graphics)
    {
        QuickSetTrade trade = tradeSupplier.get();
        if (trade == null)
        {
            return null;
        }
        long now = System.currentTimeMillis() / 1000L;
        if (trade.getObservedAtEpochSeconds() <= 0L
            || now < trade.getObservedAtEpochSeconds()
            || now - trade.getObservedAtEpochSeconds() > 180L)
        {
            return null;
        }

        Widget root = client.getWidget(InterfaceID.GeOffers.UNIVERSE);
        Widget itemDescription = client.getWidget(InterfaceID.GeOffers.SETUP_DESC);
        Widget itemIcon = client.getWidget(InterfaceID.GeOffers.SETUP_GRAPHIC4);
        Widget marketPrice = client.getWidget(InterfaceID.GeOffers.SETUP_MARKETPRICE);
        if (root == null || root.isHidden() || itemDescription == null || itemDescription.isHidden())
        {
            return null;
        }

        int openItemId = client.getVarpValue(VarPlayer.CURRENT_GE_ITEM);
        if (openItemId != trade.getItemId())
        {
            return null;
        }

        String action = "OFFER";
        long suggestedPrice = trade.getBuyPrice();
        Rectangle itemBounds = itemDescription.getBounds();
        if (itemBounds == null || itemBounds.isEmpty())
        {
            return null;
        }
        if (itemIcon != null && !itemIcon.isHidden())
        {
            Rectangle iconBounds = itemIcon.getBounds();
            if (iconBounds != null && !iconBounds.isEmpty())
            {
                itemBounds = itemBounds.union(iconBounds);
            }
        }

        Widget confirmButton = client.getWidget(InterfaceID.GeOffers.SETUP_CONFIRM);
        // Keep the confirmation indicator red until the exact live GE price
        // and quantity widgets have been verified for the current client build.
        boolean exactMatch = false;

        Graphics2D g = (Graphics2D) graphics.create();
        try
        {
            g.setStroke(new BasicStroke(3f));
            g.setColor(new Color(YELLOW.getRed(), YELLOW.getGreen(), YELLOW.getBlue(), 65));
            g.fillRoundRect(itemBounds.x - 5, itemBounds.y - 4,
                itemBounds.width + 10, itemBounds.height + 8, 10, 10);
            g.setColor(YELLOW);
            g.drawRoundRect(itemBounds.x - 5, itemBounds.y - 4,
                itemBounds.width + 10, itemBounds.height + 8, 10, 10);

            if (marketPrice != null && !marketPrice.isHidden())
            {
                Rectangle priceBounds = marketPrice.getBounds();
                if (priceBounds != null && !priceBounds.isEmpty())
                {
                    g.setStroke(new BasicStroke(2f));
                    g.drawRoundRect(priceBounds.x - 4, priceBounds.y - 3,
                        priceBounds.width + 8, priceBounds.height + 6, 8, 8);
                }
            }



            if (confirmButton != null && !confirmButton.isHidden())
            {
                Rectangle confirmBounds = confirmButton.getBounds();
                if (confirmBounds != null && !confirmBounds.isEmpty())
                {
                    Color validationColor = exactMatch ? VALID_GREEN : INVALID_RED;
                    g.setColor(new Color(validationColor.getRed(), validationColor.getGreen(),
                        validationColor.getBlue(), 55));
                    g.fillRoundRect(confirmBounds.x - 4, confirmBounds.y - 4,
                        confirmBounds.width + 8, confirmBounds.height + 8, 9, 9);
                    g.setColor(validationColor);
                    g.setStroke(new BasicStroke(4f));
                    g.drawRoundRect(confirmBounds.x - 4, confirmBounds.y - 4,
                        confirmBounds.width + 8, confirmBounds.height + 8, 9, 9);
                    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
                    String status = exactMatch ? "STEEZY MATCH" : "MANUAL CHECK";
                    int statusWidth = g.getFontMetrics().stringWidth(status) + 12;
                    int sx = Math.max(4, Math.min(confirmBounds.x, client.getCanvasWidth() - statusWidth - 4));
                    int sy = Math.max(4, confirmBounds.y - 22);
                    g.setColor(new Color(20, 20, 20, 225));
                    g.fillRoundRect(sx, sy, statusWidth, 18, 6, 6);
                    g.setColor(validationColor);
                    g.drawString(status, sx + 6, sy + 13);
                }
            }

            String banner = "STEEZY RECOMMENDATION  •  " + trade.getItemName()
                + "  •  BUY " + String.format("%,d", suggestedPrice) + " GP";
            g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 12));
            int width = g.getFontMetrics().stringWidth(banner) + 20;
            int x = Math.max(4, Math.min(itemBounds.x, client.getCanvasWidth() - width - 4));
            int y = Math.max(4, itemBounds.y - 31);
            g.setColor(PANEL);
            g.fillRoundRect(x, y, width, 24, 8, 8);
            g.setColor(YELLOW);
            g.setStroke(new BasicStroke(2f));
            g.drawRoundRect(x, y, width, 24, 8, 8);
            g.setColor(TEXT);
            g.drawString(banner, x + 10, y + 16);
        }
        finally
        {
            g.dispose();
        }
        return null;
    }

}
