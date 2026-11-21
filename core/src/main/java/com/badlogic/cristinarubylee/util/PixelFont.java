package com.badlogic.cristinarubylee.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Array;


public final class PixelFont {
    public static final String PATH = "ui/pixel_font.fnt";


    public static BitmapFont create() {
        BitmapFont.BitmapFontData data = new BitmapFont.BitmapFontData(Gdx.files.internal(PATH), false);
        Array<TextureRegion> pages = new Array<>();
        for (String page : data.getImagePaths()) {
            Texture t = Assets.texture(page);
            t.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
            pages.add(new TextureRegion(t));
        }
        BitmapFont font = new BitmapFont(data, pages, true);
        font.setUseIntegerPositions(true); // For pixel perfect pixel art letters
        return font;
    }
}
