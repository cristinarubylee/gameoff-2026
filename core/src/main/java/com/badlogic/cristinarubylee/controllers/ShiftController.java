package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.views.ShiftDeviceView;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;

/**
 * Input for the shift panel, mouse only.
 * To cancel, drag back to the middle before letting go
 */
public class ShiftController {
    private static final float DEAD_ZONE = 0.12f; // cells the mouse must move before a direction is picked
    private static final float SWITCH_MARGIN = 0.4f; // cells sideways, beyond the distance along, before the direction changes

    private final RoomController rooms;
    private final ShiftDeviceView view;
    private final GridPoint2 cell = new GridPoint2();
    private final Vector2 start = new Vector2();
    private final Vector2 now = new Vector2();

    private boolean wasOpen;
    private int cursorX, cursorY;
    private boolean hoverOn;

    // Mouse drag. The direction is picked once the mouse leaves the dead zone and then kept (see pickDirection).
    private boolean dragging;
    private boolean dragStarted; // the room accepted rooms.startDrag (locked rooms never do)
    private boolean waitingForSlide; // pressed while another room was still sliding: the drag starts when it has landed, instead of being refused
    private int dragX, dragY; // the room that was pressed
    private int dirX, dirY; // chosen direction in grid steps, 0 0 for none yet
    private boolean blocked; // the chosen direction can't be moved in
    private boolean previewing; // rooms is currently showing a target in (previewX, previewY)
    private int previewX, previewY;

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
        if (open && !wasOpen) hoverOn = false; // nothing shows until the mouse is moved or clicked
        wasOpen = open;

        if (!open) {
            if (dragging && dragStarted) rooms.cancelDrag();
            view.clearPull();
            dragging = waitingForSlide = false;
            view.setCursor(-1, -1);
            return;
        }

        if (Gdx.input.getDeltaX() != 0 || Gdx.input.getDeltaY() != 0 || Gdx.input.justTouched()) hoverOn = true; // moving or clicking the mouse is input

        if (dragging) dragWithMouse();
        else if (Gdx.input.justTouched()) startMouse();

        // The hover indicator stays on the pressed room, or is under the mouse.
        boolean show = hoverOn && dragging;
        if (hoverOn && !show && view.isFullyOpen() && view.cellAt(Gdx.input.getX(), Gdx.input.getY(), cell)) {
            cursorX = cell.x;
            cursorY = cell.y;
            show = true;
        }
        view.setCursor(show ? cursorX : -1, show ? cursorY : -1);
    }

    private void startMouse() {
        if (!view.isFullyOpen() || !view.cellAt(Gdx.input.getX(), Gdx.input.getY(), cell)) return;
        if (view.noRoomAt(cell.x, cell.y)) return; // an empty cell: nothing to push
        dragX = cursorX = cell.x;
        dragY = cursorY = cell.y;
        rooms.cancelDrag();
        boolean locked = view.isLockedAt(dragX, dragY);
        dragStarted = !locked && rooms.startDrag(dragX, dragY);
        waitingForSlide = !dragStarted && !locked && rooms.isAnySliding(); // refused only because a room is still landing: don't count that as invalid
        dirX = dirY = 0;
        previewing = false;
        view.toPanel(Gdx.input.getX(), Gdx.input.getY(), start);
        dragging = true;
    }

    private void dragWithMouse() {
        boolean released = !Gdx.input.isTouched();
        if (waitingForSlide) {
            if (rooms.isAnySliding()) {
                if (released) { // let go before it landed: nothing was tried, so nothing is refused
                    dragging = false;
                    view.clearPull();
                }
                return;
            }
            waitingForSlide = false;
            dragStarted = rooms.startDrag(dragX, dragY);
        }

        // Follow the mouse even on the frame it is let go, so a quick flick counts for where it ended up
        view.toPanel(Gdx.input.getX(), Gdx.input.getY(), now);
        float size = view.getCellSize();
        float gy = (now.x - start.x) / size; // cells moved along the columns
        float gx = -(now.y - start.y) / size; // and down the rows (panel y runs up)
        pickDirection(gx, gy);

        if (dirX == 0 && dirY == 0) {
            blocked = false;
            view.clearPull();
            clearPreview();
        } else {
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
        if (released) finishDrag();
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
}
