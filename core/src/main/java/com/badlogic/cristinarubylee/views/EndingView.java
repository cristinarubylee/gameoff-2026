package com.badlogic.cristinarubylee.views;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Align;

/** The text shown over the blurred screen when a level ends. Drawn into the UI buffer. */
public class EndingView {
    private static final String TEXT = "Level complete\n\nPress any key to continue";

    private BitmapFont font; // created the first time the text shows
    private final GlyphLayout layout = new GlyphLayout();

    public void render(SpriteBatch batch, int bufferW, int bufferH, float alpha) {
        if (alpha <= 0f) return;

        if (font == null) {
            font = new BitmapFont(); // TODO: Switch font
            font.getRegion().getTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        }

        Gdx.gl.glViewport(0, 0, bufferW, bufferH);
        batch.getProjectionMatrix().setToOrtho2D(0, 0, bufferW, bufferH);

        float width = bufferW * 0.8f;
        float x = (bufferW - width) / 2f;
        layout.setText(font, TEXT, Color.WHITE, width, Align.center, true); // only to measure the height
        float y = (bufferH + layout.height) / 2f;

        batch.begin();
        font.setColor(0f, 0f, 0f, alpha); // drop shadow
        font.draw(batch, TEXT, x + 1, y - 1, width, Align.center, true);
        font.setColor(1f, 1f, 1f, alpha);
        font.draw(batch, TEXT, x, y, width, Align.center, true);
        batch.end();
    }

    public void dispose() {
        if (font != null) font.dispose();
    }
}
