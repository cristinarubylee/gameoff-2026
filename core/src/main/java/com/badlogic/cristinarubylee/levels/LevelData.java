package com.badlogic.cristinarubylee.levels;

import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.utils.Array;

/** Everything that defines one level, as read from a level file. Plain data: nothing here is a live game object. */
public class LevelData {
    /** A prop to place: its type, the room it goes in, and the tile of that room. */
    public static class Prop {
        public final String type;
        public final int roomX, roomY;
        public final int tileX, tileY;

        public Prop(String type, int roomX, int roomY, int tileX, int tileY) {
            this.type = type;
            this.roomX = roomX;
            this.roomY = roomY;
            this.tileX = tileX;
            this.tileY = tileY;
        }
    }

    public final int rows, cols;
    /** The room type at each cell, indexed [gridX][gridY]. Null means no room there. */
    public final Room.RoomType[][] cells;
    /** The grid cell the player starts in. */
    public final int startX, startY;
    public final Array<Prop> props;

    public LevelData(String name, int rows, int cols, Room.RoomType[][] cells, int startX, int startY, Array<Prop> props) {
        this.rows = rows;
        this.cols = cols;
        this.cells = cells;
        this.startX = startX;
        this.startY = startY;
        this.props = props;
    }
}
