package com.badlogic.cristinarubylee.util;

import com.badlogic.gdx.graphics.Texture;

public record Spritesheet(Texture texture, int rows, int cols, float frameRate) {
    public int frameWidth() { return texture.getWidth() / cols; }
    public int frameHeight() { return texture.getHeight() / rows; }
}
