package com.badlogic.cristinarubylee.levels;

import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.models.props.StoryProp.StoryType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.ObjectMap;
import com.badlogic.gdx.utils.SerializationException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class StoryLoader {
    private static final String FILE = "story/props.json";
    private static final String ART_DIR = "room/props/";

    private StoryLoader() { }

    /** Loads every kind of story prop, by name. */
    public static ObjectMap<String, StoryType> loadAll() {
        JsonValue root;
        try {
            root = new JsonReader().parse(Gdx.files.internal(FILE).readString());
        } catch (SerializationException e) {
            throw error("not valid JSON (" + e.getMessage().trim() + ")");
        }
        if (root == null || !root.isObject()) throw error("the file must hold one JSON object");

        ObjectMap<String, StoryType> types = new ObjectMap<>();
        for (JsonValue t = root.child; t != null; t = t.next) {
            String where = "story '" + t.name + "'";
            String side = t.getString("wall", "");
            int wall = side.isEmpty() ? 0 : side.equals("x") ? Room.WALL_X : side.equals("y") ? Room.WALL_Y : -1;
            if (wall < 0) throw error(where + ": 'wall' must be \"x\" or \"y\"");
            float width = 0f, height = 0f;
            if (wall != 0) {
                if (t.has("footprint")) throw error(where + ": a prop on a wall has no 'footprint', it is as wide as its picture");
            } else {
                JsonValue size = t.get("footprint");
                if (size == null || !size.isArray() || size.size != 2 || !size.get(0).isNumber() || !size.get(1).isNumber()) {
                    throw error(where + ": 'footprint' must be two numbers, like [0.3, 0.3]");
                }
                width = size.getFloat(0);
                height = size.getFloat(1);
                if (width <= 0f || height <= 0f) throw error(where + ": 'footprint' must be more than 0 (in tiles; more than 1 is wider than a tile)");
            }
            boolean solid = t.getBoolean("solid", false);
            boolean flat = t.getBoolean("flat", false);
            if (flat && wall != 0) throw error(where + ": a prop on a wall is not 'flat' (that is for a prop on the floor)");
            if (wall != 0 && solid) throw error(where + ": a prop on a wall can't be solid");
            Inventory.Item gives = t.has("gives") ? item(where, t.getString("gives")) : null;
            if ((gives != null) != t.has("after")) throw error(where + ": 'gives' and 'after' go together");
            StoryType.Phase before = phase(where + " 'before'", t.get("before"));
            StoryType.Phase after = gives == null ? null : phase(where + " 'after'", t.get("after"));
            types.put(t.name, new StoryType(t.getInt("offset", 0), width, height, solid, flat, wall, gives, before, after));
        }
        return types;
    }

    private static StoryType.Phase phase(String where, JsonValue p) {
        if (p == null || !p.isObject()) throw error(where + " is missing");
        String art = ART_DIR + p.getString("art", "") + ".png";
        if (!Gdx.files.internal(art).exists()) throw error(where + ": there is no picture " + art);
        StoryType.Cycle cycle;
        try {
            cycle = StoryType.Cycle.valueOf(p.getString("cycle", "stay_last").toUpperCase());
        } catch (IllegalArgumentException e) {
            throw error(where + ": unknown cycle '" + p.getString("cycle") + "' (use " + Arrays.toString(StoryType.Cycle.values()).toLowerCase() + ")");
        }
        JsonValue text = p.get("text");
        if (text == null || !text.isArray() || text.size == 0) throw error(where + ": 'text' must be a list of readings, each a list of strings");
        List<List<String>> readings = new ArrayList<>();
        for (JsonValue r = text.child; r != null; r = r.next) {
            if (!r.isArray() || r.size == 0) throw error(where + ": every reading in 'text' must be a list of strings");
            readings.add(Arrays.asList(r.asStringArray()));
        }
        return new StoryType.Phase(art, cycle, readings);
    }

    private static Inventory.Item item(String where, String name) {
        try {
            return Inventory.Item.valueOf(name.toUpperCase());
        } catch (IllegalArgumentException e) {
            throw error(where + ": unknown item '" + name + "'");
        }
    }

    private static IllegalArgumentException error(String message) {
        return new IllegalArgumentException(FILE + ": " + message);
    }
}
