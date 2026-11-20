package com.badlogic.cristinarubylee.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;


public final class PixelFont {
    public static final String PATH = "ui/pixel_font.fnt";

    public static BitmapFont create() {
        BitmapFont font = new BitmapFont(Gdx.files.internal(PATH), false);
        font.getRegion().getTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        font.setUseIntegerPositions(true); // glyphs land exactly on pixels
        return font;
    }
}
