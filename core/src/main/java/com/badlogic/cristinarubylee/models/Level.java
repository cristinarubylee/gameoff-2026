package com.badlogic.cristinarubylee.models;

import com.badlogic.gdx.utils.Array;

public class Level {
    private final Array<Room> rooms = new Array<>();
    private final int rows;
    private final int cols;

    public Level(int rows, int cols) {
        this.rows = rows;
        this.cols = cols;
    }

    public int getRows() {
        return rows;
    }

    public int getCols() {
        return cols;
    }

}
