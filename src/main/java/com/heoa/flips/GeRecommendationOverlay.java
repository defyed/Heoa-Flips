package com.heoa.flips;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.util.function.Supplier;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import net.runelite.api.InventoryID;
import net.runelite.api.Item;
import net.runelite.api.ItemContainer;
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
    private static final Color VALID_GREEN = new Color(35, 220, 95);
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

        Widget confirmButton = client.getWidget(InterfaceID.GeOffers.SETUP_CONFIRM);
        long expectedQuantity = side == 1
            ? Math.min(trade.getBuyQuantity(), getInventoryQuantity(trade.getItemId()))
            : trade.getBuyQuantity();
        boolean exactMatch = side >= 0 && side <= 1 && expectedQuantity > 0L
            && isConfirmReady(root, itemDescription, confirmButton, trade,
                suggestedPrice, expectedQuantity);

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
                    String status = exactMatch ? "STEEZY MATCH" : "NOT VERIFIED";
                    int statusWidth = g.getFontMetrics().stringWidth(status) + 12;
                    int sx = Math.max(4, Math.min(confirmBounds.x, client.getCanvasWidth() - statusWidth - 4));
                    int sy = Math.max(4, confirmBounds.y - 22);
                    g.setColor(new Color(20, 20, 20, 225));
                    g.fillRoundRect(sx, sy, statusWidth, 18, 6, 6);
                    g.setColor(validationColor);
                    g.drawString(status, sx + 6, sy + 13);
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

    /**
     * Conservative confirmation check: GREEN is shown only when the visible GE
     * setup tree exposes the exact selected item, price and quantity. If any
     * field cannot be read unambiguously, the button remains RED.
     */
    private boolean isConfirmReady(Widget root, Widget itemDescription, Widget confirmButton,
                                   QuickSetTrade trade, long expectedPrice, long expectedQuantity)
    {
        if (confirmButton == null || confirmButton.isHidden()
            || confirmButton.getBounds() == null || confirmButton.getBounds().isEmpty()
            || itemDescription.getText() == null
            || !itemDescription.getText().toLowerCase(java.util.Locale.ROOT)
                .contains(trade.getItemName().toLowerCase(java.util.Locale.ROOT)))
        {
            return false;
        }

        List<String> visibleText = new ArrayList<>();
        collectVisibleText(root, visibleText, 0);
        String combined = String.join(" ", visibleText).replace(",", "").replace(" ", "");
        return containsExactNumber(combined, expectedPrice)
            && containsExactNumber(combined, expectedQuantity);
    }

    private void collectVisibleText(Widget widget, List<String> output, int depth)
    {
        if (widget == null || widget.isHidden() || depth > 12)
        {
            return;
        }
        String text = widget.getText();
        if (text != null && !text.trim().isEmpty())
        {
            output.add(text);
        }
        Widget[] children = widget.getChildren();
        if (children != null)
        {
            for (Widget child : children)
            {
                collectVisibleText(child, output, depth + 1);
            }
        }
    }

    private boolean containsExactNumber(String text, long value)
    {
        if (value <= 0L)
        {
            return false;
        }
        String digits = Long.toString(value);
        return Pattern.compile("(?<![0-9])" + Pattern.quote(digits) + "(?![0-9])")
            .matcher(text).find();
    }

    private long getInventoryQuantity(int itemId)
    {
        ItemContainer inventory = client.getItemContainer(InventoryID.INVENTORY);
        if (inventory == null || inventory.getItems() == null)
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
}
