package com.badlogic.cristinarubylee.models;

import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Drawable;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.utils.Array;

public class Room {
    // Rooms are located within a grid system
    private int gridX, gridY;

    private Texture wallsTexture;
    private Texture floorTexture;

    private float wallOpacity = 1f;
    private float floorOpacity = 1f;

    private static final float cx = 0, cy = 0; // Where room (0,0) is in the world
    private static final float STEP_X_PX = 106f;
    private static final float STEP_Y_PX = 53f;
    private static final float OFFSET_PX = 62f;

    private static final float stepX = STEP_X_PX / Config.PIXELS_PER_UNIT;
    private static final float stepY = STEP_Y_PX / Config.PIXELS_PER_UNIT;

    private static final float SLIDE_SECONDS = 0.3f;
    private boolean sliding = false;
    private float visX, visY; // where the room is drawn, in grid units (trails the cell while sliding)
    private float fromX, fromY; // where the current slide started
    private float slideProgress; // 0 - 1

    private float floorPxX() { return STEP_X_PX * (visY - visX) - floorTexture.getWidth() / 2f; }
    private float floorPxY() { return -STEP_Y_PX * (visX + visY) - floorTexture.getHeight() / 2f; }
    private static float snapPx(float px) { return Math.round(px) / Config.PIXELS_PER_UNIT; }

    private final Drawable walls = new Drawable() {
        @Override
        public float getDepth() {
            return gridX + gridY;
        }
        @Override
        public void draw(SpriteBatch batch) {
            batch.draw(wallsTexture,
                snapPx(floorPxX()),
                snapPx(floorPxY() + OFFSET_PX),
                wallsTexture.getWidth() / Config.PIXELS_PER_UNIT,
                wallsTexture.getHeight() / Config.PIXELS_PER_UNIT);
        }
        @Override
        public float getOpacity() {
            return wallOpacity;
        }
    };

    private final Drawable floor = new Drawable() {
        @Override
        public float getDepth() {
            return gridX + gridY - 1000; // Floor should be behind everything
        }
        @Override
        public void draw(SpriteBatch batch) {
            batch.draw(floorTexture,
                snapPx(floorPxX()),
                snapPx(floorPxY()),
                floorTexture.getWidth() / Config.PIXELS_PER_UNIT,
                floorTexture.getHeight() / Config.PIXELS_PER_UNIT);
        }
        @Override
        public float getOpacity() {
            return floorOpacity;
        }
    };

    public void collectDrawables(Array<Drawable> drawables){
        drawables.add(walls);
        drawables.add(floor);
    }

    public Room(int x, int y, Texture walls, Texture floor){
        gridX = x;
        gridY = y;
        visX = x;
        visY = y;
        wallsTexture = walls;
        floorTexture = floor;
    }

    public void update(float delta) {
        if (!sliding) return;
        slideProgress = Math.min(1f, slideProgress + delta / SLIDE_SECONDS);
        float t = Interpolation.sine.apply(slideProgress);
        visX = fromX + (gridX - fromX) * t;
        visY = fromY + (gridY - fromY) * t;
        if (slideProgress >= 1f) {
            sliding = false;
            visX = gridX;
            visY = gridY;
        }
    }

    /**
     * Moves the room to a new cell with a sliding animation.
     * Room belongs to new cell right away, visuals then catch up
     */
    public void slideTo(int gridX, int gridY) {
        fromX = visX;
        fromY = visY;
        this.gridX = gridX;
        this.gridY = gridY;
        slideProgress = 0f;
        sliding = true;
    }

    public int getGridX() {
        return gridX;
    }

    public int getGridY() {
        return gridY;
    }

    public void setGrid(int gridX, int gridY){
        this.gridX = gridX;
        this.gridY = gridY;
        visX = gridX;
        visY = gridY;
        sliding = false;
    }

    public float getVisX() {
        return visX;
    }

    public float getVisY() {
        return visY;
    }

    public static float worldX(float gridX, float gridY) {
        return cx + stepX * (gridY - gridX);
    }

    public static float worldY(float gridX, float gridY) {
        return cy - stepY * (gridX + gridY);
    }

    public float getWallOpacity() {
        return wallOpacity;
    }

    public void setWallOpacity(float opacity) { this.wallOpacity = opacity; }

    public float getFloorOpacity() {
        return floorOpacity;
    }

    public void setFloorOpacity(float opacity) {
        this.floorOpacity = opacity;
    }

    public void setOpacity(float opacity) {
        this.wallOpacity = opacity;
        this.floorOpacity = opacity;
    }

    public boolean isSliding() {
        return sliding;
    }
}
