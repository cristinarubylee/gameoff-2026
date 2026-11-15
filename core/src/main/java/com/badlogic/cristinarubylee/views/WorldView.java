package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.models.*;
import com.badlogic.cristinarubylee.traits.Drawable;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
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
        drawables.sort(BY_DEPTH);

        batch.setProjectionMatrix(viewport.getCamera().combined);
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
}
