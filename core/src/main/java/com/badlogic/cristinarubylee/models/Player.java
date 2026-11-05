package com.badlogic.cristinarubylee.models;

import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Drawable;
import com.badlogic.cristinarubylee.util.Spritesheet;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class Player implements Drawable {
    // References
    public enum State { Idle, Walking }
    private static final int[][] DIRS = new int[][]{{5, 6, 7}, {4, -1, 0}, {3, 2, 1}};

    // Constants
    private static final float SPEED = 0.5f;
    private static final float BODY_WIDTH = 1.0f;
    private static final float BODY_HEIGHT = 1.0f;
    private static final float INV_SQRT2 = 0.70710678f;

    private final HashMap<String, List<Animation<TextureRegion>>> animations = new HashMap<>();
    private float gridX, gridY;

    /** Starts from north, clockwise (0-7) */
    private int direction = 4;
    private float stateTime = 0f;
    private State state = State.Walking;

    public Player(float gridX, float gridY, HashMap<String, Spritesheet> spritesheets) {
        for (String key : spritesheets.keySet()) {
            List<Animation<TextureRegion>> animationsList = new ArrayList<>();

            Spritesheet s = spritesheets.get(key);
            Texture t = s.texture();
            TextureRegion[][] tmp = TextureRegion.split(t, t.getWidth() / s.cols(), t.getHeight() / s.rows());

            // 0 -> S
            // 1 -> SE, flip for SW
            // 2 -> E, flip for W
            // 3 -> NE, flip for NW
            // 4 -> N
            for (int i = 0; i < 5; i++){
                animationsList.add(new Animation<>(s.frameRate(), tmp[i]));
            }

            animations.put(key, animationsList);
        }

        this.gridX = gridX;
        this.gridY = gridY;
    }

    public void update(float delta) {
        stateTime += delta;

        float ix = 0f, iy = 0f;
        if (Gdx.input.isKeyPressed(Input.Keys.LEFT)) ix -= 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.RIGHT)) ix += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.UP)) iy += 1f;
        if (Gdx.input.isKeyPressed(Input.Keys.DOWN)) iy -= 1f;
        if (ix == 0f && iy == 0f) {
            state = State.Idle;
            return;
        };

        state = State.Walking;
        direction = DIRS[(int)ix + 1][(int)iy + 1];

        // len will either be 1 or sqrt(2)
        float len = (float) Math.sqrt(ix * ix + iy * iy);
        ix /= len;
        iy /= len;

        // Screen right is (-gridX, +gridY) and screen up is (-gridX, -gridY)
        float dx = -(ix + iy) * INV_SQRT2 * SPEED * delta;
        float dy = (ix - iy) * INV_SQRT2 * SPEED * delta;

        gridX += dx;
        gridY += dy;
    }

    @Override
    public float getDepth() {
        int roomX = Math.round(gridX);   // room whose center is nearest
        int roomY = Math.round(gridY);
        return roomX + roomY + 0.5f;
    }

    public void draw(SpriteBatch batch) {
        TextureRegion frame;
        int flip = 1;

        List<Animation<TextureRegion>> currentAnimation = animations.get("walking");;

        switch (state) {
            case Walking -> currentAnimation = animations.get("walking");
            default -> currentAnimation = animations.get("idle");
        }

        switch (direction) {
            case 0 -> frame = currentAnimation.get(4).getKeyFrame(stateTime, true);
            case 1 -> frame = currentAnimation.get(3).getKeyFrame(stateTime, true);
            case 2 -> frame = currentAnimation.get(2).getKeyFrame(stateTime, true);
            case 3 -> frame = currentAnimation.get(1).getKeyFrame(stateTime, true);
            case 4 -> frame = currentAnimation.get(0).getKeyFrame(stateTime, true);
            case 5 -> {
                frame = currentAnimation.get(1).getKeyFrame(stateTime, true);
                flip = -1;
            }
            case 6 -> {
                frame = currentAnimation.get(2).getKeyFrame(stateTime, true);
                flip = -1;
            }
            case 7 -> {
                frame = currentAnimation.get(3).getKeyFrame(stateTime, true);
                flip = -1;
            }
            default -> frame = new TextureRegion();
        }

        float width = frame.getRegionWidth() / Config.PIXELS_PER_UNIT;
        float height = frame.getRegionHeight() / Config.PIXELS_PER_UNIT;
        batch.draw(frame, getWorldX() - (width / 2f * flip), getWorldY(), width * flip, height);
    }

    @Override
    public float getOpacity() {
        return 1f;
    }

    public float getGridX() {
        return gridX;
    }

    public float getGridY() {
        return gridY;
    }

    public float getWorldX() {
        return Room.worldX(gridX, gridY);
    }

    public float getWorldY() {
        return Room.worldY(gridX, gridY);
    }

    public static float getBodyWidth() {
        return BODY_WIDTH;
    }

    public static float getBodyHeight() {
        return BODY_HEIGHT;
    }
}
