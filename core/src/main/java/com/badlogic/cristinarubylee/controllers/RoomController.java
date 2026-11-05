package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

public class RoomController {
    private static final float REST_OPACITY = 0.1f;
    private static final float APPROACH_OPACITY = 0.2f;
    private static final float SMOOTHING = 4f;
    private static final float HEADING_START = 0.05f;
    private static final float HEADING_FULL = 0.25f;
    private static final float HANDOVER = 0.08f; // half-width of the zone around a wall where the player is "in" both rooms

    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}; // fixed last entry

    private Array<Room> rooms = new Array<>();
    private final int rows;
    private final int cols;
    private final Room[] cells;
    private final Player player;

    public RoomController(int rows, int cols, Array<Room> rooms, Player player){
        this.rows = rows;
        this.cols = cols;
        cells = new Room[rows * cols];
        for (Room r : rooms) put(r);
        this.player = player;
        update(1000f);
    }

    public boolean outOfBounds(int gridX, int gridY) {
        return gridX < 0 || gridX >= rows || gridY < 0 || gridY >= cols;
    }

    private int index(int gridX, int gridY) {
        return gridY + gridX * cols; // was * rows, which only works for square grids
    }

    /** The room at a cell, or null if empty or out of bounds */
    public Room get(int gridX, int gridY) {
        return outOfBounds(gridX, gridY) ? null : cells[index(gridX, gridY)];
    }

    public Array<Room> getRooms() {
        return rooms;
    }

    /** Places a room at its own grid location, replacing any room already there */
    public void put (Room room) {
        int gx = room.getGridX();
        int gy = room.getGridY();

        if (outOfBounds(gx, gy)) {
            throw new IllegalArgumentException("Room at (" + gx + ", " + gy + ") is out of bounds");
        }

        Room old = cells[index(gx, gy)];
        if (old != null) rooms.removeValue(old, true);
        // these two lines used to be inside the if, so rooms in empty cells were never added
        cells[index(gx, gy)] = room;
        rooms.add(room);
    }

    /** Swaps whatever is in two cells instantly, no anomation
     * Returns false if either cell is out of bounds
     */
    public boolean swap (int ax, int ay, int bx, int by) {
        if (outOfBounds(ax, ay) || outOfBounds(bx, by)) return false;
        int ia = index(ax, ay);
        int ib = index(bx, by);
        Room a = cells[ia];
        Room b = cells[ib];
        cells[ia] = b;
        cells[ib] = a;
        if (a != null) a.setGrid(bx, by);
        if (b != null) b.setGrid(ax, ay);
        return true;
    }

    public boolean isAnySliding() {
        for (Room r : rooms) {
            if (r.isSliding()) return true;
        }
        return false;
    }

    /** Slides the room at (gx, gy) into an empty neighboring cell. Returns false if it can't */
    public boolean slide(int gx, int gy) {
        Room room = get(gx, gy);
        if (room == null || isAnySliding()) return false;

        for (int[] d : DIRECTIONS) {
            int nx = gx + d[0];
            int ny = gy + d[1];
            if (!outOfBounds(nx, ny) && cells[index(nx, ny)] == null) {
                cells[index(gx, gy)] = null;
                cells[index(nx, ny)] = room;
                room.slideTo(nx, ny);
                return true;
            }
        }
        return false;
    }

    public void update(float delta) {
        float k = 1f - (float) Math.exp(-SMOOTHING * delta);
        for (Room r : rooms) {
            r.update(delta);
            float target = targetOpacity(r.getGridX(), r.getGridY(), player.getGridX(), player.getGridY());
            r.setOpacity(MathUtils.lerp(r.getFloorOpacity(), target, k));
        }
    }

    private float targetOpacity(int gx, int gy, float playerX, float playerY) {
        int cx = MathUtils.floor(playerX + 0.5f);
        int cy = MathUtils.floor(playerY + 0.5f);

        float total = 0f, result = 0f;
        for (int i = cx - 1; i <= cx + 1; i++) {
            float wx = axisWeight(playerX - i);
            if (wx <= 0f) continue;
            for (int j = cy - 1; j <= cy + 1; j++) {
                if (get(i, j) == null) continue; // player can't be in a room that doesn't exist
                float w = wx * axisWeight(playerY - j);
                if (w <= 0f) continue;
                total += w;
                result += w * level(gx - i, gy - j, playerX - i, playerY - j);
            }
        }
        return total > 0f ? result / total : 0f;
    }

    /** 1 well inside a cell along one axis, 0 well outside */
    private static float axisWeight(float offset) {
        float t = MathUtils.clamp((Math.abs(offset) - (0.5f - HANDOVER)) / (2f * HANDOVER), 0f, 1f);
        return Interpolation.smooth.apply(1f, 0f, t);
    }

    /** Opacity of a room, given the player is in room Y. (dx, dy) is the room's offset from Y, (ox, oy) is the player's offset from Y's center */
    private static float level(int dx, int dy, float ox, float oy) {
        if (dx == 0 && dy == 0) return 1f;
        if (Math.abs(dx) + Math.abs(dy) != 1) return 0f; // doesn't share a wall with Y

        float toward = dx != 0 ? ox * dx : oy * dy; // 0 at center, 0.5 at the shared wall
        float h = MathUtils.clamp((toward - HEADING_START) / (HEADING_FULL - HEADING_START), 0f, 1f);
        return Interpolation.smooth.apply(REST_OPACITY, APPROACH_OPACITY, h);
    }

}
