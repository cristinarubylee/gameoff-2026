package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.models.props.Interactable;
import com.badlogic.cristinarubylee.traits.Collidable;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * Debug overlay drawn over the world: collision boxes, prop foot points and room walls.
 * Draws everything from the models' public getters, so the models know nothing about debugging.
 *
 * Items: footprint (red, orange if not solid), footprint center (yellow), and the foot point the sprite
 * stands on (cyan), which is the footprint's front corner. Player: collision box (green).
 * Rooms: inner face of the back walls (magenta) with the doorways left open, and the grid props are placed on (grey).
 */
public class DebugView {
    private static final float CROSS = 0.1f; // half size of the marker crosses, in world units

    private final Viewport viewport;
    private final ShapeRenderer sr = new ShapeRenderer(5000, Assets.shapeShader());
    private boolean enabled = false;

    public DebugView(Viewport viewport) {
        this.viewport = viewport;
    }

    public void toggle() {
        enabled = !enabled;
    }

    public boolean isEnabled() {
        return enabled;
    }

    /** Call inside the world's buffer, after the world has been drawn. Does nothing while disabled. */
    public void render(Array<Room> rooms, Player player) {
        if (!enabled) return;

        sr.setProjectionMatrix(viewport.getCamera().combined);
        sr.begin(ShapeRenderer.ShapeType.Line);
        for (Room room : rooms) {
            for (Interactable item : room.getProps()) drawItem(item);
        }
        outline(player, Color.GREEN);
        for (Room room : rooms) drawWalls(room);
        for (Room room : rooms) drawTiles(room);
        sr.end();
    }

    private void drawItem(Interactable item) {
        outline(item, item.isSolid() ? Color.RED : Color.ORANGE);
        cross(Room.worldX(item.getGridX(), item.getGridY()), Room.worldY(item.getGridX(), item.getGridY()), Color.YELLOW);
        cross(item.getFootWorldX(), item.getFootWorldY(), Color.CYAN);
    }

    /** Outlines a collision box, projected onto the screen. */
    private void outline(Collidable c, Color color) {
        float gx = c.getGridX(), gy = c.getGridY();
        float hw = c.getHalfW(), hh = c.getHalfH();
        float[] cx = {gx - hw, gx + hw, gx + hw, gx - hw};
        float[] cy = {gy - hh, gy - hh, gy + hh, gy + hh};
        sr.setColor(color);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            gridLine(cx[i], cy[i], cx[j], cy[j]);
        }
    }

    private void drawWalls(Room room) {
        sr.setColor(Color.MAGENTA);
        float gx = room.getVisX(), gy = room.getVisY();
        float d0 = Room.DOOR_CENTER - Room.DOOR_HALF_WIDTH, d1 = Room.DOOR_CENTER + Room.DOOR_HALF_WIDTH;
        float wx = gx - 0.5f + Room.WALL_THICKNESS, wy = gy - 0.5f + Room.WALL_THICKNESS;

        // wall along the -x edge, running in y
        if (room.isWallXOpen()) {
            gridLine(wx, gy - 0.5f, wx, gy + d0);
            gridLine(wx, gy + d1, wx, gy + 0.5f);
        } else {
            gridLine(wx, gy - 0.5f, wx, gy + 0.5f);
        }

        // wall along the -y edge, running in x
        if (room.isWallYOpen()) {
            gridLine(gx - 0.5f, wy, gx + d0, wy);
            gridLine(gx + d1, wy, gx + 0.5f, wy);
        } else {
            gridLine(gx - 0.5f, wy, gx + 0.5f, wy);
        }
    }

    /** The grid props are placed on: the floor between the back walls and the open edges, in TILES by TILES tiles. */
    private void drawTiles(Room room) {
        sr.setColor(Color.GRAY);
        float gx = room.getVisX(), gy = room.getVisY();
        for (int i = 0; i <= Room.TILES; i++) {
            float edge = Room.FLOOR_START + i * Room.TILE_SIZE;
            gridLine(gx + edge, gy + Room.FLOOR_START, gx + edge, gy + 0.5f);
            gridLine(gx + Room.FLOOR_START, gy + edge, gx + 0.5f, gy + edge);
        }
    }

    private void cross(float worldX, float worldY, Color color) {
        sr.setColor(color);
        sr.line(worldX - CROSS, worldY, worldX + CROSS, worldY);
        sr.line(worldX, worldY - CROSS, worldX, worldY + CROSS);
    }

    /** A line between two points given in grid units. */
    private void gridLine(float ax, float ay, float bx, float by) {
        sr.line(Room.worldX(ax, ay), Room.worldY(ax, ay), Room.worldX(bx, by), Room.worldY(bx, by));
    }

    public void dispose() {
        sr.dispose();
    }
}
