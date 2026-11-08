package com.badlogic.cristinarubylee.traits;

import com.badlogic.gdx.graphics.g2d.SpriteBatch;

public interface Drawable {
    float getDepth();
    void draw(SpriteBatch batch);
    float getOpacity();
}
