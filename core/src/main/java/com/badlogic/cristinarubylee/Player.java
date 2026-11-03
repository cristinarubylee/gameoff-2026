package com.badlogic.cristinarubylee;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

public class Player {
    // Constants
    private static final float SPEED = 2f;
    private static final float BODY_WIDTH = 0.5f;
    private static final float BODY_HEIGHT = 1.0f;

    private Texture texture;
    private float x, y;

    public Player(Texture texture, float x, float y) {
        this.texture = texture;
        this.x = x;
        this.y = y;
    }

    public void update(float delta) {
        float ix = 0f, iy = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.LEFT)) ix -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT)) ix += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.UP)) iy += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN)) iy -= 1f;
        if (ix == 0f && iy == 0f) return;

        // len will either be 1 or sqrt(2), normalizing speed on the diagonal
        float len = (float) Math.sqrt(ix * ix + iy * iy);
        ix /= len;
        iy /= len;

        float dx = ix * SPEED * delta;
        float dy = iy * SPEED * delta;

        x += dx;
        y += dy;
    }

    public void draw(SpriteBatch batch) {
        batch.setColor(Color.RED);
        batch.draw(texture, x - BODY_WIDTH/2f, y, BODY_WIDTH, BODY_HEIGHT);
        batch.setColor(Color.WHITE);
    }
}
