package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.util.Ui;
import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.PixelFont;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Align;

/** The bottled notes, read one page at a time in a box in the middle of the screen. A note that hasn't been found is ???. */
public class NotesView {
    private static final String FILE = "story/notes.txt"; // one note per line
    private static final int W = 240, H = 120;
    private static final int PAD = 10;
    private static final int LINE = 11, CAP = 7;
    private static final float FADE_SPEED = 18f;

    private final Inventory inventory;
    private final NinePatch box;
    private final BitmapFont font = PixelFont.create();
    private final String[] notes = new String[Inventory.Item.NOTE_COUNT];
    private boolean open;
    private int page;
    private float alpha;
    private float boxX, boxY; // where the box was drawn last, for telling whether a click is inside it

    public NotesView(Inventory inventory, Texture boxTexture) {
        this.inventory = inventory;
        box = Ui.box(boxTexture);
        java.util.Arrays.fill(notes, ""); // a note missing from the file reads as blank
        int n = 0;
        for (String row : Assets.lines(FILE)) {
            if (!row.isEmpty() && !row.startsWith("#") && n < notes.length) notes[n++] = row;
        }
    }

    public boolean isOpen() { return open; }

    /** True if this point (buffer pixels, y up) is on the note box. */
    public boolean isOver(float x, float y) {
        return x >= boxX && x <= boxX + W && y >= boxY && y <= boxY + H;
    }

    /** 0..1: how visible the notes are, as of the last frame drawn. */
    public float getAlpha() { return alpha; }

    /** Opens the notes, or closes them. Does nothing while no note has been found. */
    public void toggle() {
        if (!open && inventory.noteCount() == 0) return;
        open = !open;
        Audio.play(open ? Audio.UI_SELECT : Audio.UI_BACK);
        for (int i = 0; open && !inventory.hasNote(page) && i < notes.length; i++) page = (page + 1) % notes.length; // start on a note that has been found
    }

    /** Left and right turn the page while the notes are open. */
    public void update() {
        if (!open) return;
        int dir = Ui.sideStep();
        if (dir == 0) return;
        page = (page + dir + notes.length) % notes.length;
        Audio.play(Audio.UI_MOVE);
    }

    /** pad, visW, visH: the visible part of the buffer, which starts pad pixels in from each edge. */
    public void render(SpriteBatch batch, float delta, int bufW, int bufH, int pad, int visW, int visH) {
        boxX = Math.round(pad + (visW - W) / 2f);
        boxY = Math.round(pad + (visH - H) / 2f);
        alpha += ((open ? 1f : 0f) - alpha) * (1f - (float) Math.exp(-FADE_SPEED * delta));
        if (alpha < 0.01f) return;
        Ui.begin(batch, bufW, bufH);
        float x = boxX, y = boxY;
        float top = y + H - PAD;
        batch.begin();
        batch.setColor(1f, 1f, 1f, alpha);
        box.draw(batch, x, y, W, H);
        batch.setColor(Color.WHITE);
        font.setColor(Ui.NAME.r, Ui.NAME.g, Ui.NAME.b, alpha);
        font.draw(batch, "Note " + (page + 1) + " of " + notes.length, x + PAD, top);
        font.setColor(Ui.TEXT.r, Ui.TEXT.g, Ui.TEXT.b, alpha);
        font.draw(batch, inventory.hasNote(page) ? notes[page] : "???", x + PAD, top - 2 - LINE, W - 2 * PAD, Align.left, true);
        font.draw(batch, "A / D  turn page     click outside  close", x + PAD, y + PAD + CAP, W - 2 * PAD, Align.center, false);
        batch.end();
    }

    public void dispose() {
        font.dispose();
    }
}
