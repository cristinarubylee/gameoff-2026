package com.badlogic.cristinarubylee.models.props;

import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

/** A key lying on the floor. Picking it up puts it in the inventory and it disappears. */
public class Key extends Interactable {
    /** The shapes a key and its door come in. A door takes the key of its own shape, and uses it up. */
    public enum KeyType {
        CIRCLE(Inventory.Item.KEY_CIRCLE),
        SQUARE(Inventory.Item.KEY_SQUARE),
        DIAMOND(Inventory.Item.KEY_DIAMOND),
        TRIANGLE(Inventory.Item.KEY_TRIANGLE);

        public final Inventory.Item item;
        public final String shape; // as written in level files and in the art's file names

        KeyType(Inventory.Item item) {
            this.item = item;
            this.shape = name().toLowerCase();
        }
    }

    private static final float FOOTPRINT_TILES = 0.3f;

    private final KeyType type;
    private final Inventory inventory;
    private boolean taken;

    public Key(int localX, int localY, Texture tex, KeyType type, Inventory inventory) {
        super(localX, localY, tex, FOOTPRINT_TILES, FOOTPRINT_TILES);
        this.type = type;
        this.inventory = inventory;
        setSolid(false);
    }

    @Override
    public String getPrompt() {
        return "";
    }

    @Override
    public void interact() {
        taken = true;
        inventory.add(type.item);
        super.interact();
    }

    /** Not while the player already has one of this shape: the inventory holds one of each, so a second would be lost. */
    @Override
    public boolean canInteract() {
        return !taken && !inventory.has(type.item);
    }

    @Override
    public void draw(SpriteBatch batch) {
        if (!taken) super.draw(batch);
    }
}
