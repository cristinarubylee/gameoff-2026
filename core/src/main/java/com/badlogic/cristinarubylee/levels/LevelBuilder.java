package com.badlogic.cristinarubylee.levels;

import com.badlogic.cristinarubylee.controllers.InteractionController;
import com.badlogic.cristinarubylee.controllers.RoomController;
import com.badlogic.cristinarubylee.controllers.SpeechController;
import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.models.props.*;
import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.RoomArt;
import com.badlogic.cristinarubylee.util.Spritesheet;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.utils.Array;

import java.util.HashMap;

/** Turns a LevelData into the things that are played: the player, the rooms with their lecterns and doors, and then the props. */
public class LevelBuilder {
    private static final int DEATH_FRAMES = 8; // columns in player/death.png (5 rows, one per facing, like the walk sheet)

    private final Array<Room> rooms = new Array<>();
    private Lectern startLectern, endLectern;

    public LevelBuilder(LevelData level, Inventory inventory) {
        Texture[][] walls = new Texture[][]{{tex("room/walls_0_0.png"), tex("room/walls_0_1.png")}, {tex("room/walls_1_0.png"), tex("room/walls_1_1.png")}};
        Spritesheet leftGate = new Spritesheet(tex("room/left_gate.png"), 1, 55, 0f);
        Spritesheet rightGate = new Spritesheet(tex("room/right_gate.png"), 1, 55, 0f);
        Spritesheet[] doorLeft = new Spritesheet[Key.KeyType.values().length], doorRight = new Spritesheet[doorLeft.length];
        for (Key.KeyType k : Key.KeyType.values()) {
            doorLeft[k.ordinal()] = new Spritesheet(tex("room/left_" + k.shape + "_door.png"), 1, Room.DOOR_FRAMES, 0f);
            doorRight[k.ordinal()] = new Spritesheet(tex("room/right_" + k.shape + "_door.png"), 1, Room.DOOR_FRAMES, 0f);
        }
        RoomArt art = new RoomArt(tex("room/floor.png"), walls, leftGate, rightGate, doorLeft, doorRight);
        Texture lectern = tex("room/props/lectern.png");
        Spritesheet tablet = new Spritesheet(tex("room/props/tablet.png"), 1, 16, 0.15f);
        Texture runes = tex("room/props/lectern_runes.png");

        for (int r = 0; r < level.rows; r++) {
            for (int c = 0; c < level.cols; c++) {
                LevelData.RoomDef def = level.cells[r][c];
                if (def == null) continue;

                Room room = new Room(r, c, art, def.type, def.wallX, def.wallY, def.keyX, def.keyY, def.getConnectors());
                if (def.wallX == Room.WallState.KEYED_DOOR) room.add(new KeyedDoor(Room.WALL_X, def.keyX, inventory));
                if (def.wallY == Room.WallState.KEYED_DOOR) room.add(new KeyedDoor(Room.WALL_Y, def.keyY, inventory));

                switch (def.type) {
                    case START, UNMOVABLE_START -> {
                        startLectern = new Lectern(2, 2, lectern, tablet, runes, Lectern.LecternState.HOLDING);
                        room.add(startLectern);
                    }
                    case END, UNMOVABLE_END -> {
                        endLectern = new Lectern(2, 2, lectern, tablet, runes, Lectern.LecternState.DORMANT);
                        room.add(endLectern);
                    }
                    default -> { }
                }
                rooms.add(room);
            }
        }
    }

    /** The player, standing in the level's start corner. */
    public static Player player(LevelData level) {
        HashMap<String, Spritesheet> sheets = new HashMap<>();
        sheets.put("walking", new Spritesheet(tex("player/walk.png"), 5, 4, 0.15f));
        sheets.put("idle", new Spritesheet(tex("player/idle.png"), 5, 4, 0.3f));
        sheets.put("interact", new Spritesheet(tex("player/interact.png"), 5, 4, 0.25f));
        sheets.put("death", new Spritesheet(tex("player/death.png"), 5, 21, 0.15f));
        return new Player(level.startX - 0.25f, level.startY - 0.25f, sheets);
    }

    /** Puts the level's keys, rotators and story props into their rooms. Separate from the rooms, because the props need the controllers, which need the rooms. */
    public void addProps(LevelData level, RoomController roomController, Inventory inventory, SpeechController speech, InteractionController interaction) {
        for (LevelData.Prop p : level.props) {
            Room room = roomController.get(p.roomX, p.roomY);
            if (p.type.equals("key")) room.add(new Key((int) p.tileX, (int) p.tileY, tex("room/props/key_" + p.key.shape + ".png"), p.key, inventory));
            else if (p.type.equals("rotator")) room.add(new Rotator((int) p.tileX, (int) p.tileY, new Spritesheet(tex("room/props/rotator.png"), 1, 4, 0f)));
            else if (p.type.equals("story")) room.add(p.story.wall() == 0 ? new StoryProp(p.tileX, p.tileY, p.story, speech, inventory, interaction::grab)
                : new WallStoryProp(p.story, speech, inventory, interaction::grab));
        }
    }

    public Array<Room> getRooms() {
        return rooms;
    }

    public Lectern getStartLectern() {
        return startLectern;
    }

    public Lectern getEndLectern() {
        return endLectern;
    }

    private static Texture tex(String path) {
        return Assets.texture(path);
    }
}
