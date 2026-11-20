package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.models.props.Interactable;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.viewport.Viewport;

/** The popup that floats over whatever the player can interact with. Drawn into the world buffer, in every level. */
public class InteractPopupView {
    private static final float GAP = 0.1f; // world units between the top of the prop and the bottom of the key
    private static final float CYCLE = 1.5f; // seconds between presses
    private static final float PRESS = 0.3f; // seconds the key stays down

    private final Viewport viewport;
    private final Texture icon;
    private Interactable shown; // last target, kept while fading out
    private float alpha;
    private float clock;

    public InteractPopupView(Viewport viewport, Texture icon) {
        this.viewport = viewport;
        this.icon = icon;
    }

    public void render(SpriteBatch batch, Interactable target, float delta) {
        clock += delta;
        if (target != null) shown = target;

        float goal = target != null ? 1f : 0f;
        alpha = MathUtils.lerp(alpha, goal, 1f - (float) Math.exp(-15f * delta));
        if (target == null && alpha < 0.01f) { alpha = 0f; shown = null; }
        if (shown == null) return;

        float px = 1f / Config.PIXELS_PER_UNIT;
        float w = icon.getWidth() * px;
        float h = icon.getHeight() * px;
        boolean down = (clock % CYCLE) < PRESS; // dips one pixel, as if pressed
        float x = Math.round((shown.getFootWorldX() - w / 2f) / px) * px;
        float y = Math.round((shown.getFootWorldY() + shown.getHeight() - shown.getOffset() + GAP - (down ? px : 0f)) / px) * px;

        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();
        batch.setColor(1f, 1f, 1f, alpha * shown.getOpacity());
        batch.draw(icon, x, y, w, h);
        batch.setColor(Color.WHITE);
        batch.end();
    }
}
