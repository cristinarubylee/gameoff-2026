package com.badlogic.cristinarubylee.models;

import com.badlogic.gdx.utils.Array;

public class Inventory {
    private static final String NOTES_NAME = "Bottled notes", NOTES_TIP = "Messages from someone who was here.\nPress N to read them", NOTES_ICON = "ui/icon_notes.png";

    // Items will always be unique (no more than one of each type in inventory)
    public enum Item {
        TABLET("A mysterious tablet", "Press SHIFT to view", "ui/icon_tablet.png", false),

        KEY_CIRCLE("Circle key", "Opens a circle door", "ui/icon_key_circle.png", false),
        KEY_SQUARE("Square key", "Opens a square door", "ui/icon_key_square.png", false),
        KEY_DIAMOND("Diamond key", "Opens a diamond door", "ui/icon_key_diamond.png", false),
        KEY_TRIANGLE("Triangle key", "Opens a triangle door", "ui/icon_key_triangle.png", false),
        TEMPLE_PIECE("Stone fragment", "It's carved with the message: \n\"Take care Karya.\"", "ui/icon_stone_piece.png", true),

        // The bottled notes are found one by one, but the bar shows them as one slot (see InventoryView) and NotesView reads them
        NOTE_1(NOTES_NAME, NOTES_TIP, NOTES_ICON, true),
        NOTE_2(NOTES_NAME, NOTES_TIP, NOTES_ICON, true),
        NOTE_3(NOTES_NAME, NOTES_TIP, NOTES_ICON, true),
        NOTE_4(NOTES_NAME, NOTES_TIP, NOTES_ICON, true),
        NOTE_5(NOTES_NAME, NOTES_TIP, NOTES_ICON, true);

        public static final int NOTE_COUNT = 5;

        public final String name, description, iconPath;
        public final boolean keep; // goes with the player into the next level (the others stay in the level they are found in)

        Item(String name, String description, String iconPath, boolean keep) {
            this.name = name;
            this.description = description;
            this.iconPath = iconPath;
            this.keep = keep;
        }

        public static Item note(int index) { return values()[NOTE_1.ordinal() + index]; }

        public boolean isNote() { return ordinal() >= NOTE_1.ordinal() && ordinal() < NOTE_1.ordinal() + NOTE_COUNT; }
    }

    private final Array<Item> items = new Array<>();

    public Inventory() {}

    /** A copy, so a level can change it without changing the one it started from. */
    public Inventory(Inventory other) {
        items.addAll(other.items);
    }

    public void add(Item item) {
        if (!items.contains(item, true)) items.add(item);
    }

    /** What goes with the player into the next level. */
    public Inventory kept() {
        Inventory kept = new Inventory();
        for (Item item : items) if (item.keep) kept.add(item);
        return kept;
    }

    public void remove(Item item) {
        items.removeValue(item, true);
    }

    public boolean has(Item item) {
        return items.contains(item, true);
    }

    public boolean hasNote(int index) {
        return has(Item.note(index));
    }

    public int noteCount() {
        int n = 0;
        for (int i = 0; i < Item.NOTE_COUNT; i++) if (hasNote(i)) n++;
        return n;
    }

    public Array<Item> getItems() {
        return items;
    }
}
