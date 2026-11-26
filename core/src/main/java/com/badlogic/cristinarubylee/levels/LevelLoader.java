package com.badlogic.cristinarubylee.levels;

import com.badlogic.cristinarubylee.models.props.Key;
import com.badlogic.cristinarubylee.models.props.StoryProp.StoryType;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ObjectMap;
import com.badlogic.gdx.utils.SerializationException;

import java.util.Arrays;

public final class LevelLoader {
    private static final String DIR = "levels/";

    private LevelLoader() { }

    /** Loads every level in levels/levels.txt, in order. */
    public static Array<LevelData> loadAll(ObjectMap<String, StoryType> stories) {
        Array<LevelData> levels = new Array<>();
        String index = Gdx.files.internal(DIR + "levels.txt").readString();
        for (String line : index.split("\\r?\\n")) {
            String file = stripComment(line);
            if (file.isEmpty()) continue;
            levels.add(parse(DIR + file, Gdx.files.internal(DIR + file).readString(), stories));
        }
        if (levels.size == 0) throw new IllegalStateException(DIR + "levels.txt lists no levels");
        return levels;
    }

    private record Placed(int x, int y, LevelData.RoomDef def) { }

    /** Parses the text of one level file. source is only used in error messages. */
    public static LevelData parse(String source, String text, ObjectMap<String, StoryType> stories) {
        JsonValue root;
        try {
            root = new JsonReader().parse(text);
        } catch (SerializationException e) {
            throw error(source, "not valid JSON (" + e.getMessage().trim() + ")");
        }
        if (root == null || !root.isObject()) throw error(source, "the file must hold one JSON object");

        JsonValue roomList = root.get("rooms");
        if (roomList == null || !roomList.isArray() || roomList.size == 0) throw error(source, "'rooms' must be a list with at least one room");

        int[] size = pair(source, "the level", root, "size");
        int rows = size[0], cols = size[1];
        if (rows < 1 || cols < 1) throw error(source, "'size' must be at least 1 by 1");

        Array<Placed> placed = new Array<>();
        for (JsonValue r = roomList.child; r != null; r = r.next) {
            if (!r.isObject()) throw error(source, "every entry of 'rooms' must be an object");
            int[] at = pair(source, "a room", r, "at");
            String where = "room " + at[0] + " " + at[1];
            if (r.has("arms")) throw error(source, where + ": 'arms' is now called 'connectors'");
            if (at[0] < 0 || at[1] < 0) throw error(source, where + ": 'at' cannot be negative");
            if (at[0] >= rows || at[1] >= cols) throw error(source, where + " is outside the " + rows + " by " + cols + " grid");

            Room.RoomType type = roomType(source, where, r.getString("type", "default"));
            Room.WallState wallX = wall(source, where, "wallX", r.getString("wallX", "doorway"));
            Room.WallState wallY = wall(source, where, "wallY", r.getString("wallY", "doorway"));
            Key.KeyType keyX = doorKey(source, where, "wallXKey", wallX, r.getString("wallXKey", ""));
            Key.KeyType keyY = doorKey(source, where, "wallYKey", wallY, r.getString("wallYKey", ""));
            boolean[] connectors = connectors(source, where, r.getString("connectors", ""));

            placed.add(new Placed(at[0], at[1], new LevelData.RoomDef(type, wallX, wallY, keyX, keyY, connectors)));
        }

        LevelData.RoomDef[][] cells = new LevelData.RoomDef[rows][cols];
        int startX = -1, startY = -1, endX = -1, endY = -1;
        int starts = 0, ends = 0;
        for (Placed p : placed) {
            String where = "room " + p.x() + " " + p.y();
            if (cells[p.x()][p.y()] != null) throw error(source, where + " is listed twice");
            cells[p.x()][p.y()] = p.def();

            Room.RoomType type = p.def().type;
            if (type == Room.RoomType.START || type == Room.RoomType.UNMOVABLE_START) {
                starts++;
                startX = p.x();
                startY = p.y();
            } else if (type == Room.RoomType.END || type == Room.RoomType.UNMOVABLE_END) {
                ends++;
                endX = p.x();
                endY = p.y();
            }
            boolean hub = type == Room.RoomType.START || type == Room.RoomType.UNMOVABLE_START || type == Room.RoomType.END || type == Room.RoomType.UNMOVABLE_END;
            if (hub && p.def().connectorCount() == 0) {
                throw error(source, where + ": a " + type.name().toLowerCase() + " room needs at least one connector");
            }
        }
        if (starts != 1) throw error(source, "needs exactly one room of type 'start', found " + starts);
        if (ends != 1) throw error(source, "needs exactly one room of type 'end', found " + ends);

        Array<LevelData.Prop> props = new Array<>();
        JsonValue propList = root.get("props");
        if (propList != null) {
            if (!propList.isArray()) throw error(source, "'props' must be a list");
            for (JsonValue p = propList.child; p != null; p = p.next) {
                if (!p.isObject()) throw error(source, "every entry of 'props' must be an object");
                String type = p.getString("type", "");
                if (type.isEmpty()) throw error(source, "a prop has no 'type'");
                if (type.equals("lectern")) throw error(source, "lecterns are not props: start and end rooms get theirs automatically");
                if (!type.equals("key") && !type.equals("rotator") && !type.equals("story")) throw error(source, "unknown prop type '" + type + "' (use key, rotator or story)");
                String where = "prop '" + type + "'";
                StoryType story = type.equals("story") ? storyType(source, where, p.getString("story", ""), stories) : null;
                boolean onWall = story != null && story.wall() != 0; // it says which wall itself, so there is no tile
                int[] room = pair(source, where, p, "room");
                if (onWall && p.has("tile")) throw error(source, where + ": a story on a wall has no 'tile'");
                float[] tile = onWall ? new float[2] : story != null ? floatPair(source, where, p, "tile") : toFloats(pair(source, where, p, "tile")); // only a story prop can sit between tiles
                if (!hasRoom(cells, room[0], room[1])) throw error(source, where + ": no room at " + room[0] + " " + room[1]);
                if (tile[0] < 0 || tile[0] >= Room.TILES || tile[1] < 0 || tile[1] >= Room.TILES) {
                    throw error(source, where + ": 'tile' values must be 0 to " + (Room.TILES - 1));
                }
                Key.KeyType key = type.equals("key") ? keyType(source, where, "key", p.getString("key", "")) : null;
                props.add(new LevelData.Prop(type, key, story, room[0], room[1], tile[0], tile[1]));
            }
        }

        for (Placed p : placed) { // a level with a door and no key for it could not be finished
            for (Key.KeyType k : new Key.KeyType[]{p.def().keyX, p.def().keyY}) {
                if (k != null && !hasKey(props, k)) throw error(source, "room " + p.x() + " " + p.y() + " has a " + k.shape + " door, but there is no " + k.shape + " key");
            }
        }

        return new LevelData(rows, cols, cells, startX, startY, endX, endY, props);
    }

    private static int[] pair(String source, String where, JsonValue parent, String key) {
        JsonValue v = parent.get(key);
        if (v == null || !v.isArray() || v.size != 2 || !v.get(0).isLong() || !v.get(1).isLong()) {
            throw error(source, where + ": '" + key + "' must be two whole numbers, like [2, 3]");
        }
        return new int[]{v.getInt(0), v.getInt(1)};
    }

    private static float[] floatPair(String source, String where, JsonValue parent, String key) {
        JsonValue v = parent.get(key);
        if (v == null || !v.isArray() || v.size != 2 || !v.get(0).isNumber() || !v.get(1).isNumber()) {
            throw error(source, where + ": '" + key + "' must be two numbers, like [2, 3] or [1.5, 3]");
        }
        return new float[]{v.getFloat(0), v.getFloat(1)};
    }

    private static float[] toFloats(int[] a) { return new float[]{a[0], a[1]}; }

    private static Room.RoomType roomType(String source, String where, String s) {
        return switch (s.toLowerCase()) {
            case "default" -> Room.RoomType.DEFAULT;
            case "unmovable" -> Room.RoomType.UNMOVABLE;
            case "unmovable_start" -> Room.RoomType.UNMOVABLE_START;
            case "unmovable_end" -> Room.RoomType.UNMOVABLE_END;
            case "start" -> Room.RoomType.START;
            case "end" -> Room.RoomType.END;
            default -> throw error(source, where + ": unknown type '" + s + "' (use default, unmovable, start, end, unmovable_start or unmovable_end)");
        };
    }

    private static Room.WallState wall(String source, String where, String key, String s) {
        return switch (s.toLowerCase()) {
            case "none" -> Room.WallState.NONE;
            case "doorway" -> Room.WallState.DOORWAY;
            case "gate" -> Room.WallState.GATE;
            case "keyed_door" -> Room.WallState.KEYED_DOOR;
            default -> throw error(source, where + ": unknown " + key + " '" + s + "' (use none, doorway, gate or keyed_door)");
        };
    }

    /** The key a keyed door takes: every keyed door must say which, and no other wall may. */
    private static Key.KeyType doorKey(String source, String where, String key, Room.WallState wall, String s) {
        if (wall == Room.WallState.KEYED_DOOR) return keyType(source, where, key, s);
        if (!s.isEmpty()) throw error(source, where + ": '" + key + "' only goes with a keyed_door");
        return null;
    }

    private static Key.KeyType keyType(String source, String where, String key, String s) {
        for (Key.KeyType k : Key.KeyType.values()) if (k.shape.equals(s.toLowerCase())) return k;
        throw error(source, where + ": unknown " + key + " '" + s + "' (use " + Arrays.toString(Key.KeyType.values()).toLowerCase() + ")");
    }

    private static StoryType storyType(String source, String where, String s, ObjectMap<String, StoryType> stories) {
        StoryType t = stories.get(s);
        if (t == null) throw error(source, where + ": unknown story '" + s + "' (use " + stories.keys().toArray() + ")");
        return t;
    }

    private static boolean hasKey(Array<LevelData.Prop> props, Key.KeyType key) {
        for (LevelData.Prop p : props) if (p.key == key) return true;
        return false;
    }

    private static boolean[] connectors(String source, String where, String s) {
        boolean[] connectors = new boolean[4];
        for (char c : s.toLowerCase().toCharArray()) {
            int dir = switch (c) {
                case 'n' -> LevelData.N;
                case 'e' -> LevelData.E;
                case 's' -> LevelData.S;
                case 'w' -> LevelData.W;
                default -> throw error(source, where + ": 'connectors' can only hold the letters n, e, s and w, not '" + c + "'");
            };
            if (connectors[dir]) throw error(source, where + ": connector '" + c + "' is listed twice");
            connectors[dir] = true;
        }
        return connectors;
    }

    private static boolean hasRoom(LevelData.RoomDef[][] cells, int x, int y) {
        return x >= 0 && x < cells.length && y >= 0 && y < cells[0].length && cells[x][y] != null;
    }

    private static String stripComment(String line) {
        int hash = line.indexOf('#');
        return (hash >= 0 ? line.substring(0, hash) : line).trim();
    }

    private static IllegalArgumentException error(String source, String message) {
        return new IllegalArgumentException(source + ": " + message);
    }
}
