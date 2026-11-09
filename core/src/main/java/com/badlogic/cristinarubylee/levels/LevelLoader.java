package com.badlogic.cristinarubylee.levels;

import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.Array;

public final class LevelLoader {
    private static final String DIR = "levels/";

    private LevelLoader() { }

    /** Loads every level in levels/levels.txt, in order. */
    public static Array<LevelData> loadAll() {
        Array<LevelData> levels = new Array<>();
        String index = Gdx.files.internal(DIR + "levels.txt").readString();
        for (String line : index.split("\\r?\\n")) {
            String file = stripComment(line);
            if (file.isEmpty()) continue;
            levels.add(parse(DIR + file, Gdx.files.internal(DIR + file).readString()));
        }
        if (levels.size == 0) throw new IllegalStateException(DIR + "levels.txt lists no levels");
        return levels;
    }

    /** Parses the text of one level file. source is only used in error messages. */
    public static LevelData parse(String source, String text) {
        String name = source;
        int startX = 0, startY = 0;
        boolean reading = false; // true while the lines are room rows
        Array<String[]> rows = new Array<>();
        Array<LevelData.Prop> props = new Array<>();
        Array<Integer> propLines = new Array<>();

        String[] lines = text.split("\\r?\\n");
        for (int n = 0; n < lines.length; n++) {
            String line = stripComment(lines[n]);
            if (line.isEmpty()) continue;
            String[] t = line.split("\\s+");

            if (reading && t[0].length() == 1) { // a room row, every token is one symbol
                rows.add(t);
                continue;
            }
            reading = false;

            switch (t[0]) {
                case "start" -> {
                    need(source, n, t, 3);
                    startX = number(source, n, t[1]);
                    startY = number(source, n, t[2]);
                }
                case "rooms" -> reading = true;
                case "lectern" -> {
                    need(source, n, t, 5);
                    props.add(new LevelData.Prop(t[0], number(source, n, t[1]), number(source, n, t[2]),
                        number(source, n, t[3]), number(source, n, t[4])));
                    propLines.add(n);
                }
                default -> throw error(source, n, "unknown word '" + t[0] + "'");
            }
        }

        if (rows.size == 0) throw error(source, -1, "no rooms");
        int cols = rows.get(0).length;
        Room.RoomType[][] cells = new Room.RoomType[rows.size][cols];
        for (int x = 0; x < rows.size; x++) {
            String[] row = rows.get(x);
            if (row.length != cols) throw error(source, -1, "room row " + (x + 1) + " has " + row.length + " cells, expected " + cols);
            for (int y = 0; y < cols; y++) {
                cells[x][y] = switch (row[y]) {
                    case "." -> null;
                    case "P" -> Room.RoomType.PLAIN;
                    case "L" -> Room.RoomType.UNMOVABLE;
                    default -> throw error(source, -1, "room row " + (x + 1) + ": unknown symbol '" + row[y] + "'");
                };
            }
        }

        if (!hasRoom(cells, startX, startY)) throw error(source, -1, "start " + startX + " " + startY + " is not a room");
        for (int i = 0; i < props.size; i++) {
            LevelData.Prop p = props.get(i);
            int n = propLines.get(i);
            if (!hasRoom(cells, p.roomX, p.roomY)) throw error(source, n, "no room at " + p.roomX + " " + p.roomY);
            if (p.tileX < 0 || p.tileX >= Room.TILES || p.tileY < 0 || p.tileY >= Room.TILES) {
                throw error(source, n, "tile must be 0 to " + (Room.TILES - 1));
            }
        }
        return new LevelData(name, rows.size, cols, cells, startX, startY, props);
    }

    private static boolean hasRoom(Room.RoomType[][] cells, int x, int y) {
        return x >= 0 && x < cells.length && y >= 0 && y < cells[0].length && cells[x][y] != null;
    }

    private static String stripComment(String line) {
        int hash = line.indexOf('#');
        return (hash >= 0 ? line.substring(0, hash) : line).trim();
    }

    private static void need(String source, int line, String[] tokens, int count) {
        if (tokens.length != count) throw error(source, line, "'" + tokens[0] + "' needs " + (count - 1) + " numbers");
    }

    private static int number(String source, int line, String token) {
        try {
            return Integer.parseInt(token);
        } catch (NumberFormatException e) {
            throw error(source, line, "'" + token + "' is not a number");
        }
    }

    private static IllegalArgumentException error(String source, int line, String message) {
        return new IllegalArgumentException(source + (line >= 0 ? " line " + (line + 1) : "") + ": " + message);
    }
}
