package com.badlogic.cristinarubylee.levels;

import com.badlogic.cristinarubylee.models.props.Key;
import com.badlogic.cristinarubylee.models.props.StoryProp.StoryType;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.utils.Array;

/** Everything that defines one level, as read from a level file. Plain data: nothing here is a live game object. */
public class LevelData {
    public static final int N = 0, E = 1, S = 2, W = 3;

    public static class RoomDef {
        public final Room.RoomType type;
        public final Room.WallState wallX, wallY;
        public final Key.KeyType keyX, keyY; // the key a keyed door takes, null for any other wall
        private final boolean[] connectors;

        public RoomDef(Room.RoomType type, Room.WallState wallX, Room.WallState wallY, Key.KeyType keyX, Key.KeyType keyY, boolean[] connectors) {
            this.type = type;
            this.wallX = wallX;
            this.wallY = wallY;
            this.keyX = keyX;
            this.keyY = keyY;
            this.connectors = connectors.clone();
        }

        public boolean hasConnector(int dir) { return connectors[dir]; }

        public boolean[] getConnectors() { return connectors.clone(); }

        public int connectorCount() {
            int n = 0;
            for (boolean a : connectors) if (a) n++;
            return n;
        }
    }

    /** A prop to place: its type, the room it goes in, and the tile of that room. A key also says which shape it is, and a story prop which kind (see StoryType). */
    public static class Prop {
        public final String type;
        public final Key.KeyType key;
        public final StoryType story; // story props: which kind, null for any other
        public final int roomX, roomY;
        public final float tileX, tileY;

        public Prop(String type, Key.KeyType key, StoryType story, int roomX, int roomY, float tileX, float tileY) {
            this.type = type;
            this.key = key;
            this.story = story;
            this.roomX = roomX;
            this.roomY = roomY;
            this.tileX = tileX;
            this.tileY = tileY;
        }
    }

    public final int rows, cols;
    /** The room at each cell, indexed [gridX][gridY]. Null means no room there. */
    public final RoomDef[][] cells;
    public final int startX, startY;
    public final int endX, endY;
    public final Array<Prop> props;

    public LevelData(int rows, int cols, RoomDef[][] cells, int startX, int startY, int endX, int endY, Array<Prop> props) {
        this.rows = rows;
        this.cols = cols;
        this.cells = cells;
        this.startX = startX;
        this.startY = startY;
        this.endX = endX;
        this.endY = endY;
        this.props = props;
    }
}
