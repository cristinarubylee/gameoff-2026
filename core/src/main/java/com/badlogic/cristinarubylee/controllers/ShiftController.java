package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.views.ShiftDeviceView;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;

/**
 * Input for the shift panel, by mouse or keyboard.
 * Mouse: press a room, drag toward an empty cell, let go. A room that can't go that way is pulled a little, then shakes
 * To cancel, drag back to the middle before letting go
 *
 * Keyboard (WASD, the arrows and E belong to the player, so the panel uses I J K L):
 * I J K L
 * Space
 * Pressing the opposite direction goes back to the middle, so Space then cancels instead of moving the room
 * A mouse press cancels a keyboard grab straight away
 */
public class ShiftController {
    private static final int[] UP = {Input.Keys.I, Input.Keys.NUMPAD_8};
    private static final int[] DOWN = {Input.Keys.K, Input.Keys.NUMPAD_2};
    private static final int[] LEFT = {Input.Keys.J, Input.Keys.NUMPAD_4};
    private static final int[] RIGHT = {Input.Keys.L, Input.Keys.NUMPAD_6};
    private static final int[] GRAB = {Input.Keys.SPACE};

    private static final float REPEAT_DELAY = 0.25f; // seconds before a held cursor key starts repeating
    private static final float REPEAT_RATE = 0.08f; // seconds between repeats after that
    private static final float DEAD_ZONE = 0.12f; // cells the mouse must move before a direction is picked
    private static final float SWITCH_MARGIN = 0.4f; // cells sideways, beyond the distance along, before the direction changes

    private final RoomController rooms;
    private final ShiftDeviceView view;
    private final GridPoint2 cell = new GridPoint2();
    private final Vector2 start = new Vector2();
    private final Vector2 now = new Vector2();

    private boolean wasOpen;
    private int cursorX, cursorY;
    private boolean keyboardCursor; // true while the keyboard is steering the cursor; moving the mouse hands it back
    private boolean hoverOn; // false from opening until the first real input; nothing is hovered or outlined while it is false

    // Mouse drag. The direction is picked once the mouse leaves the dead zone and then kept (see pickDirection).
    private boolean dragging;
    private boolean dragStarted; // the room accepted rooms.startDrag (locked rooms never do)
    private int dragX, dragY; // the room that was pressed
    private int dirX, dirY; // chosen direction in grid steps, 0 0 for none yet
    private boolean blocked; // the chosen direction can't be moved in
    private boolean previewing; // rooms is currently showing a target in (previewX, previewY)
    private int previewX, previewY;

    // Keyboard
    private boolean keyboardGrab;
    private int pickX, pickY; // direction chosen while grabbed
    private int heldX, heldY; // cursor direction currently held, for repeating
    private float repeatTimer;

    private boolean lockedTried; // a room that can't move was tried since the last takeLockedTry()

    public ShiftController(RoomController rooms, ShiftDeviceView view) {
        this.rooms = rooms;
        this.view = view;
    }

    /** True once after a locked room was clicked, dragged or grabbed. */
    public boolean takeLockedTry() {
        boolean tried = lockedTried;
        lockedTried = false;
        return tried;
    }

    public void update() {
        boolean open = view.isOpen();
        if (open && !wasOpen) {
            cursorX = MathUtils.clamp(rooms.getFocusCellX(), 0, rooms.getRows() - 1);
            cursorY = MathUtils.clamp(rooms.getFocusCellY(), 0, rooms.getCols() - 1);
            keyboardCursor = true; // the keyboard cursor starts on the focus cell; the first mouse movement takes over
            hoverOn = false; // but nothing shows until the player actually does something
            heldX = heldY = 0;
        }
        wasOpen = open;

        if (!open) {
            if ((dragging && dragStarted) || keyboardGrab) rooms.cancelDrag();
            view.clearPull();
            dragging = keyboardGrab = false;
            view.setCursor(-1, -1);
            return;
        }

        if (Gdx.input.getDeltaX() != 0 || Gdx.input.getDeltaY() != 0 || Gdx.input.justTouched()) {
            keyboardCursor = false;
            hoverOn = true; // moving or clicking the mouse is input
        }
        if (keyboardGrab && Gdx.input.justTouched()) endKeyboardGrab(false); // a mouse press takes over right away

        if (dragging) {
            dragWithMouse();
        } else if (keyboardGrab) {
            grabbedKeys();
        } else if (!(Gdx.input.justTouched() && startMouse())) {
            browseKeys(Gdx.graphics.getDeltaTime());
        }

        if (dragging || keyboardGrab) hoverOn = true; // grabbing a room is input too

        // The hover indicator stays on the pressed or grabbed room, or follows the keyboard, or is under the mouse.
        boolean show = hoverOn && (dragging || keyboardGrab || keyboardCursor);
        if (hoverOn && !show && view.isFullyOpen() && view.cellAt(Gdx.input.getX(), Gdx.input.getY(), cell)) {
            cursorX = cell.x;
            cursorY = cell.y;
            show = true;
        }
        view.setCursor(show ? cursorX : -1, show ? cursorY : -1);
    }

    private boolean startMouse() {
        if (!view.isFullyOpen() || !view.cellAt(Gdx.input.getX(), Gdx.input.getY(), cell)) return false;
        if (view.noRoomAt(cell.x, cell.y)) return false; // an empty cell: nothing to push
        dragX = cursorX = cell.x;
        dragY = cursorY = cell.y;
        rooms.cancelDrag();
        dragStarted = !view.isLockedAt(dragX, dragY) && rooms.startDrag(dragX, dragY);
        dirX = dirY = 0;
        previewing = false;
        view.toPanel(Gdx.input.getX(), Gdx.input.getY(), start);
        dragging = true;
        return true;
    }

    private void dragWithMouse() {
        if (!Gdx.input.isTouched()) {
            finishDrag();
            return;
        }
        view.toPanel(Gdx.input.getX(), Gdx.input.getY(), now);
        float size = view.getCellSize();
        float gy = (now.x - start.x) / size; // cells moved along the columns
        float gx = -(now.y - start.y) / size; // and down the rows (panel y runs up)
        pickDirection(gx, gy);

        if (dirX == 0 && dirY == 0) {
            blocked = false;
            view.clearPull();
            clearPreview();
            return;
        }
        float amount = MathUtils.clamp(dirX != 0 ? gx * dirX : gy * dirY, 0f, 1f);
        blocked = !dragStarted || !rooms.canDragToward(dirX, dirY);
        if (blocked) {
            clearPreview();
            view.setPull(dragX, dragY, dirX, dirY, amount);
        } else {
            view.clearPull();
            rooms.updateDrag(dirX, dirY, amount);
            previewing = true;
            previewX = dirX;
            previewY = dirY;
        }
    }

    private void pickDirection(float gx, float gy) {
        if (dirX != 0 || dirY != 0) {
            float along = dirX != 0 ? gx * dirX : gy * dirY;
            float across = Math.abs(dirX != 0 ? gy : gx);
            if (along > DEAD_ZONE / 2f && across < along + SWITCH_MARGIN) return;
            dirX = dirY = 0;
        }
        if (Math.max(Math.abs(gx), Math.abs(gy)) < DEAD_ZONE) return;
        if (Math.abs(gx) >= Math.abs(gy)) dirX = gx >= 0 ? 1 : -1;
        else dirY = gy >= 0 ? 1 : -1;
    }

    private void clearPreview() {
        if (!previewing) return;
        rooms.updateDrag(previewX, previewY, 0f);
        previewing = false;
    }

    private void finishDrag() {
        dragging = false;
        view.clearPull();
        if (blocked || !dragStarted) {
            if (view.isLockedAt(dragX, dragY)) lockedTried = true;
            view.shakeAt(dragX, dragY, dirX, dirY); // no direction (a plain click) shakes sideways
            Audio.play(Audio.BLOCKED);
            if (dragStarted) rooms.cancelDrag();
        } else {
            rooms.endDrag();
        }
    }

    private void browseKeys(float dt) {
        int dx = axis(DOWN, UP, false), dy = axis(RIGHT, LEFT, false);
        if (dx != 0) dy = 0;
        if (dx != 0 || dy != 0) {
            keyboardCursor = true;
            if (repeat(dx, dy, dt)) {
                if (hoverOn) moveCursor(dx, dy); // the very first press only reveals the cursor where it is
                hoverOn = true;
            }
        } else {
            heldX = heldY = 0;
            if (pressed(GRAB)) grab();
        }
    }

    private void moveCursor(int dx, int dy) {
        cursorX = MathUtils.clamp(cursorX + dx, 0, rooms.getRows() - 1);
        cursorY = MathUtils.clamp(cursorY + dy, 0, rooms.getCols() - 1);
    }

    private void grab() {
        hoverOn = true; // Space or Enter is input
        if (!keyboardCursor) { // the mouse was steering: act on the room under it, or just bring the cursor back
            boolean over = view.isFullyOpen() && view.cellAt(Gdx.input.getX(), Gdx.input.getY(), cell);
            keyboardCursor = true;
            if (!over) return;
            cursorX = cell.x;
            cursorY = cell.y;
        }
        if (view.noRoomAt(cursorX, cursorY)) return;
        if (view.isLockedAt(cursorX, cursorY)) lockedTried = true;
        if (view.isLockedAt(cursorX, cursorY) || !rooms.startDrag(cursorX, cursorY)) {
            view.shakeAt(cursorX, cursorY, 0, 0);
            Audio.play(Audio.BLOCKED);
            return;
        }
        keyboardGrab = true;
        pickX = pickY = 0;
    }

    private void grabbedKeys() {
        keyboardCursor = true;
        int dx = axis(DOWN, UP, true), dy = dx != 0 ? 0 : axis(RIGHT, LEFT, true);
        if (dx != 0 || dy != 0) {
            boolean back = (pickX != 0 || pickY != 0) && dx == -pickX && dy == -pickY; // toward the middle
            if (!back && rooms.canDragToward(dx, dy)) {
                rooms.updateDrag(dx, dy, 1f);
                pickX = dx;
                pickY = dy;
            } else {
                clearKeyboardPreview(); // going back, or an invalid direction, drops the earlier preview
                if (!back) {
                    view.shakeAt(cursorX, cursorY, dx, dy);
                    Audio.play(Audio.BLOCKED);
                }
            }
        }
        if (pressed(GRAB)) endKeyboardGrab(true);
    }

    /** Ends a grab. With confirm, the room moves if a direction is previewed; otherwise nothing moves. */
    private void endKeyboardGrab(boolean confirm) {
        boolean moves = confirm && (pickX != 0 || pickY != 0) && rooms.dragWillMove();
        if (moves) rooms.endDrag();
        else rooms.cancelDrag();
        keyboardGrab = false;
        if (moves) moveCursor(pickX, pickY); // the cursor follows the room, so pressing the same direction again slides it further
        pickX = pickY = 0;
    }

    /** Drops the previewed direction, leaving the room grabbed and back in the middle. */
    private void clearKeyboardPreview() {
        if (pickX == 0 && pickY == 0) return;
        rooms.cancelDrag();
        keyboardGrab = rooms.startDrag(cursorX, cursorY);
        pickX = pickY = 0;
    }

    /** True when a held cursor key should move the cursor this frame: right away, then after a delay, then at a steady rate. */
    private boolean repeat(int dx, int dy, float dt) {
        if (dx != heldX || dy != heldY) {
            heldX = dx;
            heldY = dy;
            repeatTimer = REPEAT_DELAY;
            return true;
        }
        repeatTimer -= dt;
        if (repeatTimer > 0f) return false;
        repeatTimer = REPEAT_RATE;
        return true;
    }

    /** 1 if a key in plus is held (or just pressed, with once), -1 if one in minus is, otherwise 0. On the panel grid y runs right and x runs down. */
    private static int axis(int[] plus, int[] minus, boolean once) {
        return check(plus, once) ? 1 : check(minus, once) ? -1 : 0;
    }

    private static boolean pressed(int[] keys) { return check(keys, true); }

    private static boolean check(int[] keys, boolean once) {
        for (int key : keys) if (once ? Gdx.input.isKeyJustPressed(key) : Gdx.input.isKeyPressed(key)) return true;
        return false;
    }
}
