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
import net.runelite.api.Varbits;
import net.runelite.api.gameval.InterfaceID;
import net.runelite.api.widgets.ComponentID;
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

        int side = client.getVarbitValue(Varbits.GE_OFFER_CREATION_TYPE);
        long suggestedPrice = side == 1 ? trade.getSellPrice() : trade.getBuyPrice();
        String action = side == 1 ? "SELL" : "BUY";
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

            Widget chatboxTitle = client.getWidget(ComponentID.CHATBOX_TITLE);
            Widget chatboxInput = client.getWidget(ComponentID.CHATBOX_FULL_INPUT);
            if (chatboxTitle != null && chatboxInput != null
                && "Set a price for each item:".equals(chatboxTitle.getText())
                && !chatboxInput.isHidden())
            {
                Rectangle inputBounds = chatboxInput.getBounds();
                if (inputBounds != null && !inputBounds.isEmpty())
                {
                    g.setStroke(new BasicStroke(3f));
                    g.drawRoundRect(inputBounds.x - 5, inputBounds.y - 4,
                        inputBounds.width + 10, inputBounds.height + 8, 8, 8);
                }
            }

            String banner = "STEEZY " + action + "  •  " + trade.getItemName()
                + "  •  " + String.format("%,d", suggestedPrice) + " GP  •  Press E";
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
