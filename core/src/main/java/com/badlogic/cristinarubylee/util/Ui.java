package com.badlogic.cristinarubylee.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;

/** What the menus, boxes and popups share: their colours, the box image, drawing in buffer pixels, and the keys that steer them. */
public final class Ui {
    public static final Color NAME = new Color(0f, 0f, 0f, 1f); // text on a box: titles and the selected row
    public static final Color TEXT = new Color(0.3f, 0.3f, 0.25f, 1f); // text on a box: the rest
    private static final int PATCH = 3; // the box image has 3 pixel corners and a 1 pixel stretchy middle

    private Ui() { }

    /** The speech box image as a box that can be drawn at any size. */
    public static NinePatch box(Texture texture) {
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        return new NinePatch(new TextureRegion(texture), PATCH, PATCH, PATCH, PATCH);
    }

    /** Sets the batch up to draw in the pixels of a buffer of this size, y up. */
    public static void begin(SpriteBatch batch, int bufW, int bufH) {
        Gdx.gl.glViewport(0, 0, bufW, bufH);
        batch.getProjectionMatrix().setToOrtho2D(0, 0, bufW, bufH);
    }

    /** -1 if up (or W) was pressed this frame, 1 if down (or S) was, 0 if neither or both. */
    public static int rowStep() {
        return (pressed(Input.Keys.DOWN, Input.Keys.S) ? 1 : 0) - (pressed(Input.Keys.UP, Input.Keys.W) ? 1 : 0);
    }

    /** -1 if left (or A) was pressed this frame, 1 if right (or D) was, 0 if neither or both. */
    public static int sideStep() {
        return (pressed(Input.Keys.RIGHT, Input.Keys.D) ? 1 : 0) - (pressed(Input.Keys.LEFT, Input.Keys.A) ? 1 : 0);
    }

    /** Enter or Space was pressed this frame. */
    public static boolean confirm() {
        return pressed(Input.Keys.ENTER, Input.Keys.SPACE);
    }

    private static boolean pressed(int a, int b) {
        return Gdx.input.isKeyJustPressed(a) || Gdx.input.isKeyJustPressed(b);
    }
}
