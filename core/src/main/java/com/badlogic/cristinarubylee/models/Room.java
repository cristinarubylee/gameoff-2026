package com.badlogic.cristinarubylee.models;

import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

public class Room {
    // Rooms are located within a grid system
    private int gridX, gridY;
    private Texture texture;

    private static final float cx = 4;
    private static final float cy = 4; // Where room (0,0) is in the world
    private static final float stepX = 106f / Config.PIXELS_PER_UNIT;
    private static final float stepY = 53f / Config.PIXELS_PER_UNIT;;
    private final float width, height; // The size of the texture in world units

    public Room(int x, int y, Texture texture){
        gridX = x;
        gridY = y;
        this.texture = texture;

        width = texture.getWidth() / Config.PIXELS_PER_UNIT;
        height = texture.getHeight() / Config.PIXELS_PER_UNIT;
    }

    public void draw(SpriteBatch batch){
        batch.draw(texture, worldX(gridX, gridY), worldY(gridX, gridY), width, height);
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
}
