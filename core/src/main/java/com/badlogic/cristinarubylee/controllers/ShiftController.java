package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.views.ShiftDeviceView;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;

/**
 * Input for the shift panel, by mouse or keyboard.
 * Mouse: press a room, drag toward an empty cell, let go.
 * Keyboard: arrows move the cursor, Enter grabs the room, arrows pick a direction, Enter confirms, Escape cancels.
 */
public class ShiftController {
    private enum Mode { NONE, MOUSE, KEYBOARD }

    private final RoomController rooms;
    private final ShiftDeviceView view;

    private final GridPoint2 cell = new GridPoint2();
    private final Vector2 start = new Vector2();
    private final Vector2 now = new Vector2();
    private Mode mode = Mode.NONE;
    private boolean wasOpen;
    private int cursorX, cursorY;

    public ShiftController(RoomController rooms, ShiftDeviceView view) {
        this.rooms = rooms;
        this.view = view;
    }

    public void update() {
        boolean open = view.isOpen();
        if (open && !wasOpen) {
            cursorX = MathUtils.clamp(Math.round(rooms.getFocusX()), 0, rooms.getRows() - 1);
            cursorY = MathUtils.clamp(Math.round(rooms.getFocusY()), 0, rooms.getCols() - 1);
        }
        wasOpen = open;

        if (!open) {
            if (mode != Mode.NONE) {
                rooms.cancelDrag();
                mode = Mode.NONE;
            }
            view.setCursor(-1, -1);
            return;
        }

        if (mode == Mode.MOUSE) {
            if (Gdx.input.isTouched()) {
                dragWithMouse();
            } else {
                rooms.endDrag();
                mode = Mode.NONE;
            }
        } else if (!(Gdx.input.justTouched() && startMouse())) {
            if (mode == Mode.KEYBOARD) {
                grabbedKeys();
            } else {
                browseKeys();
            }
        }
        view.setCursor(cursorX, cursorY);
    }

    private boolean startMouse() {
        if (!view.isFullyOpen() || !view.cellAt(Gdx.input.getX(), Gdx.input.getY(), cell)) return false;
        rooms.cancelDrag();
        mode = Mode.NONE;
        if (!rooms.startDrag(cell.x, cell.y)) return false;
        cursorX = cell.x;
        cursorY = cell.y;
        view.toPanel(Gdx.input.getX(), Gdx.input.getY(), start);
        mode = Mode.MOUSE;
        return true;
    }

    private void dragWithMouse() {
        view.toPanel(Gdx.input.getX(), Gdx.input.getY(), now);
        float size = view.getCellSize();

        // On the panel grid y runs right and grid x runs down
        float dgy = (now.x - start.x) / size;
        float dgx = -(now.y - start.y) / size;

        if (Math.abs(dgx) >= Math.abs(dgy)) {
            rooms.updateDrag(dgx >= 0 ? 1 : -1, 0, Math.abs(dgx));
        } else {
            rooms.updateDrag(0, dgy >= 0 ? 1 : -1, Math.abs(dgy));
        }
    }

    private void browseKeys() {
        int dx = arrowX(), dy = arrowY();
        if (dx != 0 || dy != 0) {
            cursorX = MathUtils.clamp(cursorX + dx, 0, rooms.getRows() - 1);
            cursorY = MathUtils.clamp(cursorY + dy, 0, rooms.getCols() - 1);
        } else if (confirmPressed()) {
            if (rooms.startDrag(cursorX, cursorY)) mode = Mode.KEYBOARD;
        } else if ((Gdx.input.getDeltaX() != 0 || Gdx.input.getDeltaY() != 0)
            && view.cellAt(Gdx.input.getX(), Gdx.input.getY(), cell)) {
            cursorX = cell.x;
            cursorY = cell.y;
        }
    }

    private void grabbedKeys() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) {
            rooms.cancelDrag();
            mode = Mode.NONE;
        } else if (confirmPressed()) {
            rooms.endDrag();
            mode = Mode.NONE;
        } else {
            int dx = arrowX(), dy = arrowY();
            if (rooms.canDragToward(dx, dy)) rooms.updateDrag(dx, dy, 1f);
        }
    }

    // On the panel grid y runs right and grid x runs down
    private int arrowX() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.UP)) return -1;
        if (Gdx.input.isKeyJustPressed(Input.Keys.DOWN)) return 1;
        return 0;
    }

    private int arrowY() {
        if (Gdx.input.isKeyJustPressed(Input.Keys.LEFT)) return -1;
        if (Gdx.input.isKeyJustPressed(Input.Keys.RIGHT)) return 1;
        return 0;
    }

    private boolean confirmPressed() {
        return Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE);
    }
}
