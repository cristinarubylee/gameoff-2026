package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.controllers.RoomController;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * Draws the shift device. It is rendered into the same off-screen pixel buffer as the world,
 * so its viewport is pinned to the buffer's size (see resize) rather than to the window.
 */
public class ShiftDeviceView {
    private final OrthographicCamera camera = new OrthographicCamera();
    private final Viewport viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final RoomController rooms;
    private final Vector2 tmp = new Vector2();

    // Size of the visible area in world units (changes with the window)
    private float worldW = Config.WORLD_WIDTH, worldH = Config.WORLD_HEIGHT;
    private float blitX = 0f, blitTopY = 0f, blitScale = 1f; // where the buffer sits in the window (see setScreenMapping)

    private boolean open = false;
    private float openAmount = 0f; // 0 is hidden, 1 is fully shown

    private static final float SPEED = 2f;
    private static final float PANEL_W = 3f, PANEL_H = 3f;
    private static final float Y_OFFSET = 0.3f;
    private static final float PAD = 0.2f;

    private int cursorX = -1, cursorY = -1;

    // Recomputed every update so drawing and hit-testing use the same layout
    private float panelX, panelY, cell, gap, mapX, mapTop;
    private int bufW, bufH; // size of the buffer this view draws into, in pixels

    public ShiftDeviceView(RoomController rooms) {
        this.rooms = rooms;
        layout();
    }

    public void toggle() { open = !open; }

    public void close() { open = false; }

    public boolean isOpen() { return open; }

    public boolean isFullyOpen() { return open && openAmount >= 1f; }

    public boolean isHidden() { return !open && openAmount <= 0f; }

    public float getCellSize() { return cell; }

    public void setCursor(int gx, int gy) {
        cursorX = gx;
        cursorY = gy;
    }

    public void update(float dt) {
        float target = open ? 1f : 0f;
        // Keep constant linear step for openAmount (used as "time" for the easing)
        if (openAmount < target){
            openAmount = Math.min(target, openAmount + SPEED * dt);
        } else if (openAmount > target){
            openAmount = Math.max(target, openAmount - SPEED * dt);
        }
        layout();
    }

    private void layout() {
        float t = Interpolation.swingOut.apply(openAmount);
        panelX = (worldW - PANEL_W) / 2f;
        panelY = Y_OFFSET -PANEL_H + PANEL_H * t;
        cell = Math.min((PANEL_W - 2 * PAD) / rooms.getCols(), (PANEL_H - 2 * PAD) / rooms.getRows());
        gap = cell * 0.1f;
        mapX = panelX + PAD;
        mapTop = panelY + PANEL_H - PAD;
    }

    /**
     * Converts a screen position (as given by Gdx.input, y down) to panel units.
     * The panel lives inside the pixel buffer, so this goes window -> buffer pixels -> world units.
     */
    public void toPanel(int screenX, int screenY, Vector2 out) {
        float px = (screenX - blitX) / blitScale;      // buffer pixels from the left
        float pyTop = (screenY - blitTopY) / blitScale; // buffer pixels from the top
        out.set(px / Config.PIXELS_PER_UNIT, worldH - pyTop / Config.PIXELS_PER_UNIT);
    }

    /** Finds the grid cell under a screen position. Returns false if it isn't over the map. */
    public boolean cellAt(int screenX, int screenY, GridPoint2 out) {
        toPanel(screenX, screenY, tmp);
        int gy = MathUtils.floor((tmp.x - mapX) / cell);
        int gx = MathUtils.floor((mapTop - tmp.y) / cell);
        if (rooms.outOfBounds(gx, gy)) return false;
        out.set(gx, gy);
        return true;
    }

    /** Call from inside the buffer pass (between fbo.begin() and fbo.end()). */
    public void render(Player player) {
        if (openAmount <= 0f) return; // fully hidden, skip drawing

        viewport.apply();
        Gdx.gl.glViewport(0, 0, bufW, bufH); // exact buffer size, undoing apply()'s HiDPI scaling
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);

        shapes.setColor(0.2f, 0.3f, 0.2f, 1f);
        shapes.rect(panelX, panelY, PANEL_W, PANEL_H);
        shapes.setColor(0.8f, 0.85f, 0.65f, 1f);
        shapes.rect(panelX + PAD, panelY + PAD, PANEL_W - 2 * PAD, PANEL_H - 2 * PAD);

        // every cell as an empty slot, then rooms on top
        shapes.setColor(0.35f, 0.4f, 0.3f, 1f);
        for (int gx = 0; gx < rooms.getRows(); gx++) {
            for (int gy = 0; gy < rooms.getCols(); gy++) {
                shapes.rect(slotX(gy), slotY(gx), slotSize(), slotSize());
            }
        }

        Array<Room> list = rooms.getRooms();
        for (int i = 0; i < list.size; i++) {
            Room r = list.get(i);
            shapes.setColor(colorFor(r.getType()));
            shapes.rect(slotX(r.getVisY()), slotY(r.getVisX()), slotSize(), slotSize());
            if (rooms.canDrag(r.getGridX(), r.getGridY())) {
                shapes.setColor(colorFor(r.getType()));
                frame(r.getVisX(), r.getVisY(), 0.04f);
            }
        }

        if (!rooms.outOfBounds(cursorX, cursorY)) {
            shapes.setColor(0.97f, 0.95f, 0.9f, 1f);
            frame(cursorX, cursorY, 0.03f);
        }

        drawDragPreview();

        shapes.setColor(0.97f, 0.95f, 0.9f, 1f);
        shapes.circle(mapX + (player.getGridY() + 0.5f) * cell, mapTop - (player.getGridX() + 0.5f) * cell, cell * 0.1f, 12);

        shapes.end();
    }

    /** The room stays put while dragging. The slot it would move to fills in, and lights up once letting go will move it. */
    private void drawDragPreview() {
        Room dragged = rooms.getDragged();
        if (dragged == null) return;

        shapes.setColor(1f, 0.6f, 0.2f, 1f);
        frame(dragged.getGridX(), dragged.getGridY(), 0.07f);

        float amount = rooms.getDragAmount();
        if (amount <= 0f) return;
        float tx = dragged.getGridX() + rooms.getDragDX();
        float ty = dragged.getGridY() + rooms.getDragDY();

        float size = slotSize() * amount;
        float inset = (slotSize() - size) / 2f;
        shapes.setColor(0.45f, 0.5f, 0.35f, 1f);
        shapes.rect(slotX(ty) + inset, slotY(tx) + inset, size, size);

        if (rooms.dragWillMove()) {
            shapes.setColor(1f, 0.6f, 0.2f, 1f);
            frame(tx, ty, 0.07f);
        }
    }

    private float slotX(float gy) { return mapX + gy * cell + gap; }
    private float slotY(float gx) { return mapTop - (gx + 1) * cell + gap; }
    private float slotSize() { return cell - 2 * gap; }

    /** An outline inside the square at grid position (gx, gy), as a fraction of a cell thick */
    private void frame(float gx, float gy, float thickness) {
        float x = slotX(gy);
        float y = slotY(gx);
        float s = slotSize();
        float t = cell * thickness;
        shapes.rect(x, y, s, t);
        shapes.rect(x, y + s - t, s, t);
        shapes.rect(x, y + t, t, s - 2 * t);
        shapes.rect(x + s - t, y + t, t, s - 2 * t);
    }

    private static Color colorFor(Room.RoomType t){
        return switch (t) {
            case LECTERN -> new Color(0.0f, 0.25f, 0.4f, 1f);
            default -> new Color(0.2f, 0.3f, 0.2f, 1f);
        };
    }
    /**
     * Called when the off-screen buffer is (re)created.
     * @param worldW visible width in world units
     * @param worldH visible height in world units
     * @param fboW buffer width in pixels
     * @param fboH buffer height in pixels
     */
    public void resize(float worldW, float worldH, int fboW, int fboH) {
        this.worldW = worldW;
        this.worldH = worldH;
        this.bufW = fboW;
        this.bufH = fboH;
        viewport.setWorldSize(worldW, worldH);
        viewport.update(fboW, fboH, true); // pinned to the buffer, not the window
        layout();
    }

    /**
     * Tells the view where the buffer is drawn in the window, so mouse positions can be converted.
     * @param blitX left edge of the buffer in window pixels (may be fractional or negative)
     * @param blitTopY top edge of the buffer in window pixels, measured from the top like Gdx.input
     * @param scale window pixels per buffer pixel (may be fractional)
     */
    public void setScreenMapping(float blitX, float blitTopY, float scale) {
        this.blitX = blitX;
        this.blitTopY = blitTopY;
        this.blitScale = Math.max(0.0001f, scale);
    }

    public void dispose() {
        shapes.dispose();
    }
}
