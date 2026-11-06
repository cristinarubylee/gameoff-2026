package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

public class RoomController {
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    // How far a drag has to go (0-1) for letting go to move the room
    private static final float COMMIT_AMOUNT = 0.5f;

    // Each wall has one doorway, measured along the wall from its middle (negative is toward the back corner)
    private static final float DOOR_CENTER = -0.04f;
    private static final float DOOR_HALF_WIDTH = 0.2f;

    private final Array<Room> rooms = new Array<>();
    private final int rows;
    private final int cols;
    private final Room[] cells;
    private final Player player;

    // Dragging only previews a move; nothing in the world changes until the drag is let go
    private Room dragged;
    private int dragDX, dragDY;
    private float dragAmount;

    private Room carrier;
    private float carryOffX, carryOffY;

    public RoomController(int rows, int cols, Array<Room> initialRooms, Player player) {
        this.rows = rows;
        this.cols = cols;
        this.player = player;
        cells = new Room[rows * cols];
        for (Room r : initialRooms) put(r);
    }

    public int getRows() {
        return rows;
    }

    public int getCols() {
        return cols;
    }

    public boolean outOfBounds(int gridX, int gridY) {
        return gridX < 0 || gridX >= rows || gridY < 0 || gridY >= cols;
    }

    private int index(int gridX, int gridY) {
        return gridY + gridX * cols;
    }

    /** The room at a cell, or null if empty or out of bounds */
    public Room get(int gridX, int gridY) {
        return outOfBounds(gridX, gridY) ? null : cells[index(gridX, gridY)];
    }

    public Array<Room> getRooms() {
        return rooms;
    }

    /** Places a room at its own grid location, replacing any room already there */
    public void put(Room room) {
        int gx = room.getGridX();
        int gy = room.getGridY();

        if (outOfBounds(gx, gy)) {
            throw new IllegalArgumentException("Room at (" + gx + ", " + gy + ") is out of bounds");
        }

        Room old = cells[index(gx, gy)];
        if (old != null) rooms.removeValue(old, true);
        cells[index(gx, gy)] = room;
        rooms.add(room);
    }

    /** Swaps whatever is in two cells instantly, no animation. Returns false if either is out of bounds */
    public boolean swap(int ax, int ay, int bx, int by) {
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

    /** True if a square of half-size r centered on (x, y) is over rooms and not through a wall. */
    public boolean canStand(float x, float y, float r) {
        int x0 = MathUtils.floor(x - r + 0.5f), x1 = MathUtils.floor(x + r + 0.5f);
        int y0 = MathUtils.floor(y - r + 0.5f), y1 = MathUtils.floor(y + r + 0.5f);

        for (int i = x0; i <= x1; i++) {
            for (int j = y0; j <= y1; j++) {
                if (get(i, j) == null) return false;
            }
        }

        boolean crossesX = x0 != x1;
        boolean crossesY = y0 != y1;
        if (crossesX && crossesY) return false; // no cutting corners
        if (crossesX) return fitsDoorway(y - y0, r);
        if (crossesY) return fitsDoorway(x - x0, r);
        return true;
    }

    private static boolean fitsDoorway(float offset, float r) {
        return offset - r >= DOOR_CENTER - DOOR_HALF_WIDTH && offset + r <= DOOR_CENTER + DOOR_HALF_WIDTH;
    }

    /** How many of the player's four corners are inside cell (gx, gy): 0 is clear, 4 is fully inside. */
    private int playerCornersIn(int gx, int gy) {
        float x = player.getGridX();
        float y = player.getGridY();
        float r = Player.RADIUS;
        int count = 0;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                if (MathUtils.floor(x + sx * r + 0.5f) == gx && MathUtils.floor(y + sy * r + 0.5f) == gy) count++;
            }
        }
        return count;
    }

    public boolean isAnySliding() {
        for (int i = 0; i < rooms.size; i++) {
            if (rooms.get(i).isSliding()) return true;
        }
        return false;
    }

    public boolean isBusy() {
        return dragged != null || isAnySliding();
    }

    /** Index into DIRECTIONS of an empty cell next to (gx, gy), or -1 if there is none. */
    private int gapDirection(int gx, int gy) {
        for (int i = 0; i < DIRECTIONS.length; i++) {
            int nx = gx + DIRECTIONS[i][0];
            int ny = gy + DIRECTIONS[i][1];
            if (!outOfBounds(nx, ny) && cells[index(nx, ny)] == null) return i;
        }
        return -1;
    }

    /**
     * A room can be moved if nothing else is moving and it has an empty neighbour. A player
     * standing fully inside rides along; one straddling its walls blocks it.
     */
    public boolean canDrag(int gx, int gy) {
        if (get(gx, gy) == null || isBusy()) return false;
        int corners = playerCornersIn(gx, gy);
        if (corners > 0 && corners < 4) return false;
        return gapDirection(gx, gy) >= 0;
    }

    public boolean startDrag(int gx, int gy) {
        if (!canDrag(gx, gy)) return false;
        dragged = cells[index(gx, gy)];
        dragDX = 0;
        dragDY = 0;
        dragAmount = 0f;
        return true;
    }

    /** True if the dragged room has an empty cell in direction (dx, dy). */
    public boolean canDragToward(int dx, int dy) {
        if (dragged == null || (dx == 0 && dy == 0)) return false;
        int nx = dragged.getGridX() + dx;
        int ny = dragged.getGridY() + dy;
        return !outOfBounds(nx, ny) && cells[index(nx, ny)] == null;
    }

    /** (dx, dy) is a unit step and amount how far along it (0-1). Ignored if that cell isn't empty. */
    public void updateDrag(int dx, int dy, float amount) {
        if (dragged == null) return;
        boolean open = canDragToward(dx, dy);
        dragDX = open ? dx : 0;
        dragDY = open ? dy : 0;
        dragAmount = open ? MathUtils.clamp(amount, 0f, 1f) : 0f;
    }

    public void cancelDrag() {
        dragged = null;
    }

    public Room getDragged() {
        return dragged;
    }

    public int getDragDX() {
        return dragDX;
    }

    public int getDragDY() {
        return dragDY;
    }

    public float getDragAmount() {
        return dragAmount;
    }

    /** True if letting go now would move the room. */
    public boolean dragWillMove() {
        return dragged != null && dragAmount >= COMMIT_AMOUNT;
    }

    /** Lets go. If the drag went far enough the room slides, taking the player with it. */
    public void endDrag() {
        if (dragged == null) return;
        Room room = dragged;
        boolean move = dragWillMove();
        dragged = null;
        if (!move) return;

        int gx = room.getGridX();
        int gy = room.getGridY();
        int nx = gx + dragDX;
        int ny = gy + dragDY;

        if (playerCornersIn(gx, gy) == 4) {
            carrier = room;
            carryOffX = player.getGridX() - gx;
            carryOffY = player.getGridY() - gy;
        }
        cells[index(gx, gy)] = null;
        cells[index(nx, ny)] = room;
        room.slideTo(nx, ny);
    }

    /** Moves the room at (gx, gy) one step by (dx, dy) without dragging. Returns false if it can't. */
    public boolean slide(int gx, int gy, int dx, int dy) {
        if (!startDrag(gx, gy)) return false;
        updateDrag(dx, dy, 1f);
        boolean moved = dragWillMove();
        endDrag();
        return moved;
    }

    public void update(float delta) {
        for (int i = 0; i < rooms.size; i++) rooms.get(i).update(delta);

        if (carrier != null) {
            player.setGrid(carrier.getVisX() + carryOffX, carrier.getVisY() + carryOffY);
            if (!carrier.isSliding()) carrier = null;
        }
    }

    /** Where the player is for deciding what to show. Riding a room counts as already arrived. */
    public float getFocusX() {
        return carrier != null ? carrier.getGridX() + carryOffX : player.getGridX();
    }

    public float getFocusY() {
        return carrier != null ? carrier.getGridY() + carryOffY : player.getGridY();
    }
}
