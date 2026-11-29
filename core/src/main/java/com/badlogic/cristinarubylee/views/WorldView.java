package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.models.*;
import com.badlogic.cristinarubylee.models.props.Interactable;
import com.badlogic.cristinarubylee.models.props.KeyedDoor;
import com.badlogic.cristinarubylee.models.props.StoryProp;
import com.badlogic.cristinarubylee.models.props.WallStoryProp;
import com.badlogic.cristinarubylee.traits.Collidable;
import com.badlogic.cristinarubylee.traits.Drawable;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.util.Comparator;

public class WorldView {
    private static final Comparator<Drawable> BY_DEPTH =
        (a, b) -> Float.compare(a.getDepth(), b.getDepth());
    private static final float MIN_OPACITY = 0.01f;

    private final Viewport viewport;
    private final Drawable glow; // the light on the floors
    private final Array<Drawable> drawables = new Array<>();

    public WorldView(Viewport viewport, Drawable glow) {
        this.viewport = viewport;
        this.glow = glow;
    }

    public void render(SpriteBatch batch, Array<Room> rooms, Player player){
        drawables.clear();
        for (Room r : rooms){
            r.collectDrawables(drawables); // floor, walls and the room's props
        }
        drawables.add(player);
        drawables.add(glow);
        drawSorted(batch, viewport.getCamera().combined);
    }

    /** Draws just one room and the player, through this projection and without the glow: the ending scene shows the end room alone. */
    public void renderRoom(SpriteBatch batch, Matrix4 projection, Room room, Player player) {
        drawables.clear();
        room.collectDrawables(drawables);
        drawables.add(player);
        drawSorted(batch, projection);
    }

    private void drawSorted(SpriteBatch batch, Matrix4 projection) {
        drawables.sort(BY_DEPTH);
        fixFloorOrder(drawables);

        batch.setProjectionMatrix(projection);
        batch.begin();
        batch.setColor(Color.WHITE);
        for (Drawable d : drawables) {
            float a = d.getOpacity();
            if (a <= MIN_OPACITY) continue;
            batch.setColor(1f, 1f, 1f, a);
            d.draw(batch);
        }
        batch.setColor(Color.WHITE);
        batch.end();
    }

    /** Boxes closer than this in depth are neighbours in the same room; a room further on has its own walls in between. */
    private static final float NEIGHBOUR_DEPTH = 0.9f;
    private static final float EDGE_EPSILON = 1e-4f;
    private static final int MAX_PASSES = 4;

    /** The player and the props on the floor: the things whose footprints decide who is in front. */
    private static boolean onFloor(Drawable d) {
        return (d instanceof Player || d instanceof Interactable) && !(d instanceof WallStoryProp) && !(d instanceof KeyedDoor)
            && !(d instanceof StoryProp s && s.isFlat()); // a flat prop stays under everything
    }

    /** True if box a is wholly behind box b, from the camera: it ends before b begins along x or along y. */
    private static boolean behind(Collidable a, Collidable b) {
        return a.getGridX() + a.getHalfW() <= b.getGridX() - b.getHalfW() + EDGE_EPSILON
            || a.getGridY() + a.getHalfH() <= b.getGridY() - b.getHalfH() + EDGE_EPSILON;
    }
    
    private void fixFloorOrder(Array<Drawable> list) {
        for (int pass = 0; pass < MAX_PASSES; pass++) { // the cap is there for boxes that disagree in a ring
            boolean moved = false;
            for (int i = 0; i < list.size; i++) {
                Drawable first = list.get(i);
                if (!onFloor(first)) continue;
                for (int j = i + 1; j < list.size; j++) {
                    Drawable later = list.get(j);
                    if (!onFloor(later) || later.getDepth() - first.getDepth() >= NEIGHBOUR_DEPTH) continue;
                    if (behind((Collidable) later, (Collidable) first) && !behind((Collidable) first, (Collidable) later)) {
                        list.removeIndex(j);
                        list.insert(i, later);
                        first = later; // the thing now at i
                        moved = true;
                    }
                }
            }
            if (!moved) break;
        }
    }
}
