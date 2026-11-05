package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.Level;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.utils.Array;

public class RoomController {
    private final Array<Room> rooms = new Array<>();
    private final int rows;
    private final int cols;
    private final Room[] cells;

    public RoomController(Level level){
        rows = level.getRows();
        cols = level.getCols();
        cells = new Room[rows * cols];
    }

    public boolean inBound (int gridX, int gridY) {
        return gridX >= 0 && gridX < rows && gridY >= 0 && gridY < cols;
    }

    private int index(int gridX, int gridY) {
        return gridY + gridX * rows;
    }
}
