package com.badlogic.cristinarubylee.models;

import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Drawable;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Array;

public class Room {
    // Rooms are located within a grid system
    private int gridX, gridY;

    private Texture wallsTexture;
    private Texture floorTexture;

    private float wallOpacity = 1f;
    private float floorOpacity = 1f;

    private static final float cx = 0, cy = 0; // Where room (0,0) is in the world
    private static final float stepX = 106f / Config.PIXELS_PER_UNIT;
    private static final float stepY = 53f / Config.PIXELS_PER_UNIT;;
    private static final float offset = 62f / Config.PIXELS_PER_UNIT; // How many units to offset the walls by

    private  float floorDrawX() { return  worldX(gridX, gridY) - (floorTexture.getWidth() / Config.PIXELS_PER_UNIT) /  2f; }
    private  float floorDrawY() { return  worldY(gridX, gridY) - (floorTexture.getHeight() / Config.PIXELS_PER_UNIT) / 2f; }

    private final Drawable walls = new Drawable() {
        @Override
        public float getDepth() {
            return gridX + gridY;
        }
        @Override
        public void draw(SpriteBatch batch) {
            batch.draw(wallsTexture, floorDrawX(), floorDrawY() + offset, wallsTexture.getWidth() / Config.PIXELS_PER_UNIT, wallsTexture.getHeight() / Config.PIXELS_PER_UNIT);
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
            batch.draw(floorTexture, floorDrawX(), floorDrawY(), floorTexture.getWidth() / Config.PIXELS_PER_UNIT, floorTexture.getHeight() / Config.PIXELS_PER_UNIT);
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
        wallsTexture = walls;
        floorTexture = floor;
    }

    public int getGridX() {
        return gridX;
    }

    public int getGridY() {
        return gridY;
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

    public void setWallOpacity(float opacity) {
        this.wallOpacity = opacity;
    }

    public float getFloorOpacity() {
        return floorOpacity;
    }

    public void setFloorOpacity(float opacity) {
        this.floorOpacity = opacity;
    }
}
