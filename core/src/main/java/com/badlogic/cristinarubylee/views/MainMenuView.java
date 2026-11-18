package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.controllers.MenuController;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

public class MainMenuView {
    private static final String TITLE_TEXT = "TITLE"; //TODO: Replace
    private static final String[] LABELS = {"Start", "Levels", "Options"};

    private static final float MARGIN_LEFT = 32f;   // from the left edge of the visible area
    private static final float BUTTON_W = 110f;
    private static final float BUTTON_H = 20f;
    private static final float BUTTON_GAP = 6f;
    private static final float TITLE_Y = 0.70f;
    private static final float BUTTONS_TOP_Y = 0.46f;
    private static final float TITLE_SCALE = 4f;
    private static final float BUTTON_SCALE = 2f;

    private static final Color SELECTED = new Color(1f, 1f, 1f, 1f);
    private static final Color IDLE = new Color(0.65f, 0.65f, 0.65f, 1f);

    private final Texture titleImage;
    private final int pad;
    private BitmapFont font;
    private final GlyphLayout layout = new GlyphLayout();

    private final float[] buttonX = new float[MenuController.BUTTON_COUNT];
    private final float[] buttonY = new float[MenuController.BUTTON_COUNT]; // bottom edge
    private float titleX, titleTop;

    public MainMenuView(Texture titleImage, int pad) {
        this.titleImage = titleImage;
        this.pad = pad;
    }

    /** Lays everything out for a buffer of this size. Call whenever the buffer is rebuilt. */
    public void setBufferSize(int bufW, int bufH) {
        titleX = pad + MARGIN_LEFT;
        titleTop = bufH * TITLE_Y;
        float top = bufH * BUTTONS_TOP_Y;
        for (int i = 0; i < buttonX.length; i++) {
            buttonX[i] = pad + MARGIN_LEFT;
            buttonY[i] = top - BUTTON_H - i * (BUTTON_H + BUTTON_GAP);
        }
    }

    /** The button under this point (buffer pixels, y up), or -1. */
    public int buttonAt(float x, float y) {
        for (int i = 0; i < buttonX.length; i++) {
            if (x >= buttonX[i] && x <= buttonX[i] + BUTTON_W && y >= buttonY[i] && y <= buttonY[i] + BUTTON_H) return i;
        }
        return -1;
    }

    public void render(SpriteBatch batch, int bufferW, int bufferH, float alpha, int selected) {
        if (alpha <= 0f) return;

        if (font == null) {
            font = new BitmapFont(); // TODO: Switch font
            font.getRegion().getTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        }

        Gdx.gl.glViewport(0, 0, bufferW, bufferH);
        batch.getProjectionMatrix().setToOrtho2D(0, 0, bufferW, bufferH);
        batch.begin();

        // Title
        if (titleImage != null) {
            batch.setColor(1f, 1f, 1f, alpha);
            batch.draw(titleImage, titleX, titleTop - titleImage.getHeight());
            batch.setColor(Color.WHITE);
        } else {
            font.getData().setScale(TITLE_SCALE);
            drawText(batch, TITLE_TEXT, titleX, titleTop, Color.WHITE, alpha);
        }

        // Buttons
        font.getData().setScale(BUTTON_SCALE);
        for (int i = 0; i < LABELS.length; i++) {
            layout.setText(font, LABELS[i]);
            float textY = buttonY[i] + (BUTTON_H + layout.height) / 2f; // BitmapFont draws from the top of the text
            boolean isSelected = i == selected;
            if (isSelected) drawText(batch, ">", buttonX[i] - 4f * BUTTON_SCALE - 4f, textY, SELECTED, alpha);
            drawText(batch, LABELS[i], buttonX[i] + 8f, textY, isSelected ? SELECTED : IDLE, alpha);
        }
        font.getData().setScale(1f);

        batch.end();
    }

    /** Text with a one pixel drop shadow, like the ending text. */
    private void drawText(SpriteBatch batch, String text, float x, float y, Color color, float alpha) {
        font.setColor(0f, 0f, 0f, alpha);
        font.draw(batch, text, x + 1, y - 1);
        font.setColor(color.r, color.g, color.b, alpha);
        font.draw(batch, text, x, y);
    }

    public void dispose() {
        if (font != null) font.dispose();
    }
}
