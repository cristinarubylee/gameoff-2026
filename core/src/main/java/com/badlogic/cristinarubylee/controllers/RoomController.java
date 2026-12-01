package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.props.Interactable;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

public class RoomController {
    private static final int[][] DIRECTIONS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    // How far a drag has to go (0-1) for letting go to move the room
    private static final float COMMIT_AMOUNT = 0.5f;

    // How far past a cell's edge (grid units) the player is put when they are nudged fully into a cell. Tiny, but more than
    // float rounding, so the player is never left exactly on the edge and still counted as in both cells.
    private static final float NUDGE_MARGIN = 0.002f;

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

    private int moveCount; // rooms moved so far, by mouse or keyboard
    private Room alone; // set once the ending scene has taken one room out of the level: see standAlone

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

    /** The room the player counts as being in, null over a gap. */
    public Room getPlayerRoom() {
        return get(getFocusCellX(), getFocusCellY());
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

    /**
     * True if a box centered on (x, y) with half extents (hw, hh) is over rooms, not stopped by a wall
     * and not in an item. Each room decides about its own walls; this only knows which rooms exist.
     */
    public boolean canStand(float x, float y, float hw, float hh) {
        if (alone != null) return canStandIn(alone, x, y, hw, hh);
        for (int i = MathUtils.floor(x - hw + 0.5f); i <= MathUtils.floor(x + hw + 0.5f); i++) {
            for (int j = MathUtils.floor(y - hh + 0.5f); j <= MathUtils.floor(y + hh + 0.5f); j++) {
                Room room = get(i, j);
                if (room == null || !canStandIn(room, x, y, hw, hh)) return false;
            }
        }

        // A doorway has to lead into a room. If the room beyond it has moved away while the player is standing
        // in the doorway, they aren't stuck: they can still walk out, they just can't step into a dead end.
        if (inDeadEndDoorway(x, y, hw, hh) && !inDeadEndDoorway(player.getGridX(), player.getGridY(), hw, hh)) return false;

        return true;
    }

    /** From now on this is the only room that matters for standing: its walls and props still stop the player, and anywhere outside it is open ground. The ending scene does this. */
    public void standAlone(Room room) {
        alone = room;
    }

    /** True if this spot is outside the room the ending scene left standing, which means it is grass. */
    public boolean onGrass(float x, float y) {
        return alone != null && Math.max(Math.abs(x - alone.getGridX()), Math.abs(y - alone.getGridY())) > 0.5f;
    }

    /** True if the box is not stopped by the room's walls or by anything in it. */
    private boolean canStandIn(Room room, float x, float y, float hw, float hh) {
        return !room.blocks(x, y, hw, hh) && !propBlocks(room, x, y, hw, hh);
    }

    /** True if a prop in the room stops the box. A prop the player is already overlapping doesn't block, so they can always walk out of it. */
    private boolean propBlocks(Room room, float x, float y, float hw, float hh) {
        Array<Interactable> props = room.getProps();
        for (int i = 0; i < props.size; i++) {
            Interactable item = props.get(i);
            if (item.blocks(x, y, hw, hh) && !item.blocks(player.getGridX(), player.getGridY(), hw, hh)) return true;
        }
        return false;
    }

    /** True if the box is inside a doorway whose other side is empty (no room there). */
    private boolean inDeadEndDoorway(float x, float y, float hw, float hh) {
        for (int i = MathUtils.floor(x - hw + 0.5f); i <= MathUtils.floor(x + hw + 0.5f); i++) {
            for (int j = MathUtils.floor(y - hh + 0.5f); j <= MathUtils.floor(y + hh + 0.5f); j++) {
                Room room = get(i, j);
                if (room == null) continue;
                int walls = room.wallsTouched(x, y, hw, hh);
                if ((walls & Room.WALL_X) != 0 && get(i - 1, j) == null) return true;
                if ((walls & Room.WALL_Y) != 0 && get(i, j - 1) == null) return true;
            }
        }
        return false;
    }

    /** How many of the player's four corners are inside cell (gx, gy): 0 is clear, 4 is fully inside. */
    private int playerCornersIn(int gx, int gy) {
        float x = player.getGridX();
        float y = player.getGridY();
        int count = 0;
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sy = -1; sy <= 1; sy += 2) {
                if (MathUtils.floor(x + sx * player.getHalfW() + 0.5f) == gx
                    && MathUtils.floor(y + sy * player.getHalfH() + 0.5f) == gy) count++;
            }
        }
        return count;
    }

    /**
     * Where the player is put to stand fully inside the cell their middle is in (the same cell getFocusCell counts them
     * in), or null if that spot is not somewhere they can stand. Only used when they straddle a cell edge, such as in a
     * doorway between two rooms. They move by less than their own width, and nothing is checked past that spot.
     */
    private float[] nudgeTarget() {
        float hw = player.getHalfW(), hh = player.getHalfH();
        float x = player.getGridX(), y = player.getGridY();
        int cx = Math.round(x), cy = Math.round(y);
        if (get(cx, cy) == null) return null;
        float tx = MathUtils.clamp(x, cx - 0.5f + hw + NUDGE_MARGIN, cx + 0.5f - hw - NUDGE_MARGIN);
        float ty = MathUtils.clamp(y, cy - 0.5f + hh + NUDGE_MARGIN, cy + 0.5f - hh - NUDGE_MARGIN);
        if (!canStand(tx, ty, hw, hh) || !canStand((x + tx) / 2f, (y + ty) / 2f, hw, hh)) return null; // the spot, and halfway there
        return new float[] {tx, ty};
    }

    public boolean isAnySliding() {
        for (int i = 0; i < rooms.size; i++) {
            if (rooms.get(i).isSliding()) return true;
        }
        return false;
    }

    /** How many times a room has been moved since this level began. */
    public int getMoveCount() {
        return moveCount;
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
     * standing fully inside rides along. One straddling its edge (in a doorway between two rooms) is first
     * moved fully into the cell their middle is in, so they ride along only if that is this room; if there is
     * nowhere to put them (a wall or prop is in the way) the room can't move.
     */
    public boolean canDrag(int gx, int gy) {
        if (get(gx, gy) == null || isBusy()) return false;
        int corners = playerCornersIn(gx, gy);
        if (corners > 0 && corners < 4 && nudgeTarget() == null) return false;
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
        if (dragged.isFixed()) return false;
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
        int corners = playerCornersIn(gx, gy);
        if (corners > 0 && corners < 4) { // straddling this room's edge: put the player fully into one cell first
            float[] spot = nudgeTarget();
            if (spot == null) return; // canDrag said there was one, so this is only for safety
            player.setGrid(spot[0], spot[1]);
        }
        moveCount++;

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
        Audio.playAt(Audio.ROOM_SLIDE, nx, ny, 1f, 0.1f);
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
        for (int i = 0; i < rooms.size; i++) {
            Room r = rooms.get(i);
            boolean wasSliding = r.isSliding();
            r.update(delta);
            if (wasSliding && !r.isSliding()) Audio.playAt(Audio.ROOM_LAND, r.getGridX(), r.getGridY(), 1f, 0.2f);
        }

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

    /** The cell the player counts as being in. May be empty or out of bounds. */
    public int getFocusCellX() {
        return Math.round(getFocusX());
    }

    public int getFocusCellY() {
        return Math.round(getFocusY());
    }
}
