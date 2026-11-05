package com.badlogic.cristinarubylee.models;

import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

public class Room {
    // Rooms are located within a grid system
    private int gridX, gridY;
    private Texture texture;

    private final float cx = 4, cy = 4; // Where room (0,0) is in the world
    private final float stepX, stepY;
    private final float width, height; // The size of the texture in world units

    public Room(int x, int y, Texture texture){
        gridX = x;
        gridY = y;
        this.texture = texture;

        stepX = 106f / Config.PIXELS_PER_UNIT;
        stepY = 53f / Config.PIXELS_PER_UNIT;

        width = texture.getWidth() / Config.PIXELS_PER_UNIT;
        height = texture.getHeight() / Config.PIXELS_PER_UNIT;
    }

    public void draw(SpriteBatch batch){
        batch.draw(texture, cx + stepX * (gridY - gridX), cy - stepY * (gridX + gridY), width, height);
    }

    public int getGridX() {
        return gridX;
    }

    public int getGridY() {
        return gridY;
    }
}
