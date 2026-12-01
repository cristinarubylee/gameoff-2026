package com.badlogic.cristinarubylee.models;

import com.badlogic.cristinarubylee.traits.Collidable;
import com.badlogic.cristinarubylee.traits.Drawable;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Spritesheet;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;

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
    private TextureRegion sleepFrame;
    private boolean dying; // the death animation is playing (or holding its last frame)
    private float deathTime;
    private Texture sleepZ;

    // Player hops awake!
    private static final float HOP_SECONDS = 0.4f;
    private static final float HOP_HEIGHT = 0.25f; // world units
    private float hopTime = HOP_SECONDS;

    // The Z's over the sleeping player
    private static final int Z_COUNT = 3; // Z's in the air at once
    private static final float Z_PERIOD = 3f;
    private static final float Z_START_HEIGHT = 0.55f;
    private static final float Z_START_X = 0.12f;
    private static final float Z_RISE = 0.7f;
    private static final float Z_SWAY = 0.06f;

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

    /** Puts the player to sleep: this image is drawn, facing south, in place of the animations, with Z's floating above. */
    public void setSleeping(TextureRegion frame, Texture z) {
        sleepFrame = frame;
        sleepZ = z;
    }

    /** The sleeping image is dropped and the next frame is the idle animation, facing south, from its first frame. */
    public void wake() {
        sleepFrame = null;
        dying = false;
        stateTime = 0f;
        hopTime = 0f; // hop up as the idle animation starts
    }

    public boolean die() {
        if (!animations.containsKey("death")) return false;
        dying = true;
        deathTime = 0f;
        sleepFrame = null;
        return true;
    }

    public float getDeathSeconds() {
        return animations.containsKey("death") ? animations.get("death").get(0).getAnimationDuration() : 0f;
    }

    public void tick(float delta) {
        stateTime += delta;
        if (dying) deathTime += delta;
        if (hopTime < HOP_SECONDS) hopTime += delta;
    }

    /** True while the wake-up hop is happening. */
    public boolean isHopping() { return hopTime < HOP_SECONDS; }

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
        if (dying) {
            int row = direction <= 4 ? 4 - direction : direction - 4;
            drawFrame(batch, animations.get("death").get(row).getKeyFrame(deathTime, false), direction > 4 ? -1 : 1); // false: plays once, then holds
            return;
        }
        if (sleepFrame != null) {
            drawFrame(batch, sleepFrame, 1);
            drawSleepZs(batch);
            return;
        }

        String key = switch (state) {
            case Walking -> "walking";
            case Interact -> "interact";
            default -> "idle";
        };
        // Directions 0-4 go from north round to south on the right side, 5-7 are the left side, mirrored
        int row = direction <= 4 ? 4 - direction : direction - 4;
        TextureRegion frame = animations.get(key).get(row).getKeyFrame(stateTime, state != State.Interact);
        drawFrame(batch, frame, direction > 4 ? -1 : 1);
    }

    /** The Z's rise from the head, each fading in and out, staggered. Same pixel scale as the sprites. */
    private void drawSleepZs(SpriteBatch batch) {
        if (sleepZ == null) return;
        float ppu = Config.PIXELS_PER_UNIT;
        float w = sleepZ.getWidth() / ppu, h = sleepZ.getHeight() / ppu;
        for (int i = 0; i < Z_COUNT; i++) {
            float t = (stateTime / Z_PERIOD + i / (float) Z_COUNT) % 1f; // 0 when it appears, 1 when it is gone
            float x = getWorldX() + Z_START_X + MathUtils.sin(t * MathUtils.PI2) * Z_SWAY + liftX;
            float y = getWorldY() + Z_START_HEIGHT + t * Z_RISE + liftY;
            x = Math.round((x - w / 2f) * ppu) / ppu; // centred on x, snapped to the sprite pixel grid
            y = Math.round(y * ppu) / ppu;
            batch.setColor(1f, 1f, 1f, MathUtils.sin(t * MathUtils.PI)); // fades in, then out
            batch.draw(sleepZ, x, y, w, h);
        }
        batch.setColor(1f, 1f, 1f, 1f);
    }

    /** Draws a frame with its bottom centre on the player's feet. flip is -1 to mirror it. */
    private void drawFrame(SpriteBatch batch, TextureRegion frame, int flip) {
        float ppu = Config.PIXELS_PER_UNIT;
        float width = frame.getRegionWidth() / ppu;
        float height = frame.getRegionHeight() / ppu;

        float drawX = Math.round((getWorldX() - (width / 2f * flip) + liftX) * ppu) / ppu;
        float hop = isHopping() ? HOP_HEIGHT * 4f * (hopTime / HOP_SECONDS) * (1f - hopTime / HOP_SECONDS) : 0f; // parabola: up and back down
        float drawY = Math.round((getWorldY() + liftY + hop) * ppu) / ppu;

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
