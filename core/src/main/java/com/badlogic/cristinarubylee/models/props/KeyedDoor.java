package com.badlogic.cristinarubylee.models.props;

import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

/**
 * The lock of a keyed door. It has no art: the room draws the door. It is the spot on the keyhole side, the inside of the
 * room that owns the wall, where the right key can be used. The other side of the wall is another room's, so it never gets here.
 */
public class KeyedDoor extends Interactable {
    private static final float DEPTH_TILES = Room.WALL_THICKNESS / Room.TILE_SIZE; // across the wall
    private static final float WIDTH_TILES = 2 * Room.DOOR_HALF_WIDTH / Room.TILE_SIZE; // along the doorway

    private final int wall; // Room.WALL_X or Room.WALL_Y
    private final Key.KeyType key;
    private final Inventory inventory;

    public KeyedDoor(int wall, Key.KeyType key, Inventory inventory) {
        super(0, 0, null, wall == Room.WALL_X ? DEPTH_TILES : WIDTH_TILES, wall == Room.WALL_X ? WIDTH_TILES : DEPTH_TILES);
        this.wall = wall;
        this.key = key;
        this.inventory = inventory;
        setSolid(false);
    }

    // The box covers the wall where the doorway is. The wall along -x runs along y, and the other way round.
    @Override public float getGridX() { return room.getVisX() + (wall == Room.WALL_X ? Room.WALL_THICKNESS / 2f - 0.5f : Room.DOOR_CENTER); }
    @Override public float getGridY() { return room.getVisY() + (wall == Room.WALL_X ? Room.DOOR_CENTER : Room.WALL_THICKNESS / 2f - 0.5f); }
    // The popup stands on the top of the door's art: that is the foot, and the height is 0 as there is no art of its own
    @Override public float getFootWorldX() { return room.getDoorTopX(wall); }
    @Override public float getFootWorldY() { return room.getDoorTopY(wall); }

    @Override
    public String getPrompt() {
        return "";
    }

    @Override
    public void interact() {
        inventory.remove(key.item);
        room.unlock(wall);
        super.interact();
    }

    @Override
    public boolean canInteract() {
        return !room.isUnlocked(wall) && inventory.has(key.item);
    }

    @Override
    public void draw(SpriteBatch batch) { }
}
