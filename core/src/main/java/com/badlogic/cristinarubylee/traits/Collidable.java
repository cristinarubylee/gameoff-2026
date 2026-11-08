package com.badlogic.cristinarubylee.traits;

/**
 * The one form of collision in the game: an axis-aligned box on the floor, in grid units,
 * given by its center and half extents. On screen it shows up as an isometric diamond.
 * Players, items and anything else that takes up floor space describe themselves this way.
 */
public interface Collidable {
    float getGridX();
    float getGridY();
    float getHalfW();
    float getHalfH();

    /** True if a box centered on (x, y) with half extents (hw, hh) overlaps this one. */
    default boolean overlaps(float x, float y, float hw, float hh) {
        return Math.abs(x - getGridX()) < getHalfW() + hw
            && Math.abs(y - getGridY()) < getHalfH() + hh;
    }

    /** Distance from (x, y) to the edge of this box, 0 if inside. */
    default float distanceTo(float x, float y) {
        float dx = Math.max(0f, Math.abs(x - getGridX()) - getHalfW());
        float dy = Math.max(0f, Math.abs(y - getGridY()) - getHalfH());
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
