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
    private final Viewport viewport;
    private final Texture icon;
    private Interactable shown; // last target, kept while fading out
    private float alpha;

    public InteractPopupView(Viewport viewport, Texture icon) {
        this.viewport = viewport;
        this.icon = icon;
    }

    public void render(SpriteBatch batch, Interactable target, float delta) {
        if (target != null) shown = target;

        float goal = target != null ? 1f : 0f;
        alpha = MathUtils.lerp(alpha, goal, 1f - (float) Math.exp(-15f * delta));
        if (target == null && alpha < 0.01f) { alpha = 0f; shown = null; }
        if (shown == null) return;

        float w = icon.getWidth() / Config.PIXELS_PER_UNIT;
        float h = icon.getHeight() / Config.PIXELS_PER_UNIT;
        float x = shown.getFootWorldX() - w / 2f;
        float y = shown.getFootWorldY() + shown.getHeight() - shown.getOffset() + 0.6f;

        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();
        batch.setColor(1f, 1f, 1f, alpha * shown.getOpacity());
        batch.draw(icon, x, y, w, h);
        batch.setColor(Color.WHITE);
        batch.end();
    }
}
