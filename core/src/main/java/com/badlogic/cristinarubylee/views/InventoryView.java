package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.PixelFont;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;

import java.util.EnumMap;


public class InventoryView {
    private static final int SLOT = 30; // the square each item sits in
    private static final int SLOT_GAP = 2;
    private static final int BAR_PAD = 3; // between the bar's edge and its slots
    private static final int MARGIN = 10; // between the bar and the edge of the screen
    private static final int TIP_PAD_X = 6, TIP_PAD_Y = 8;
    private static final int TIP_GAP = 4; // between the bar and the tooltip
    private static final int LINE = 11, CAP = 7;
    private static final int PATCH = 3;
    private static final float SLIDE_SPEED = 9f;
    private static final float SLOT_EASE = 12f; // how fast slots fade, close up and the bar changes height
    private static final Color NAME = new Color(0f, 0f, 0f, 1f);
    private static final Color TEXT = new Color(0.3f, 0.3f, 0.25f, 1f);

    private final NinePatch box;
    private final BitmapFont font = PixelFont.create();
    private final GlyphLayout layout = new GlyphLayout();
    private final Array<Inventory.Item> items;
    private final EnumMap<Inventory.Item, Texture> icons = new EnumMap<>(Inventory.Item.class);
    private final Array<Slot> slots = new Array<>(); // what the bar shows: an item that was just used fades out where it was while the others close up
    private float count = 1f; // the bar's height in slots: it eases to the number of items, and never below one so it keeps its size while it slides out
    private float slide; // 0 hidden, 1 fully in
    private float tipAlpha, tipY;
    private Inventory.Item tipItem; // the item the tooltip was last about, kept while it fades
    private float barX, barY, barW, barH; // where the bar was last drawn

    private static class Slot {
        final Inventory.Item item;
        int row; // the item's place in the bar, -1 once it has been taken out
        float pos, alpha; // where the slot is drawn, in slots from the top, and how visible it is

        Slot(Inventory.Item item, int row) {
            this.item = item;
            this.row = row;
            this.pos = row;
        }
    }

    public InventoryView(Inventory inventory, Texture boxTexture) {
        items = inventory.getItems();
        for (Inventory.Item item : Inventory.Item.values()) {
            Texture icon = Assets.texture(item.iconPath); // shared, so not disposed here
            icon.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            icons.put(item, icon);
        }
        boxTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        box = new NinePatch(new TextureRegion(boxTexture), PATCH, PATCH, PATCH, PATCH);
    }

    /**
     * show: whether the bar may be on screen (it slides out when false, or when empty). mouseX/mouseY: the mouse in buffer
     * pixels, y up. visW/visH: the size of the visible part of the buffer, which starts pad pixels in from each edge.
     */
    public void render(SpriteBatch batch, float delta, int bufW, int bufH, int pad, int visW, int visH,
                       boolean show, float mouseX, float mouseY) {
        float target = show && items.size > 0 ? 1f : 0f;
        slide += (target - slide) * (1f - (float) Math.exp(-SLIDE_SPEED * delta));
        if (Math.abs(slide - target) < 0.002f) slide = target;

        updateSlots(delta);
        barW = SLOT + 2 * BAR_PAD;
        barH = Math.round(count * SLOT + (count - 1) * SLOT_GAP + 2 * BAR_PAD);
        float slideOut = (1f - eased(slide)) * (barW + MARGIN); // how far off to the right it is
        barX = Math.round(pad + visW - MARGIN - barW + slideOut);
        barY = Math.round(pad + (visH - barH) / 2f);

        Slot hovered = null;
        if (slide > 0.5f) {
            for (Slot s : slots) {
                float sy = slotY(s.pos);
                if (s.row >= 0 && mouseX >= barX + BAR_PAD && mouseX <= barX + BAR_PAD + SLOT && mouseY >= sy && mouseY <= sy + SLOT) hovered = s;
            }
        }
        if (hovered != null) {
            tipItem = hovered.item;
            tipY = slotY(hovered.pos);
        }
        tipAlpha += ((hovered != null ? 1f : 0f) - tipAlpha) * (1f - (float) Math.exp(-18f * delta));

        if (slide < 0.01f && tipAlpha < 0.01f) return;
        Gdx.gl.glViewport(0, 0, bufW, bufH);
        batch.getProjectionMatrix().setToOrtho2D(0, 0, bufW, bufH);
        batch.begin();
        if (slide >= 0.01f && slots.size > 0) {
            batch.setColor(1f, 1f, 1f, 1f);
            box.draw(batch, barX, barY, barW, barH);
            for (Slot s : slots) {
                float sy = Math.round(slotY(s.pos));
                float sx = barX + BAR_PAD;
                if (s == hovered) { // the slot under the mouse gets a box of its own
                    batch.setColor(1f, 1f, 1f, 0.55f);
                    box.draw(batch, sx, sy, SLOT, SLOT);
                }
                Texture icon = icons.get(s.item);
                float c = s == hovered ? 1f : 0.85f;
                batch.setColor(c, c, c, s.alpha);
                batch.draw(icon, Math.round(sx + (SLOT - icon.getWidth()) / 2f), Math.round(sy + (SLOT - icon.getHeight()) / 2f));
            }
            batch.setColor(Color.WHITE);
        }
        if (tipItem != null && tipAlpha >= 0.01f) drawTip(batch, tipItem, tipAlpha, tipY, pad, visH);
        batch.end();
    }

    /** The tooltip: a box to the left of the bar, level with the item's slot (at slotBottom), with its name and what it does. */
    private void drawTip(SpriteBatch batch, Inventory.Item item, float alpha, float slotBottom, int pad, int visH) {
        String[] desc = item.description.split("\n");
        float widest = textWidth(item.name);
        for (String d : desc) widest = Math.max(widest, textWidth(d));
        int w = Math.round(widest) + 2 * TIP_PAD_X;
        int lines = 1 + desc.length;
        int h = (lines - 1) * LINE + CAP + 2 * TIP_PAD_Y + 2; // two extra pixels set the name apart from the rest
        float x = Math.round(barX - TIP_GAP - w);
        float y = Math.round(slotBottom + SLOT / 2f - h / 2f);
        y = Math.max(pad + 4, Math.min(y, pad + visH - 4 - h)); // stays on screen
        batch.setColor(1f, 1f, 1f, alpha);
        box.draw(batch, x, y, w, h);
        batch.setColor(Color.WHITE);
        float top = y + h - TIP_PAD_Y;
        font.setColor(NAME.r, NAME.g, NAME.b, alpha);
        font.draw(batch, item.name, x + TIP_PAD_X, top);
        font.setColor(TEXT.r, TEXT.g, TEXT.b, alpha);
        for (int i = 0; i < desc.length; i++) font.draw(batch, desc[i], x + TIP_PAD_X, top - 2 - (i + 1) * LINE);
    }

    private float textWidth(String s) {
        layout.setText(font, s);
        return layout.width;
    }

    /** Gives every item a slot, and eases the slots and the bar toward where the items are now. Slots of items taken out fade away. */
    private void updateSlots(float delta) {
        for (Inventory.Item item : items) if (slotOf(item) == null) slots.add(new Slot(item, items.indexOf(item, true)));
        float k = 1f - (float) Math.exp(-SLOT_EASE * delta);
        for (int i = slots.size - 1; i >= 0; i--) {
            Slot s = slots.get(i);
            s.row = items.indexOf(s.item, true);
            if (s.row >= 0) s.pos += (s.row - s.pos) * k;
            s.alpha += ((s.row >= 0 ? 1f : 0f) - s.alpha) * k;
            if (s.row < 0 && s.alpha < 0.01f) slots.removeIndex(i);
        }
        float target = Math.max(items.size, 1);
        count = Math.abs(count - target) < 0.002f ? target : count + (target - count) * k;
    }

    private Slot slotOf(Inventory.Item item) {
        for (Slot s : slots) if (s.item == item) return s;
        return null;
    }

    private float slotY(float pos) {
        return barY + barH - BAR_PAD - SLOT - pos * (SLOT + SLOT_GAP); // the first item is at the top
    }

    private static float eased(float t) {
        return 1f - (1f - t) * (1f - t); // quick start, soft landing
    }

    public void dispose() {
        font.dispose();
    }
}
