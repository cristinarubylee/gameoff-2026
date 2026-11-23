package com.badlogic.cristinarubylee.models;

import com.badlogic.gdx.utils.Array;

public class Inventory {
    // Items will always be unique (no more than one of each type in inventory)
    public enum Item {
        TABLET("A mysterious tablet", "Press SHIFT to view", "ui/icon_tablet.png"),
        KEY_CIRCLE("A circular orb", "It looks like it would fit a circular hole", "ui/icon_key_circle.png");

        public final String name, description, iconPath;

        Item(String name, String description, String iconPath) {
            this.name = name;
            this.description = description;
            this.iconPath = iconPath;
        }
    }

    private final Array<Item> items = new Array<>();

    public void add(Item item) {
        if (!items.contains(item, true)) items.add(item);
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
