package com.heoa.flips;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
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
    private final Supplier<String> inputFieldSupplier;
    private final Supplier<Boolean> quantityPastedSupplier;

    GeRecommendationOverlay(Client client, Supplier<QuickSetTrade> tradeSupplier,
                            Supplier<String> inputFieldSupplier, Supplier<Boolean> quantityPastedSupplier)
    {
        this.client = client;
        this.tradeSupplier = tradeSupplier;
        this.inputFieldSupplier = inputFieldSupplier;
        this.quantityPastedSupplier = quantityPastedSupplier;
        setPosition(OverlayPosition.DYNAMIC);
        setLayer(OverlayLayer.ABOVE_WIDGETS);
        setPriority(PRIORITY_HIGH);
    }

    private Dimension renderSearchOrBuySlotGuide(Graphics2D graphics, QuickSetTrade trade)
    {
        Graphics2D g = (Graphics2D) graphics.create();
        try
        {
            Widget searchRoot = client.getWidget(InterfaceID.Chatbox.MES_LAYER);
            Widget searchResults = client.getWidget(InterfaceID.Chatbox.MES_LAYER_SCROLLCONTENTS);
            if (searchRoot != null && !searchRoot.isHidden())
            {
                Widget resultName = null;
                if (searchResults != null && !searchResults.isHidden())
                {
                    Widget[] children = searchResults.getDynamicChildren();
                    if (children != null && children.length >= 2)
                    {
                        resultName = children[1];
                    }
                }
                Rectangle bounds = resultName == null ? searchRoot.getBounds() : resultName.getBounds();
                if (bounds != null && !bounds.isEmpty())
                {
                    drawStepHighlight(g, bounds, "STEP 2 • CLICK " + trade.getItemName());
                }
                return null;
            }

            net.runelite.api.GrandExchangeOffer[] offers = client.getGrandExchangeOffers();
            for (int slot = 0; slot < 8; slot++)
            {
                boolean empty = offers == null || slot >= offers.length || offers[slot] == null
                    || offers[slot].getState() == net.runelite.api.GrandExchangeOfferState.EMPTY;
                if (!empty)
                {
                    continue;
                }
                Widget slotWidget = client.getWidget(InterfaceID.GeOffers.INDEX_0 + slot);
                if (slotWidget != null && !slotWidget.isHidden())
                {
                    Rectangle bounds = slotWidget.getBounds();
                    if (bounds != null && !bounds.isEmpty())
                    {
                        drawStepHighlight(g, bounds, "STEP 1 • CLICK THIS EMPTY BUY SLOT");
                    }
                }
                return null;
            }

            Rectangle rootBounds = client.getWidget(InterfaceID.GeOffers.UNIVERSE).getBounds();
            if (rootBounds != null && !rootBounds.isEmpty())
            {
                drawStepHighlight(g, rootBounds, "ALL 8 GE SLOTS OCCUPIED • REVIEW A SLOT MANUALLY");
            }
        }
        finally
        {
            g.dispose();
        }
        return null;
    }

    private Widget findQuantityEditWidget(Widget root)
    {
        if (root == null || root.isHidden())
        {
            return null;
        }
        ArrayDeque<Widget> pending = new ArrayDeque<>();
        Set<Integer> visited = new HashSet<>();
        pending.add(root);
        Widget fallback = null;
        while (!pending.isEmpty())
        {
            Widget current = pending.removeFirst();
            if (current == null || !visited.add(current.getId()))
            {
                continue;
            }
            String name = current.getName() == null ? "" : current.getName().toLowerCase(java.util.Locale.ROOT);
            String text = current.getText() == null ? "" : current.getText().toLowerCase(java.util.Locale.ROOT);
            boolean quantityLabel = name.contains("quantity") || name.contains("amount")
                || text.contains("quantity") || text.contains("amount");
            String[] actions = current.getActions();
            if (quantityLabel && actions != null && actions.length > 0)
            {
                return current;
            }
            if (quantityLabel && fallback == null)
            {
                fallback = current;
            }
            Widget[] staticChildren = current.getStaticChildren();
            if (staticChildren != null)
            {
                for (Widget child : staticChildren)
                {
                    if (child != null) pending.addLast(child);
                }
            }
            Widget[] dynamicChildren = current.getDynamicChildren();
            if (dynamicChildren != null)
            {
                for (Widget child : dynamicChildren)
                {
                    if (child != null) pending.addLast(child);
                }
            }
        }
        return fallback;
    }

    private void drawStepHighlight(Graphics2D g, Rectangle bounds, String label)
    {
        g.setStroke(new BasicStroke(4f));
        g.setColor(new Color(YELLOW.getRed(), YELLOW.getGreen(), YELLOW.getBlue(), 65));
        g.fillRoundRect(bounds.x - 5, bounds.y - 4, bounds.width + 10, bounds.height + 8, 10, 10);
        g.setColor(YELLOW);
        g.drawRoundRect(bounds.x - 5, bounds.y - 4, bounds.width + 10, bounds.height + 8, 10, 10);
        drawStepBanner(g, bounds, label);
    }

    private void drawStepBanner(Graphics2D g, Rectangle bounds, String label)
    {
        g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
        int width = g.getFontMetrics().stringWidth(label) + 14;
        int x = Math.max(4, Math.min(bounds.x, client.getCanvasWidth() - width - 4));
        int y = Math.max(4, bounds.y - 22);
        g.setColor(PANEL);
        g.fillRoundRect(x, y, width, 18, 6, 6);
        g.setColor(YELLOW);
        g.drawRoundRect(x, y, width, 18, 6, 6);
        g.drawString(label, x + 7, y + 13);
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
        if (root == null || root.isHidden())
        {
            return null;
        }
        if (itemDescription == null || itemDescription.isHidden())
        {
            return renderSearchOrBuySlotGuide(graphics, trade);
        }

        int openItemId = client.getVarpValue(VarPlayer.CURRENT_GE_ITEM);
        String displayedItem = itemDescription.getText();
        String expectedItem = trade.getItemName() == null ? ""
            : trade.getItemName().trim().toLowerCase(java.util.Locale.ROOT);
        String normalizedDisplayedItem = displayedItem == null ? ""
            : displayedItem.replaceAll("<[^>]*>", "").trim().toLowerCase(java.util.Locale.ROOT);
        boolean itemIdMatches = openItemId == trade.getItemId();
        boolean displayedNameMatches = !expectedItem.isEmpty()
            && normalizedDisplayedItem.contains(expectedItem);
        if (!itemIdMatches && !displayedNameMatches)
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
        // RuneScape requests GE quantity/price through the chatbox numeric prompt.
        // Highlight that prompt when it is actually visible; never type into it.
        Widget chatInput = client.getWidget(InterfaceID.Chatbox.INPUT);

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

            String activeInput = inputFieldSupplier.get();
            boolean quantityPasted = Boolean.TRUE.equals(quantityPastedSupplier.get());
            if ((activeInput == null || "NONE".equals(activeInput)) && quantityPasted
                && marketPrice != null && !marketPrice.isHidden())
            {
                Rectangle priceBounds = marketPrice.getBounds();
                if (priceBounds != null && !priceBounds.isEmpty())
                {
                    drawStepHighlight(g, priceBounds, "STEP 4 • CLICK PRICE (...) TO EDIT");
                }
            }
            else if ((activeInput == null || "NONE".equals(activeInput)) && !quantityPasted)
            {
                Widget quantityButton = findQuantityEditWidget(client.getWidget(InterfaceID.GeOffers.SETUP));
                if (quantityButton != null && !quantityButton.isHidden())
                {
                    Rectangle quantityBounds = quantityButton.getBounds();
                    if (quantityBounds != null && !quantityBounds.isEmpty())
                    {
                        drawStepHighlight(g, quantityBounds, "STEP 3 • CLICK QUANTITY (...) TO EDIT");
                    }
                }
            }



            if (chatInput != null && !chatInput.isHidden())
            {
                Rectangle inputBounds = chatInput.getBounds();
                if (inputBounds != null && !inputBounds.isEmpty())
                {
                    g.setColor(new Color(YELLOW.getRed(), YELLOW.getGreen(), YELLOW.getBlue(), 70));
                    g.fillRoundRect(inputBounds.x - 5, inputBounds.y - 4,
                        inputBounds.width + 10, inputBounds.height + 8, 9, 9);
                    g.setColor(YELLOW);
                    g.setStroke(new BasicStroke(3f));
                    g.drawRoundRect(inputBounds.x - 5, inputBounds.y - 4,
                        inputBounds.width + 10, inputBounds.height + 8, 9, 9);
                    String prompt = "QUANTITY".equals(activeInput)
                        ? "STEP 3 • PRESS E TO PASTE AI QUANTITY"
                        : "PRICE".equals(activeInput)
                            ? "STEP 4 • PRESS E TO PASTE AI BUY PRICE"
                            : "OPEN THE GE QUANTITY OR PRICE INPUT";
                    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 10));
                    int promptWidth = g.getFontMetrics().stringWidth(prompt) + 12;
                    int px = Math.max(4, Math.min(inputBounds.x,
                        client.getCanvasWidth() - promptWidth - 4));
                    int py = Math.max(4, inputBounds.y - 21);
                    g.setColor(PANEL);
                    g.fillRoundRect(px, py, promptWidth, 17, 6, 6);
                    g.setColor(YELLOW);
                    g.drawString(prompt, px + 6, py + 12);
                }
            }

            if (confirmButton != null && !confirmButton.isHidden())
            {
                Rectangle confirmBounds = confirmButton.getBounds();
                if (confirmBounds != null && !confirmBounds.isEmpty())
                {
                    Color validationColor = INVALID_RED;
                    g.setColor(new Color(validationColor.getRed(), validationColor.getGreen(),
                        validationColor.getBlue(), 55));
                    g.fillRoundRect(confirmBounds.x - 4, confirmBounds.y - 4,
                        confirmBounds.width + 8, confirmBounds.height + 8, 9, 9);
                    g.setColor(validationColor);
                    g.setStroke(new BasicStroke(4f));
                    g.drawRoundRect(confirmBounds.x - 4, confirmBounds.y - 4,
                        confirmBounds.width + 8, confirmBounds.height + 8, 9, 9);
                    g.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 11));
                    String status = "MANUAL CHECK";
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
