package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

public class ShiftDeviceView {
    private final OrthographicCamera camera = new OrthographicCamera();
    private final Viewport viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
    private final ShapeRenderer shapes = new ShapeRenderer();

    private boolean open = false;
    private float openAmount = 0f; // 0 is hidden, 1 is fully shown

    private static final float SPEED = 2f;
    private static final float PANEL_W = 3.5f, PANEL_H = 3.5f;

    public void toggle() { open = !open; }

    public void update(float dt) {
        float target = open ? 1f : 0f;
        // Keep constant linear step for openAmount (used as "time" for sinusoidal easing)
        if (openAmount < target){
            openAmount = Math.min(target, openAmount + SPEED * dt);
        } else if (openAmount > target){
            openAmount = Math.max(target, openAmount - SPEED * dt);
        }
    }

    public void render() {
        if (openAmount <= 0f) return; // fully hidden, skip drawing

        float t = Interpolation.swingOut.apply(openAmount);

        float x = (Config.WORLD_WIDTH - PANEL_W) / 2f;
        float hiddenY = -PANEL_H;
        float shownY = 0f;
        float y = hiddenY + (shownY - hiddenY) * t;

        viewport.apply();
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.setColor(0.2f, 0.3f, 0.2f, 1f);
        shapes.rect(x, y, PANEL_W, PANEL_H);
        shapes.setColor(0.8f, 0.85f, 0.65f, 1f);
        shapes.rect(x + 0.25f, y + 0.25f, PANEL_W - 0.5f, PANEL_H - 0.5f);
        shapes.end();
    }

    public void resize(int width, int height) {
        viewport.update(width, height, true);
        viewport.apply();
    }

    public void dispose() {
        shapes.dispose();
    }
}
