package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.util.Ui;
import com.badlogic.cristinarubylee.controllers.PauseController;
import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.PixelFont;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;

/** The pause button in the top left corner, and the pause menu (with the options page) in a box in the middle of the screen. */
public class PauseView {
    private static final String[] MAIN_ROWS = {"Resume", "Options", "Levels"};
    private static final String[] OPTION_ROWS = {"Music", "Sound", "Back"};
    private static final int W = 150;
    private static final int PAD = 10;
    private static final int LINE = 11, CAP = 7;
    private static final int ROW = 16;
    private static final int GAP = 6;
    private static final int BAR_W = 70, BAR_H = 5;
    private static final int BUTTON = 14, BUTTON_MARGIN = 10; // the icon is 14 pixels square
    private static final float SLIDE_SPEED = 9f; // like the inventory bar, which it slides in with
    private static final Color TRACK = new Color(0.62f, 0.6f, 0.52f, 1f);

    private final NinePatch box;
    private final Texture buttonIcon, buttonHover;
    private final BitmapFont font = PixelFont.create();
    private final Texture pixel = Assets.black();
    private float rowsTop, rowsX, barX; // as of the last frame drawn
    private float buttonX, buttonY;
    private float slide; // the button: 0 off the left edge, 1 in place

    public PauseView(Texture boxTexture, Texture buttonIcon, Texture buttonHover) {
        this.buttonIcon = buttonIcon;
        this.buttonHover = buttonHover;
        box = Ui.box(boxTexture);
    }

    /** The row under this point (buffer pixels, y up), or -1. */
    public int rowAt(float x, float y) {
        int row = (int) Math.floor((rowsTop - y) / ROW);
        return x >= rowsX && x <= rowsX + W && row >= 0 && row < PauseController.ROWS ? row : -1;
    }

    /** How far along the slider in this row the point is (0..1), or -1 if it is not on a slider. */
    public float sliderAt(float x, float y) {
        int row = rowAt(x, y);
        if (row < 0 || row > PauseController.SOUND || x < barX - 4 || x > barX + BAR_W + 4) return -1f;
        return MathUtils.clamp((x - barX) / BAR_W, 0f, 1f);
    }

    public boolean isOverButton(float x, float y) {
        return slide > 0.9f && x >= buttonX && x <= buttonX + BUTTON && y >= buttonY && y <= buttonY + BUTTON;
    }

    /** pad, visW, visH: the visible part of the buffer, which starts pad pixels in from each edge. showButton: whether the button may be on screen. */
    public void render(SpriteBatch batch, float delta, int bufW, int bufH, int pad, int visW, int visH, PauseController pause, boolean showButton, float mouseX, float mouseY) {
        slide += ((showButton ? 1f : 0f) - slide) * (1f - (float) Math.exp(-SLIDE_SPEED * delta));
        buttonX = Math.round(pad + BUTTON_MARGIN - (1f - slide) * (BUTTON_MARGIN + BUTTON));
        buttonY = pad + visH - BUTTON_MARGIN - BUTTON;
        if (slide < 0.01f && !pause.isOpen()) return;

        Ui.begin(batch, bufW, bufH);
        batch.begin();
        if (slide >= 0.01f) {
            batch.draw(isOverButton(mouseX, mouseY) ? buttonHover : buttonIcon, buttonX, buttonY);
        }
        if (pause.isOpen()) drawPanel(batch, pad, visW, visH, pause);
        batch.end();
    }

    private void drawPanel(SpriteBatch batch, int pad, int visW, int visH, PauseController pause) {
        boolean options = pause.isOptions();
        String[] labels = options ? OPTION_ROWS : MAIN_ROWS;
        int h = PAD + LINE + GAP + PauseController.ROWS * ROW + PAD;
        float x = Math.round(pad + (visW - W) / 2f);
        float top = Math.round(pad + (visH + h) / 2f);
        rowsX = x;
        rowsTop = top - PAD - LINE - GAP;
        barX = x + W - PAD - BAR_W;

        box.draw(batch, x, top - h, W, h);
        font.setColor(Ui.NAME);
        font.draw(batch, options ? "Options" : "Paused", x + PAD, top - PAD);
        for (int i = 0; i < labels.length; i++) {
            float rowY = rowsTop - (i + 1) * ROW; // bottom edge
            float textY = rowY + (ROW + CAP) / 2f;
            boolean on = i == pause.getSelected();
            font.setColor(on ? Ui.NAME : Ui.TEXT);
            font.draw(batch, (on ? "> " : "  ") + labels[i], x + PAD, textY);
            if (options && i <= PauseController.SOUND) {
                float value = i == PauseController.MUSIC ? Audio.getMusicVolume() : Audio.getSfxVolume();
                float barY = Math.round(rowY + (ROW - BAR_H) / 2f);
                batch.setColor(TRACK);
                batch.draw(pixel, barX, barY, BAR_W, BAR_H);
                batch.setColor(on ? Ui.NAME : Ui.TEXT);
                batch.draw(pixel, barX, barY, Math.round(value * BAR_W), BAR_H);
                batch.setColor(Color.WHITE);
            }
        }
    }

    public void dispose() {
        font.dispose();
    }
}
