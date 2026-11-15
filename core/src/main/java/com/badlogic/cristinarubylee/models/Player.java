package com.badlogic.cristinarubylee.models;

import com.badlogic.cristinarubylee.traits.Collidable;
import com.badlogic.cristinarubylee.traits.Drawable;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Spritesheet;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;

public class Player implements Drawable, Collidable {
    // References
    public enum State { Idle, Walking, Interact }
    private static final int[][] DIRS = new int[][]{{5, 6, 7}, {4, -1, 0}, {3, 2, 1}};

    // Constants
    // Floor footprint in grid units, same box form as every other collider. Roughly the sprite's body width
    // on screen; tune with the debug overlay (DebugView).
    private static final float FOOTPRINT_WIDTH = 0.06f;
    private static final float FOOTPRINT_HEIGHT = 0.06f;
    // How tall the sprite is in world units. Visual only (the camera aims at the middle of it), not collision.
    private static final float SPRITE_HEIGHT = 1.0f;

    private final HashMap<String, List<Animation<TextureRegion>>> animations = new HashMap<>();
    private float gridX, gridY;
    private float liftX, liftY; // extra draw offset in world units, set by the ending along with the room's lift

    /** Starts from north, clockwise (0-7) */
    private int direction = 4;
    private float stateTime = 0f;
    private State state = State.Idle;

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

    public void setLift(float x, float y) { liftX = x; liftY = y; }

    public void tick(float delta) {
        stateTime += delta;
    }

    public void setState(State state) {
        if (state != this.state) {
            this.state = state;
            stateTime = 0f;
        }
    }

    public void face(int ix, int iy) {
        direction = DIRS[ix + 1][iy + 1];
    }

    /** Turns to face a point on the floor, snapped to the nearest of the 8 facing directions. */
    public void faceToward(float targetX, float targetY) {
        float dx = targetX - gridX, dy = targetY - gridY;
        // Screen right is (-gridX, +gridY) and screen up is (-gridX, -gridY), as in PlayerController
        float right = dy - dx;
        float up = -(dx + dy);
        if (right == 0f && up == 0f) return;
        int octant = Math.round((float) Math.atan2(up, right) / (float) (Math.PI / 4));
        int ix = Math.round((float) Math.cos(octant * Math.PI / 4));
        int iy = Math.round((float) Math.sin(octant * Math.PI / 4));
        face(ix, iy);
    }

    public void setGrid(float gridX, float gridY) {
        this.gridX = gridX;
        this.gridY = gridY;
    }

    @Override
    public float getDepth() {
        int roomX = Math.round(gridX);   // room whose center is nearest
        int roomY = Math.round(gridY);
        return roomX + roomY + 0.5f + 0.2f * ((gridX - roomX) + (gridY - roomY));
    }

    public void draw(SpriteBatch batch) {
        TextureRegion frame;
        int flip = 1;
        boolean looping = true;

        List<Animation<TextureRegion>> currentAnimation = animations.get("walking");

        switch (state) {
            case Walking -> currentAnimation = animations.get("walking");
            case Interact -> {
                currentAnimation = animations.get("interact");
                looping = false;
            }
            default -> currentAnimation = animations.get("idle");
        }

        switch (direction) {
            case 0 -> frame = currentAnimation.get(4).getKeyFrame(stateTime, looping);
            case 1 -> frame = currentAnimation.get(3).getKeyFrame(stateTime, looping);
            case 2 -> frame = currentAnimation.get(2).getKeyFrame(stateTime, looping);
            case 3 -> frame = currentAnimation.get(1).getKeyFrame(stateTime, looping);
            case 4 -> frame = currentAnimation.get(0).getKeyFrame(stateTime, looping);
            case 5 -> {
                frame = currentAnimation.get(1).getKeyFrame(stateTime, looping);
                flip = -1;
            }
            case 6 -> {
                frame = currentAnimation.get(2).getKeyFrame(stateTime, looping);
                flip = -1;
            }
            case 7 -> {
                frame = currentAnimation.get(3).getKeyFrame(stateTime, looping);
                flip = -1;
            }
            default -> frame = new TextureRegion();
        }

        float ppu = Config.PIXELS_PER_UNIT;
        float width = frame.getRegionWidth() / ppu;
        float height = frame.getRegionHeight() / ppu;

        float drawX = Math.round((getWorldX() - (width / 2f * flip) + liftX) * ppu) / ppu;
        float drawY = Math.round((getWorldY() + liftY) * ppu) / ppu;

        batch.draw(frame, drawX, drawY, width * flip, height);
    }


    public boolean isInteracting() {
        return state == State.Interact && stateTime < animations.get("interact").get(0).getAnimationDuration();
    }

    @Override
    public float getOpacity() {
        return 1f;
    }

    @Override
    public float getGridX() {
        return gridX;
    }

    @Override
    public float getGridY() {
        return gridY;
    }

    @Override
    public float getHalfW() {
        return FOOTPRINT_WIDTH / 2f;
    }

    @Override
    public float getHalfH() {
        return FOOTPRINT_HEIGHT / 2f;
    }

    public float getWorldX() {
        return Room.worldX(gridX, gridY);
    }

    public float getWorldY() {
        return Room.worldY(gridX, gridY);
    }

    public static float getSpriteHeight() {
        return SPRITE_HEIGHT;
    }
}
