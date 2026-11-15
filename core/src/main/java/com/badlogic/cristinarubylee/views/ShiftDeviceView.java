package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.controllers.PowerController;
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

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Draws the shift device. It is rendered into the same off-screen pixel buffer as the world,
 * so its viewport is pinned to the buffer's size (see resize) rather than to the window.
 */
public class ShiftDeviceView {
    private static final float PANEL_W = 4f, PANEL_H = 3.125f;
    private static final float PANEL_RADIUS = px(5); // How rounded the panel corners are
    private static final float BORDER_W = px(4);
    private static final float BOTTOM_EDGE = px(6);
    private static final float FRAME_H = snap(PANEL_H - BOTTOM_EDGE); // the most space the grid's frame can use; it stops above the bottom edge
    private static final int[] DX = {-1, 1, 0, 0}, DY = {0, 0, -1, 1};

    private static final Color PANEL = new Color(0.35f, 0.40f, 0.31f, 1f); // panel face, frame and connectors
    private static final Color LINES = new Color(0f, 0f, 0f, 1f);
    private static final Color BACKING = new Color(0.25f, 0.28f, 0.225f, 1f); // dark green behind the grid, close to the panel's shaded bottom edge
    private static final Color VOID = new Color(0.29f, 0.33f, 0.26f, 1f); // empty cells, slightly lighter than the backing
    private static final Color ROOM = new Color(0.66f, 0.72f, 0.53f, 1f); // a shown room: darker than the power's colour, so the power stands out on it
    private static final Color POWER = new Color(1f, 0.96f, 0.60f, 1f);
    private static final Color FOG = new Color(0.47f, 0.54f, 0.52f, 1f); // a room the player hasn't been in: it is there, but nothing about it shows
    private static final Color HOVER_MARK = new Color(0.34f, 0.55f, 0.27f, 1f);
    private static final float DRAG_SHADE = 0.78f, LOCKED_SHADE = 0.45f, TARGET_SHADE = 2.5f;

    private final OrthographicCamera camera = new OrthographicCamera();
    private final Viewport viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final RoomController rooms;
    private final PowerController power; // where the power has got to, drawn along the connectors
    private final Vector2 tmp = new Vector2();
    private final Color edge = new Color(), tint = new Color(), lit = new Color(), mix = new Color(), glowC = new Color(), endC = new Color(); // scratch colors for shades, fades and the power

    // Size of the visible area in world units (changes with the window)
    private float worldW = Config.WORLD_WIDTH, worldH = Config.WORLD_HEIGHT;
    private float blitX = 0f, blitTopY = 0f, blitScale = 1f; // where the buffer sits in the window (see setScreenMapping)
    private int bufW, bufH; // size of the buffer this view draws into, in pixels

    private boolean open = false;
    private float openAmount = 0f; // 0 is hidden, 1 is fully shown
    private int cursorX = -1, cursorY = -1;
    // A room being pushed on: while the mouse is held it is pulled a few pixels toward the push (setPull), and once
    // let go it shakes along that direction (shakeAt). Both show a dark outline that moves with the room.
    private Room pullRoom;
    private int pullUX, pullUY; // direction of the push on screen (right and up are positive)
    private float pullAmount, pullShown; // 0 to 1 as asked for, and the eased value actually drawn
    private Room shakeRoom;
    private float shakeT = 1f; // 0 to 1, 1 means done
    private int shakeUX = 1, shakeUY = 0; // direction of the shake on screen (right and up are positive)

    // Where each room is drawn. The room's grid position changes in one step; this slides it there over 0.18 seconds.
    private static class Slide {
        float fromRow, fromCol, toRow, toCol, t = 1f, row, col; // t is progress 0 to 1; row and col are where it is drawn now
        Slide(float row, float col) { fromRow = toRow = this.row = row; fromCol = toCol = this.col = col; }
    }
    private final Map<Room, Slide> slides = new IdentityHashMap<>();
    private static final float REVEAL_SECONDS = 0.8f; // a room fades from fog to shown over this long
    private final Map<Room, Float> reveal = new IdentityHashMap<>(); // 0 fogged to 1 shown, for every room
    private boolean started;
    private final Set<Room> seen = Collections.newSetFromMap(new IdentityHashMap<>()); // the rooms the player has been in; only these show their connectors and markers

    // Recomputed every update so drawing and hit-testing use the same layout
    private float panelX, panelY, frameX, frameY, frameW, frameH, cell, mapX, mapTop;

    public ShiftDeviceView(RoomController rooms, PowerController power) {
        this.rooms = rooms;
        this.power = power;
        layout();
    }

    public void toggle() { open = !open; }
    public void close() { open = false; }
    public boolean isOpen() { return open; }
    public boolean isFullyOpen() { return open && openAmount >= 1f; }
    public boolean isHidden() { return !open && openAmount <= 0f; }
    public float getCellSize() { return cell; }

    public boolean noRoomAt(int gx, int gy) { return roomAt(gx, gy) == null; }

    /** True if the room at (gx, gy) is unmovable. */
    public boolean isLockedAt(int gx, int gy) {
        Room r = roomAt(gx, gy);
        return r != null && isLocked(r);
    }

    /** Pulls the room at (gx, gy) a few pixels toward (dx, dy), with a dark outline, until clearPull(). amount is 0 to 1. */
    public void setPull(int gx, int gy, int dx, int dy, float amount) {
        Room r = roomAt(gx, gy);
        if (r != pullRoom) pullShown = 0f;
        pullRoom = r;
        pullUX = dy; // grid rows run down the screen, so rows flip sign
        pullUY = -dx;
        pullAmount = amount;
    }

    public void clearPull() {
        pullRoom = null;
        pullShown = 0f;
    }

    /**
     * Shakes the room at (gx, gy) back and forth along the move it attempted, (dx, dy) in grid steps.
     * With no direction (0, 0) it shakes sideways. Returns false if the cell is empty.
     */
    public boolean shakeAt(int gx, int gy, int dx, int dy) {
        Room r = roomAt(gx, gy);
        if (r == null) return false;
        shakeRoom = r;
        shakeT = 0f;
        shakeUX = Integer.signum(dy);
        shakeUY = -Integer.signum(dx);
        if (shakeUX == 0 && shakeUY == 0) shakeUX = 1;
        return true;
    }

    /** True if a grid this size can be drawn with cells of at least 12 px. Check this when loading a level. */
    public static boolean fits(int rows, int cols) { return cellPxFor(rows, cols) >= 12; } // smaller cells and connectors stop being readable

    /** The biggest whole-pixel cell that fits a grid this size inside the panel. */
    private static int cellPxFor(int rows, int cols) {
        float fit = Math.min((FRAME_H - 2 * BORDER_W) / rows, (PANEL_W - 2 * (PANEL_RADIUS + BORDER_W)) / cols);
        return (int) Math.floor(fit * Config.PIXELS_PER_UNIT);
    }

    public void setCursor(int gx, int gy) {
        cursorX = gx;
        cursorY = gy;
    }

    public void update(float dt) {
        Room here = rooms.getPlayerRoom();
        if (here != null) seen.add(here); // a room is revealed the first time the player stands in it
        Array<Room> all = rooms.getRooms();
        if (power.getEndPurple() > 0f) for (int i = 0; i < all.size; i++) if (all.get(i).getType() == Room.RoomType.END) seen.add(all.get(i)); // the end shows once the power has arrived
        for (int i = 0; i < all.size; i++) { // and fades from fog to shown, except the rooms already seen when the level starts
            Room r = all.get(i);
            float v = reveal.containsKey(r) ? reveal.get(r) : 0f, target = seen.contains(r) ? 1f : 0f;
            v = !started ? target : v + MathUtils.clamp(target - v, -dt / REVEAL_SECONDS, dt / REVEAL_SECONDS);
            reveal.put(r, v);
        }
        started = true;
        float target = open ? 1f : 0f;
        // Constant linear step: openAmount is the "time" fed to the easing in layout()
        openAmount = MathUtils.clamp(openAmount + MathUtils.clamp(target - openAmount, -2f * dt, 2f * dt), 0f, 1f);
        shakeT = Math.min(1f, shakeT + dt / 0.42f);
        pullShown += (pullAmount - pullShown) * Math.min(1f, dt * 25f); // eased, so a jittery mouse doesn't make the room flicker
        slideRooms(dt);
        layout();
    }

    /** Moves each room's drawn position toward its grid cell: it starts from wherever it is drawn now and eases out. */
    private void slideRooms(float dt) {
        Array<Room> list = rooms.getRooms();
        if (slides.size() > list.size) slides.clear(); // rooms were removed (a new level), so start fresh
        for (int i = 0; i < list.size; i++) {
            Room r = list.get(i);
            Slide a = slides.get(r);
            if (a == null) slides.put(r, a = new Slide(r.getGridX(), r.getGridY())); // first time seen: appear in place
            if (a.toRow != r.getGridX() || a.toCol != r.getGridY()) { // it was moved: slide from where it is drawn now
                a.fromRow = a.row;
                a.fromCol = a.col;
                a.toRow = r.getGridX();
                a.toCol = r.getGridY();
                a.t = 0f;
            }
            if (a.t < 1f) {
                a.t = Math.min(1f, a.t + dt / 0.18f);
                float k = Interpolation.pow2Out.apply(a.t);
                a.row = a.fromRow + (a.toRow - a.fromRow) * k;
                a.col = a.fromCol + (a.toCol - a.fromCol) * k;
            }
        }
    }

    /** The row and column a room is drawn at, which lag behind its grid cell while it slides. */
    private float shownRow(Room r) { Slide a = slides.get(r); return a != null ? a.row : r.getGridX(); }
    private float shownCol(Room r) { Slide a = slides.get(r); return a != null ? a.col : r.getGridY(); }

    /** Where a room is drawn, including its pull or shake offset. */
    private float roomX(Room r) { return slotX(shownCol(r)) + offset(r, true); }
    private float roomY(Room r) { return slotY(shownRow(r)) + offset(r, false); }

    private static float px(float pixels) { return pixels / Config.PIXELS_PER_UNIT; }
    private static float snap(float v) { return px(Math.round(v * Config.PIXELS_PER_UNIT)); }

    /** Smallest size at or above want that has the same parity as total, so it centers on whole pixels. */
    private static int matchParity(int total, int want) { return (total - want) % 2 != 0 ? want + 1 : want; }

    /** c darkened (k below 1) or lightened (k above 1), written into out so nothing is allocated per frame. */
    private static Color tone(Color out, Color c, float k) { return out.set(c.r * k, c.g * k, c.b * k, 1f).clamp(); }

    /** The select color times k. Every outline state is one of these. */
    private Color shade(float k) { return tone(edge, HOVER_MARK, k); }

    /**
     * The grid's frame hugs the grid (the cells plus a border on every side), and is centered in the space between
     * the top of the panel and the bottom of its face, as well as across the panel.
     */
    private void layout() {
        float t = Interpolation.swingOut.apply(openAmount);
        cell = px(cellPxFor(rooms.getRows(), rooms.getCols()));
        frameW = cell * rooms.getCols() + 2 * BORDER_W;
        frameH = cell * rooms.getRows() + 2 * BORDER_W;
        panelX = snap((worldW - PANEL_W) / 2f);
        panelY = snap(-PANEL_H + (PANEL_H + px(4)) * t);
        frameX = snap(panelX + (PANEL_W - frameW) / 2f);
        frameY = snap(panelY + BOTTOM_EDGE + (FRAME_H - frameH) / 2f);
        mapX = frameX + BORDER_W;
        mapTop = snap(frameY + frameH - BORDER_W);
    }

    /**
     * Converts a screen position (as given by Gdx.input, y down) to panel units.
     * The panel lives inside the pixel buffer, so this goes window -> buffer pixels -> world units.
     */
    public void toPanel(int screenX, int screenY, Vector2 out) {
        float px = (screenX - blitX) / blitScale;       // buffer pixels from the left
        float pyTop = (screenY - blitTopY) / blitScale; // buffer pixels from the top
        out.set(px / Config.PIXELS_PER_UNIT, worldH - pyTop / Config.PIXELS_PER_UNIT);
    }

    /** Finds the grid cell under a screen position. Returns false if it isn't over the map. */
    public boolean cellAt(int screenX, int screenY, GridPoint2 out) {
        if (cell <= 0f) return false; // grid too big to draw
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

        float bw = px(1); // black outline around the whole panel, drawn outside it so the layout doesn't change; same corner centers, one pixel bigger, so the border is an even width all the way round
        shapes.setColor(Color.BLACK);
        roundRect(panelX - bw, panelY - bw, PANEL_W + 2 * bw, PANEL_H + 2 * bw, PANEL_RADIUS + bw);
        shapes.setColor(tone(edge, PANEL, 0.55f)); // the shaded bottom edge (thicker-looking underside)
        roundRect(panelX, panelY, PANEL_W, PANEL_H, PANEL_RADIUS);
        shapes.setColor(PANEL);
        roundRect(panelX, panelY + BOTTOM_EDGE, PANEL_W, PANEL_H - BOTTOM_EDGE, PANEL_RADIUS);

        shapes.rect(frameX, frameY, frameW, frameH); // the grid's frame, same color as the panel
        shapes.setColor(LINES);
        shapes.rect(frameX + px(2), frameY + px(2), frameW - 2 * px(2), frameH - 2 * px(2)); // black line around the grid
        shapes.setColor(BACKING);
        shapes.rect(frameX + px(3), frameY + px(3), frameW - 2 * px(3), frameH - 2 * px(3)); // dark green backing, shows between the cells

        // 1 px light bevel along the top, inset by the corner radius so it never pokes past the rounded corners.
        // Drawn after the frame so the frame doesn't cover it.
        shapes.setColor(tone(edge, PANEL, 1.15f));
        shapes.rect(panelX + PANEL_RADIUS, panelY + PANEL_H - px(1), PANEL_W - 2 * PANEL_RADIUS, px(1));

        // every cell as a void (lighter than the backing), then rooms on top
        shapes.setColor(VOID);
        for (int gx = 0; gx < rooms.getRows(); gx++) {
            for (int gy = 0; gy < rooms.getCols(); gy++) shapes.rect(slotX(gy), slotY(gx), slotSize(), slotSize());
        }

        Array<Room> list = rooms.getRooms();
        for (int i = 0; i < list.size; i++) drawRoom(list.get(i));

        drawCursor();
        drawDragPreview();

        // The player is a whole-pixel square (a circle lands between pixels when the cell is odd)
        int slotPx = Math.round(slotSize() * Config.PIXELS_PER_UNIT), markPx = slotPx >= 20 ? 5 : 3;
        float mx = slotX(player.getGridY()) + px((float) (slotPx - markPx) / 2);
        float my = slotY(player.getGridX()) + px((float) (slotPx - markPx) / 2);
        shapes.setColor(LINES);
        shapes.rect(mx - px(1), my - px(1), px(markPx + 2), px(markPx + 2));
        shapes.setColor(Color.WHITE);
        shapes.rect(mx, my, px(markPx), px(markPx));

        drawReject();

        shapes.end();
    }

    /** The room stays put while dragging. The slot it would move to fills in, and lights up once letting go will move it. */
    private void drawDragPreview() {
        Room dragged = rooms.getDragged();
        if (dragged == null || dragged == pullRoom) return; // a pushed room is drawn by drawReject

        // While the room is shaking (an invalid direction was tried) its dark outline moves with it, so don't draw this one too
        if (!isShaking(dragged)) {
            shapes.setColor(shade(DRAG_SHADE));
            frame(dragged.getGridX(), dragged.getGridY());
        }

        float amount = rooms.getDragAmount();
        if (amount <= 0f) return;
        float tx = dragged.getGridX() + rooms.getDragDX();
        float ty = dragged.getGridY() + rooms.getDragDY();

        // The target grows in whole pixels, kept centered by matching the slot's odd or even size
        int fullPx = Math.round(slotSize() * Config.PIXELS_PER_UNIT);
        int sizePx = matchParity(fullPx, Math.min(fullPx, Math.round(fullPx * amount)));
        float size = px(sizePx), inset = px((fullPx - sizePx) / 2);
        shapes.setColor(tone(edge, VOID, 1.6f)); // the slot a room would move to
        shapes.rect(slotX(ty) + inset, slotY(tx) + inset, size, size);

        if (rooms.dragWillMove()) {
            shapes.setColor(shade(TARGET_SHADE)); // pale, because the target is a dark slot
            frame(tx, ty);
        }
    }

    // Seams and outlines thin out on small cells so the rooms keep as much room as possible
    private int cellPx() { return Math.round(cell * Config.PIXELS_PER_UNIT); }
    private int linePx() { return cellPx() >= 16 ? 2 : 1; } // dark line between neighbouring tiles (keep it even)
    private int outlinePx() { return cellPx() >= 20 ? 2 : 1; } // hover and drag outlines
    // Rounded to whole pixels, so a room sliding between cells never lands between pixels
    private float slotX(float gy) { return mapX + px(Math.round(gy * cellPx())) + px(linePx() / 2); }
    private float slotY(float gx) { return mapTop - px(Math.round((gx + 1) * cellPx())) + px(linePx() / 2); }
    private float slotSize() { return cell - px(linePx()); }

    /** Any room can be locked in place, whatever its type. This is the one place that asks the Room. */
    private boolean isLocked(Room r) { return r.getType() == Room.RoomType.UNMOVABLE; }

    private Room roomAt(int gx, int gy) {
        Array<Room> list = rooms.getRooms();
        for (int i = 0; i < list.size; i++) {
            Room r = list.get(i);
            if (r.getGridX() == gx && r.getGridY() == gy) return r;
        }
        return null;
    }

    private boolean isOpenSlot(int gx, int gy) { return !rooms.outOfBounds(gx, gy) && roomAt(gx, gy) == null; }

    /**
     * The hovered room is drawn a little darker (see drawRoom) and outlined in the select color. Over a room that
     * can't move, locked or boxed in, the outline is the darkest shade instead.
     */
    private void drawCursor() {
        if (rooms.outOfBounds(cursorX, cursorY)) return;
        Room under = roomAt(cursorX, cursorY);
        // A room that is being pulled or shaken has its own dark outline that moves with it, so skip this one
        // (it stays on the slot and would show underneath as a second outline)
        if (under != null && (under == pullRoom || isShaking(under))) return;
        shapes.setColor(shade(canSlide(under) ? 1f : LOCKED_SHADE));
        frame(cursorX, cursorY);
    }

    /** True if the room can slide somewhere: it isn't locked and has an empty cell next to it. */
    private boolean canSlide(Room r) {
        if (r == null || isLocked(r)) return false;
        for (int d = 0; d < 4; d++) {
            if (isOpenSlot(r.getGridX() + DX[d], r.getGridY() + DY[d])) return true;
        }
        return false;
    }

    /** The darkest outline follows the room while it is pulled and while it shakes, then disappears. */
    private void drawReject() {
        Room r = pullRoom != null ? pullRoom : isShaking(shakeRoom) ? shakeRoom : null;
        if (r == null) return;
        shapes.setColor(shade(LOCKED_SHADE));
        frameAt(roomX(r), roomY(r));
    }

    /** How far a room is off its slot along x or y, in whole pixels: pulled toward the push while the mouse is held, then shaking. */
    private float offset(Room r, boolean horizontal) {
        float v = 0f;
        if (r == pullRoom) v += (horizontal ? pullUX : pullUY) * Math.min(1f, pullShown) * 3f; // 3 px is how far a room gives
        if (isShaking(r)) v += shake() * (horizontal ? shakeUX : shakeUY);
        return px(Math.round(v));
    }

    private boolean isShaking(Room r) { return r == shakeRoom && shakeT < 1f; }

    /** Shake in pixels (it lasts 0.42 seconds, see update): starts at 0, swings toward the attempted move first, then back and forth, fading out linearly. */
    private float shake() {
        return MathUtils.sin(shakeT * MathUtils.PI2 * 3f) * 3f * (1f - shakeT); // 3 swings, 3 px at most
    }

    private void roundRect(float x, float y, float w, float h, float r) {
        shapes.rect(x + r, y, w - 2 * r, h);
        shapes.rect(x, y + r, r, h - 2 * r);
        shapes.rect(x + w - r, y + r, r, h - 2 * r);
        shapes.circle(x + r, y + r, r, 16);
        shapes.circle(x + w - r, y + r, r, 16);
        shapes.circle(x + r, y + h - r, r, 16);
        shapes.circle(x + w - r, y + h - r, r, 16);
    }

    /**
     * Every room is a light tile with a dark connector. Two things are layered on top:
     * - Locked: a slightly darker tile with its shading flipped, and rivets in the corners.
     * - Start and end: a hub where the connector begins, a solid square for the start (where the signal comes from)
     *   and a ring with a dot for the end (where it has to arrive). The shape alone tells them apart.
     */
    private void drawRoom(Room r) {
        float rv = Interpolation.smooth.apply(MathUtils.clamp(reveal.containsKey(r) ? reveal.get(r) : 0f, 0f, 1f)); // 0 is fog, 1 is fully shown
        Room.RoomType type = r.getType();
        boolean start = type == Room.RoomType.START, end = type == Room.RoomType.END, locked = isLocked(r);
        float x = roomX(r), y = roomY(r), s = slotSize(), b = px(1);
        int slotPx = Math.round(s * Config.PIXELS_PER_UNIT);

        boolean hovered = r.getGridX() == cursorX && r.getGridY() == cursorY;
        // the tile fades from fog to a shown room; locked rooms are a slightly darker tile, and the hovered room is darker still by the same amount
        Color base = tone(tint, mix.set(FOG).lerp(ROOM, rv), (locked ? 1f - 0.12f * rv : 1f) * (hovered ? 0.82f : 1f));
        shapes.setColor(base);
        shapes.rect(x, y, s, s);
        if (rv <= 0.001f) return; // still fog: a plain tile, with nothing on it
        // raised rooms are light on top and dark on the bottom; unmovable rooms are the other way round
        float top = MathUtils.lerp(1f, locked ? 0.78f : 1.18f, rv), bottom = MathUtils.lerp(1f, locked ? 1.18f : 0.78f, rv);
        shapes.setColor(tone(edge, base, top));
        shapes.rect(x, y + s - b, s, b);
        shapes.setColor(tone(edge, base, bottom));
        shapes.rect(x, y, s, b);

        if (locked) { // rivets in the corners, 1 px on small cells so they never crowd the connector
            boolean big = slotPx >= 20;
            float in = px(big ? 3 : 2), rvt = px(big ? 2 : 1);
            shapes.setColor(mix.set(base).lerp(tone(edge, base, 0.65f), rv));
            shapes.rect(x + in, y + in, rvt, rvt);
            shapes.rect(x + s - in - rvt, y + in, rvt, rvt);
            shapes.rect(x + in, y + s - in - rvt, rvt, rvt);
            shapes.rect(x + s - in - rvt, y + s - in - rvt, rvt, rvt);
        }

        int barPx = matchParity(slotPx, Math.max(1, slotPx / 6));
        int nodePx = nodePx(slotPx, barPx);
        float startGlow = start ? power.getStartGlow() * rv : 0f;
        float endGlow = end ? power.getEndPurple() * rv : 0f;
        glowC.set(POWER); // the start: blue while its tablet is on it, then the power's colour
        endC.set(POWER);// the end: purple once the power has arrived, then blue once its tablet is placed

        // connectors: a thin bar from the middle of the tile out to each side that has one, kept centered
        float bar = px(barPx), mid = (s - bar) / 2f;
        shapes.setColor(mix.set(base).lerp(PANEL, rv));
        if (r.getConnector(0) != null) shapes.rect(x + mid, y + mid, bar, s - mid); // North
        if (r.getConnector(1) != null) shapes.rect(x + mid, y + mid, s - mid, bar); // East
        if (r.getConnector(2) != null) shapes.rect(x + mid, y, bar, mid + bar); // South
        if (r.getConnector(3) != null) shapes.rect(x, y + mid, mid + bar, bar); // West

        // the power: each lit stretch of a connector is drawn in the power's colour, as bright as the room's glow, with a soft edge
        float glow = power.getGlow(r) * rv;
        if (glow > 0.001f) {
            shapes.setColor(lit.set(base).lerp(POWER, glow * 0.35f));
            for (int d = 0; d < 4; d++) {
                Room.Connector c = r.getConnector(d);
                if (c != null && c.isLit()) litBar(x, y, s, slotPx, barPx + 2, d, c.getLitFrom(), c.getLitTo());
            }
            shapes.setColor(lit.set(PANEL).lerp(POWER, glow));
            for (int d = 0; d < 4; d++) {
                Room.Connector c = r.getConnector(d);
                if (c != null && c.isLit()) litBar(x, y, s, slotPx, barPx, d, c.getLitFrom(), c.getLitTo());
            }
        }

        if (start || end) {
            Color node = mix.set(base).lerp(PANEL, rv);
            if (start) node.lerp(glowC, startGlow); // plain colour, no gradient
            else node.lerp(endC, endGlow);
            hub(x, y, slotPx, nodePx, barPx, end, base, node);
        }
    }

    /** The size of the square at the middle of a start or end room, on whole pixels so it sits centered. */
    private static int nodePx(int slotPx, int barPx) { return matchParity(slotPx, Math.max(barPx + 2, Math.round(slotPx * 0.4f))); }

    /**
     * The part of a connector from fraction from to fraction to of its length (0 at the middle of the tile, 1 at its edge), on whole pixels.
     * Where it starts at the middle it covers the bar's whole end, so the corner of a bend is filled.
     */
    private void litBar(float x, float y, float s, int slotPx, int barPx, int d, float from, float to) {
        float mid = (s - px(barPx)) / 2f, c = slotPx / 2f;
        boolean forward = d == 0 || d == 1; // North and East run toward higher x or y
        int lo, hi;
        if (forward) {
            lo = from <= 0f ? (slotPx - barPx) / 2 : Math.round(c + from * c);
            hi = Math.round(c + to * c);
        } else {
            hi = from <= 0f ? (slotPx + barPx) / 2 : Math.round(c - from * c);
            lo = Math.round(c - to * c);
        }
        if (hi <= lo) return;
        if (d == 0 || d == 2) shapes.rect(x + mid, y + px(lo), px(barPx), px(hi - lo)); // North and South run up and down
        else shapes.rect(x + px(lo), y + mid, px(hi - lo), px(barPx)); // East and West run across
    }

    /**
     * The marker at the middle of a start or end room, drawn in the connector's color. Its size is picked so it sits
     * exactly centered on whole pixels: solid for the start, a ring with a dot for the end.
     */
    private void hub(float x, float y, int slotPx, int nodePx, int barPx, boolean ring, Color base, Color node) {
        float n = px(nodePx), o = px((slotPx - nodePx) / 2);
        shapes.setColor(node);
        shapes.rect(x + o, y + o, n, n);
        if (!ring) return;
        int ringPx = nodePx >= 9 ? 2 : 1, holePx = nodePx - 2 * ringPx;
        float t = px(ringPx);
        shapes.setColor(base);
        shapes.rect(x + o + t, y + o + t, n - 2 * t, n - 2 * t); // hollow it out
        int dotPx = (slotPx % 2 == 0 ? 2 : 1) + (holePx >= 7 ? 2 : 0); // matches the slot's parity so it stays centered
        if (holePx - dotPx >= 2) {
            shapes.setColor(node);
            shapes.rect(x + px((slotPx - dotPx) / 2), y + px((slotPx - dotPx) / 2), px(dotPx), px(dotPx));
        }
    }

    /** An outline inside the square at grid position (gx, gy) */
    private void frame(float gx, float gy) {
        frameAt(slotX(gy), slotY(gx));
    }

    /** The same outline at an exact position, so it can follow a room that is moving */
    private void frameAt(float x, float y) {
        float s = slotSize(), t = px(outlinePx());
        shapes.rect(x, y, s, t);
        shapes.rect(x, y + s - t, s, t);
        shapes.rect(x, y + t, t, s - 2 * t);
        shapes.rect(x + s - t, y + t, t, s - 2 * t);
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
