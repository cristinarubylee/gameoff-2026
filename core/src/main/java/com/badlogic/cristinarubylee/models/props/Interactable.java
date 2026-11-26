package com.badlogic.cristinarubylee.models.props;

import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.traits.Collidable;
import com.badlogic.cristinarubylee.traits.Drawable;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Array;

public abstract class Interactable implements Drawable, Collidable {
    protected Room room; // set by Room.add; a prop is only a prop once it belongs to a room
    protected final float localX, localY;
    protected final Texture tex;
    private final Array<Runnable> triggers = new Array<>();

    // Half extents of the footprint, in grid units. Centered on its tile.
    private final float halfW, halfH;
    // Pixels to draw the sprite lower than its foot point, for art with empty rows under its base. Set by the subclass.
    private final int spriteOffsetPx;
    private final float height;
    private boolean solid = true;

    protected Interactable(float localX, float localY, Texture tex) {
        this(localX, localY, tex, 1f, 1f, 0);
    }

    /** width and height are the footprint in tiles (Room.TILE_SIZE): width along grid x, height along grid y. */
    protected Interactable(float localX, float localY, Texture tex, float width, float height) {
        this(localX, localY, tex, width, height, 0);
    }

    /**
     * spriteOffsetPx moves the sprite down (positive) or up (negative), in sprite pixels. With 0 the bottom edge of
     * the image stands on the foot point, so use it to account for empty rows under the base of the art.
     */
    protected Interactable(float localX, float localY, Texture tex, float width, float height, int spriteOffsetPx) {
        this.localX = localX;
        this.localY = localY;
        this.tex = tex;
        this.halfW = width * Room.TILE_SIZE / 2f;
        this.halfH = height * Room.TILE_SIZE / 2f;
        this.spriteOffsetPx = spriteOffsetPx;
        this.height = tex == null ? 0f : tex.getHeight() / Config.PIXELS_PER_UNIT; // a prop with no art of its own overrides how it is drawn and placed
    }

    /** Called by Room.add. Nothing else should need it. */
    public void setRoom(Room room) { this.room = room; }

    public void setSolid(boolean solid) { this.solid = solid; }

    /** True if a box centered on (x, y) with half extents (hw, hh) is stopped by this item. */
    public boolean blocks(float x, float y, float hw, float hh) {
        return solid && overlaps(x, y, hw, hh);
    }

    // The foot point is the front corner of the footprint, which is centered on its tile.
    private float reachX() { return halfW; }
    private float reachY() { return halfH; }

    @Override public float getGridX() { return room.getVisX() + Room.tileOffset(localX) + reachX() - halfW; }
    @Override public float getGridY() { return room.getVisY() + Room.tileOffset(localY) + reachY() - halfH; }
    @Override public float getHalfW() { return halfW; }
    @Override public float getHalfH() { return halfH; }

    public boolean isSolid() { return solid; }

    /** World position of the point the sprite stands on: bottom-center of its lowest visible pixel (before spriteOffsetPx). */
    public float getFootWorldX() {
        return room.tileDrawX(localX, localY, texture().getWidth()) + texture().getWidth() / Config.PIXELS_PER_UNIT / 2f;
    }

    public float getFootWorldY() {
        return room.tileFootY(localX, localY, reachX(), reachY());
    }

    public void addTrigger(Runnable r) { triggers.add(r); }
    public void interact() { for (Runnable r : triggers) r.run(); }

    @Override
    public void draw(SpriteBatch batch) {
        Texture tex = texture();
        float x = room.tileDrawX(localX, localY, tex.getWidth());
        float y = getFootWorldY() - spriteOffsetPx / Config.PIXELS_PER_UNIT;
        batch.draw(tex, x + room.getLiftX(), y + room.getLiftY(), tex.getWidth() / Config.PIXELS_PER_UNIT, tex.getHeight() / Config.PIXELS_PER_UNIT);
    }

    /** Fades together with the room it sits in. */
    @Override
    public float getOpacity() {
        return room.getFloorOpacity();
    }

    @Override
    public float getDepth() {
        return room.getGridX() + room.getGridY() + 0.5f
            + 0.2f * (Room.tileOffset(localX) + Room.tileOffset(localY));
    }

    /** The picture to draw and stand on the floor. A prop whose look changes (one that has been picked up) overrides this. */
    protected Texture texture() { return tex; }

    /**
     * True if pressing E makes the player play the interact (grab) animation, and the prop acts when it has finished.
     * A prop that only talks says false and acts at once; it can still ask for the animation later (see InteractionController.grab).
     */
    public boolean animatesOnInteract() { return true; }

    /** Height in world units */
    public float getHeight() {
        return height;
    }

    public float getOffset() {
        return spriteOffsetPx / Config.PIXELS_PER_UNIT;
    }

    public abstract String getPrompt();

    public abstract boolean canInteract();
}
