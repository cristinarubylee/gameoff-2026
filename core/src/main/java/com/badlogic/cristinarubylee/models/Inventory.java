package com.badlogic.cristinarubylee.models;

import com.badlogic.gdx.utils.Array;

public class Inventory {
    // Items will always be unique (no more than one of each type in inventory)
    public enum Item {
        TABLET("A mysterious tablet", "Press SHIFT to view", "ui/icon_tablet.png", false),
        KEY_CIRCLE("A circle key", "Opens a circle door", "ui/icon_key_circle.png", false),
        TEMPLE_PIECE("A piece of stone", "There's a message carved into it: \n\"Take care Karya.\"", "ui/icon_stone_piece.png", true);

        public final String name, description, iconPath;
        public final boolean keep; // goes with the player into the next level (the others stay in the level they are found in)

        Item(String name, String description, String iconPath, boolean keep) {
            this.name = name;
            this.description = description;
            this.iconPath = iconPath;
            this.keep = keep;
        }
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

    public Array<Item> getItems() {
        return items;
    }
}
