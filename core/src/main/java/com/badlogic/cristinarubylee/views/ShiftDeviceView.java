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
    private static final Color PASSAGE = new Color(0.76f, 0.82f, 0.62f, 1f); // a doorway's fill in the fog: pale enough to stand out from the dark seam (over 3:1) before the room is visited
    private static final Color POWER = new Color(1f, 0.96f, 0.60f, 1f);
    private static final Color FOG = new Color(0.47f, 0.54f, 0.52f, 1f); // a room the player hasn't been in: it is there, but nothing about it shows
    private static final Color HOVER_MARK = new Color(0.34f, 0.55f, 0.27f, 1f); // the one accent colour: the frame on a slot a room will move into
    private static final Color INVALID_MARK = new Color(0.78f, 0.20f, 0.16f, 1f); // tint for a room that can't move or a push that was refused
    private static final Color HOVER_RING = new Color(1f, 1f, 1f, 1f);
    private static final Color GATE_BAR = new Color(1f, 1f, 1f, 1f); // what a gate's bar is lightened toward; it is never drawn as pure white
    private static final float GATE_LIGHTEN = 0.6f; // a gate's bar is its room's tile colour, this far toward white
    private static final float GATE_POST_SHADE = 0.35f; // a gate's posts are its room's tile colour at this brightness
    private static final float TARGET_SHADE = 2.5f; // the will-move frame is pale, because the target is a dark slot
    private static final float HOVER_PULSE = 0.10f; // a hovered, movable room breathes between 1.0 and 1.1 times its brightness
    private static final float SELECT_TILE = 1.12f; // the selected room's tile is lightened by this much
    private static final float BRACKET_SHADE = 0.7f; // how much darker than its tile the locked-room brackets are
    private static final float REVEAL_SECONDS = 0.8f; // a room fades from fog to shown over this long

    private final OrthographicCamera camera = new OrthographicCamera();
    private final Viewport viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
    private final ShapeRenderer shapes = new ShapeRenderer();
    private final RoomController rooms;
    private final PowerController power; // where the power has got to, drawn along the connectors
    private final Vector2 tmp = new Vector2();
    private final Color edge = new Color(), tint = new Color(), lit = new Color(), mix = new Color(), wall = new Color(), gate = new Color(); // scratch colors for shades, fades, the power and entrances

    // Size of the visible area in world units (changes with the window)
    private float worldW = Config.WORLD_WIDTH, worldH = Config.WORLD_HEIGHT;
    private float blitX = 0f, blitTopY = 0f, blitScale = 1f; // where the buffer sits in the window (see setScreenMapping)
    private int bufW, bufH; // size of the buffer this view draws into, in pixels

    private boolean open = false;
    private float openAmount = 0f; // 0 is hidden, 1 is fully shown
    private float clock = 0f; // seconds since the view was made, drives the hover pulse
    private int cursorX = -1, cursorY = -1;
    // Opening the device doesn't hover anything. The cell the player stands in when it opens is ignored until the
    // cursor moves to another cell (mouse or keyboard) or a drag starts; then hovering is armed.
    private boolean armed = true;
    private int openX = -1, openY = -1;
    // A room being pushed on: while the mouse is held it is pulled a few pixels toward the push (setPull), and once
    // let go it shakes along that direction (shakeAt). Both flash the room red and shrink it back out.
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
    private final Map<Room, Float> reveal = new IdentityHashMap<>(); // 0 fogged to 1 shown, for every room
    private final Map<Room, Float> inset = new IdentityHashMap<>(); // how many pixels each room is shrunk in on every side, eased; only the selected room shrinks
    private boolean started;
    private final Set<Room> seen = Collections.newSetFromMap(new IdentityHashMap<>()); // the rooms the player has been in; only these show their connectors and markers

    // Recomputed every update so drawing and hit-testing use the same layout
    private float panelX, panelY, frameX, frameY, frameW, frameH, cell, mapX, mapTop;

    public ShiftDeviceView(RoomController rooms, PowerController power) {
        this.rooms = rooms;
        this.power = power;
        layout();
    }

    public void toggle() {
        open = !open;
        if (open) disarmCursor();
    }
    public void close() { open = false; }
    public boolean isOpen() { return open; }
    public boolean isFullyOpen() { return open && openAmount >= 1f; }
    public boolean isHidden() { return !open && openAmount <= 0f; }
    public float getCellSize() { return cell; }

    /** Nothing is hovered on opening, not even the player's own room, until the cursor moves or a drag starts. */
    private void disarmCursor() {
        Room here = rooms.getPlayerRoom();
        openX = here != null ? here.getGridX() : -1;
        openY = here != null ? here.getGridY() : -1;
        armed = false;
        cursorX = -1;
        cursorY = -1;
    }

    public boolean noRoomAt(int gx, int gy) { return roomAt(gx, gy) == null; }

    /** True if the room at (gx, gy) is unmovable. */
    public boolean isLockedAt(int gx, int gy) {
        Room r = roomAt(gx, gy);
        return r != null && isLocked(r);
    }

    /** Pulls the room at (gx, gy) a few pixels toward (dx, dy), with a red flash, until clearPull(). amount is 0 to 1. */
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
        if (!armed) {
            if (gx == openX && gy == openY) { // still on the cell the device opened on: not a real move yet
                cursorX = -1;
                cursorY = -1;
                return;
            }
            armed = true;
        }
        cursorX = gx;
        cursorY = gy;
    }

    public void update(float dt) {
        clock += dt;
        if (rooms.getDragged() != null) armed = true; // grabbing a room is input too
        Room here = rooms.getPlayerRoom();
        if (here != null) seen.add(here); // a room is revealed the first time the player stands in it
        Array<Room> all = rooms.getRooms();
        if (power.getEndPurple() > 0f) for (int i = 0; i < all.size; i++) if (all.get(i).getType() == Room.RoomType.END) seen.add(all.get(i)); // the end shows once the power has arrived
        for (int i = 0; i < all.size; i++) { // each room fades from fog to shown (except the rooms already seen when the level starts) and shrinks in or out
            Room r = all.get(i);
            float goal = seen.contains(r) ? 1f : 0f, v = get(reveal, r), in = get(inset, r);
            reveal.put(r, !started ? goal : v + MathUtils.clamp(goal - v, -dt / REVEAL_SECONDS, dt / REVEAL_SECONDS));
            inset.put(r, in + (insetTarget(r) - in) * Math.min(1f, dt * 22f));
        }
        started = true;
        // Constant linear step: openAmount is the "time" fed to the easing in layout()
        openAmount = MathUtils.clamp(openAmount + MathUtils.clamp((open ? 1f : 0f) - openAmount, -2f * dt, 2f * dt), 0f, 1f);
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
    private static float get(Map<Room, Float> m, Room r) { Float v = m.get(r); return v == null ? 0f : v; }

    /** Smallest size at or above want that has the same parity as total, so it centers on whole pixels. */
    private static int matchParity(int total, int want) { return (total - want) % 2 != 0 ? want + 1 : want; }

    /** c darkened (k below 1) or lightened (k above 1), written into out so nothing is allocated per frame. */
    private static Color tone(Color out, Color c, float k) { return out.set(c.r * k, c.g * k, c.b * k, 1f).clamp(); }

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
        shapes.setColor(BACKING);
        shapes.rect(frameX + px(3), frameY + px(3), frameW - 2 * px(3), frameH - 2 * px(3)); // dark green backing, shows between the cells

        // 1 px light bevel along the top, inset by the corner radius so it never pokes past the rounded corners.
        // Drawn after the frame so the frame doesn't cover it.
        shapes.setColor(tone(edge, PANEL, 1.15f));
        shapes.rect(panelX + PANEL_RADIUS, panelY + PANEL_H - px(1), PANEL_W - 2 * PANEL_RADIUS, px(1));

        // every cell as a void (lighter than the backing), then rooms, then the drag target's ghost
        shapes.setColor(VOID);
        for (int gx = 0; gx < rooms.getRows(); gx++) {
            for (int gy = 0; gy < rooms.getCols(); gy++) shapes.rect(slotX(gy), slotY(gx), slotSize(), slotSize());
        }
        Array<Room> list = rooms.getRooms();
        for (int i = 0; i < list.size; i++) drawRoom(list.get(i));
        drawDragPreview();
        Room selected = rooms.getDragged();
        drawHover(selected != null ? selected : roomAt(cursorX, cursorY)); // the selected room, or else the one under the cursor
        // Entrances straddle the seam between two tiles, so they are drawn last, over both neighbours and over the hover ring
        for (int i = 0; i < list.size; i++) drawEntranceLayer(list.get(i));

        // The player is a whole-pixel square (a circle lands between pixels when the cell is odd)
        int slotPx = Math.round(slotSize() * Config.PIXELS_PER_UNIT), markPx = slotPx >= 20 ? 5 : 3;
        float mx = slotX(player.getGridY()) + px((float) (slotPx - markPx) / 2);
        float my = slotY(player.getGridX()) + px((float) (slotPx - markPx) / 2);
        shapes.setColor(LINES);
        shapes.rect(mx - px(1), my - px(1), px(markPx + 2), px(markPx + 2));
        shapes.setColor(Color.WHITE);
        shapes.rect(mx, my, px(markPx), px(markPx));

        shapes.end();
    }

    /**
     * Where a drag would drop the room: a ghost of it grows into the empty slot, with its connectors and, for a start
     * or end room, its centre hub (solid for the start, ring and dot for the end), all drawn at the ghost's current
     * size. If the player hasn't been in the room yet the ghost has no connectors or hub, so the fog isn't given away.
     * Once letting go will move it, the ghost brightens and gets a pale green frame.
     */
    private void drawDragPreview() {
        Room dragged = rooms.getDragged();
        if (dragged == null || dragged == pullRoom) return; // a pushed room is flashing and shrunk back out instead
        float amount = rooms.getDragAmount();
        if (amount <= 0f) return;
        float tx = dragged.getGridX() + rooms.getDragDX();
        float ty = dragged.getGridY() + rooms.getDragDY();
        boolean will = rooms.dragWillMove();

        // The ghost grows in whole pixels, kept centered by matching the slot's odd or even size
        int fullPx = Math.round(slotSize() * Config.PIXELS_PER_UNIT);
        int sizePx = matchParity(fullPx, Math.min(fullPx, Math.round(fullPx * amount)));
        float size = px(sizePx), inset = px((fullPx - sizePx) / 2);
        float gx0 = slotX(ty) + inset, gy0 = slotY(tx) + inset;

        shapes.setColor(mix.set(VOID).lerp(ROOM, will ? 0.6f : 0.35f)); // the ghost's tile; mix keeps this colour for the parts below
        shapes.rect(gx0, gy0, size, size);

        float known = shown(dragged); // 0 if the player hasn't been in this room yet
        if (sizePx >= 6) { // the entrances show even in the fog, like on the room itself
            int reach = linePx() + (fullPx - sizePx) / 2; // the ghost is still growing, so its doorways stretch across the extra gap
            drawEntrances(dragged, gx0, gy0, size, sizePx, reach, will ? 1f : 0.7f, known * (will ? 1f : 0.7f), mix, false);
        }
        if (known > 0.001f && sizePx >= 6) {
            int barPx = matchParity(sizePx, Math.max(1, sizePx / 6));
            lit.set(mix).lerp(PANEL, known * (will ? 1f : 0.7f)); // connector and hub colour
            shapes.setColor(lit);
            connectors(dragged, gx0, gy0, size, px(barPx));
            Room.RoomType type = dragged.getType();
            if (type == Room.RoomType.START || type == Room.RoomType.END) hub(gx0, gy0, sizePx, barPx, type == Room.RoomType.END, mix, lit);
        }

        if (will) {
            shapes.setColor(tone(edge, HOVER_MARK, TARGET_SHADE)); // pale green, because the target is a dark slot
            ring(slotX(ty), slotY(tx), slotSize(), px(outlinePx()));
        }
    }

    /**
     * The room under the cursor gets a black ring just outside its tile, which sits in the dark seam between
     * tiles, and a bright ring on its edge. The bright ring is white, or red if the room can't move (locked or
     * boxed in). The selected room gets only the white ring, and it has shrunk in (see insetTarget), so the ring shrinks with it.
     * It is left out while the room is flashing from a refused push.
     */
    private void drawHover(Room r) {
        if (r == null || r == pullRoom || isShaking(r)) return;
        int in = insetPx(r);
        float b = px(1), s = slotSize() - 2 * px(in), x = roomX(r) + px(in), y = roomY(r) + px(in);
        if (r != rooms.getDragged()) { // the selected room gets just the white ring
            shapes.setColor(LINES);
            ring(x - b, y - b, s + 2 * b, b); // outer black ring
        }
        shapes.setColor(r == rooms.getDragged() || canSlide(r) ? HOVER_RING : INVALID_MARK);
        ring(x, y, s, px(outlinePx())); // bright inner ring
    }

    /** A hollow square outline of thickness t. */
    private void ring(float x, float y, float s, float t) {
        shapes.rect(x, y, s, t);
        shapes.rect(x, y + s - t, s, t);
        shapes.rect(x, y + t, t, s - 2 * t);
        shapes.rect(x + s - t, y + t, t, s - 2 * t);
    }

    // Seams and outlines thin out on small cells so the rooms keep as much room as possible
    private int cellPx() { return Math.round(cell * Config.PIXELS_PER_UNIT); }
    private int linePx() { return cellPx() >= 16 ? 2 : 1; } // dark line between neighbouring tiles (keep it even)
    private int outlinePx() { return cellPx() >= 20 ? 2 : 1; } // the hover ring and the will-move frame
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

    /** True if the room can slide somewhere: it isn't locked and has an empty cell next to it. */
    private boolean canSlide(Room r) {
        if (r == null || isLocked(r)) return false;
        for (int d = 0; d < 4; d++) {
            int gx = r.getGridX() + DX[d], gy = r.getGridY() + DY[d];
            if (!rooms.outOfBounds(gx, gy) && roomAt(gx, gy) == null) return true;
        }
        return false;
    }

    /** How many pixels a room wants to be shrunk in on every side: only the selected room, and not while a push on it is being refused. */
    private float insetTarget(Room r) {
        boolean refused = r == pullRoom || isShaking(r);
        return r == rooms.getDragged() && !refused ? (cellPx() >= 20 ? 2f : 1f) : 0f;
    }

    private int insetPx(Room r) { return Math.round(get(inset, r)); }

    /** 0 while a room is fogged, 1 once it is fully shown, eased. */
    private float shown(Room r) { return Interpolation.smooth.apply(MathUtils.clamp(get(reveal, r), 0f, 1f)); }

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
     * Every room is a light tile with a dark connector. Layered on top:
     * - Locked: a slightly darker tile with its shading flipped, and brackets in the corners. The brackets show even
     *   in the fog, so the player can see which rooms are locked before visiting them.
     * - Entrances are not drawn here: they straddle the seam between two tiles, so they get their own pass (see drawEntranceLayer).
     * - Start and end: a hub where the connector begins, a solid square for the start (where the signal comes from)
     *   and a ring with a dot for the end (where it has to arrive). The shape alone tells them apart.
     * The mouse is shown by the tile and the ring drawn over it (see drawHover):
     * - Hovered and movable: a slow brightness pulse, with a white ring.
     * - Hovered and stuck (locked or boxed in): a little dimmer, with a faint red tint and a red ring.
     * - Selected (being dragged): a lighter tile that shrinks in by a pixel or two, and a white ring that shrinks with it.
     * - Pushed on or refused: a red flash that fades, and the room springs back out while it shakes.
     */
    private void drawRoom(Room r) {
        float rv = shown(r); // 0 is fog, 1 is fully shown
        Room.RoomType type = r.getType();
        boolean start = type == Room.RoomType.START, end = type == Room.RoomType.END, locked = isLocked(r);
        int in = insetPx(r); // a selected room is drawn smaller, so all of it shrinks toward the middle of its slot
        float s = slotSize() - 2 * px(in), b = px(1);
        int slotPx = Math.round(s * Config.PIXELS_PER_UNIT);
        float x = roomX(r) + px(in), y = roomY(r) + px(in);

        Color base = tileColor(r);
        shapes.setColor(base);
        shapes.rect(x, y, s, s);

        if (locked) drawBrackets(x, y, s, slotPx, base); // before the fog check, so a locked room is marked even if it hasn't been visited

        if (rv <= 0.001f) return; // still fog: a plain tile (plus its brackets if locked), with nothing else on it
        // raised rooms are light on top and dark on the bottom; unmovable rooms are the other way round
        shapes.setColor(tone(edge, base, MathUtils.lerp(1f, locked ? 0.78f : 1.18f, rv)));
        shapes.rect(x, y + s - b, s, b);
        shapes.setColor(tone(edge, base, MathUtils.lerp(1f, locked ? 1.18f : 0.78f, rv)));
        shapes.rect(x, y, s, b);

        // connectors: a thin bar from the middle of the tile out to each side that has one, kept centered
        int barPx = matchParity(slotPx, Math.max(1, slotPx / 6));
        shapes.setColor(mix.set(base).lerp(PANEL, rv));
        connectors(r, x, y, s, px(barPx));

        // the power: each lit stretch of a connector is drawn in the power's colour, as bright as the room's glow, with a soft edge
        float glow = power.getGlow(r) * rv;
        if (glow > 0.001f) {
            shapes.setColor(lit.set(base).lerp(POWER, glow * 0.35f));
            litBars(r, x, y, s, slotPx, barPx + 2);
            shapes.setColor(lit.set(PANEL).lerp(POWER, glow));
            litBars(r, x, y, s, slotPx, barPx);
        }

        if (start || end) {
            Color node = mix.set(base).lerp(PANEL, rv);
            // the start glows in the power's colour once its tablet is on it, the end once the power has arrived (plain colour, no gradient)
            node.lerp(POWER, (start ? power.getStartGlow() : power.getEndPurple()) * rv);
            hub(x, y, slotPx, barPx, end, base, node);
        }
    }

    /** Draws one room's entrances over the finished tiles, at the room's current size and position. */
    private void drawEntranceLayer(Room r) {
        float rv = shown(r); // entrances show even in the fog; only the cables wait for the room to be visited
        int in = insetPx(r);
        float s = slotSize() - 2 * px(in);
        int slotPx = Math.round(s * Config.PIXELS_PER_UNIT);
        // a selected room is shrunk in, so the opening has further to reach to get to its neighbour
        drawEntrances(r, roomX(r) + px(in), roomY(r) + px(in), s, slotPx, linePx() + in, 1f, rv, tileColor(r), true);
    }

    private void drawEntrances(Room r, float x, float y, float s, int slotPx, int reach, float vis, float rv, Color base, boolean live) {
        entrance(r, 0, r.getWallX(), r.getWallXOpenAmount(), true, x, y, s, slotPx, reach, vis, rv, base, live);
        entrance(r, 3, r.getWallY(), r.getWallYOpenAmount(), false, x, y, s, slotPx, reach, vis, rv, base, live);
    }

    /** One edge. connector is the room's cable on that side (0 north, the top edge, or 3 west, the left edge). */
    private void entrance(Room r, int connector, Room.WallState state, float openness, boolean horizontal, float x, float y, float s,
                          int slotPx, int reach, float vis, float rv, Color base, boolean live) {
        if (state == Room.WallState.NONE) return; // a solid wall: nothing is drawn
        boolean isGate = state != Room.WallState.DOORWAY;
        int gapPx = matchParity(slotPx, Math.max(3, Math.round(slotPx * 0.4f))); // the same parity as the edge, so the gap sits centered
        int postPx = slotPx >= 20 ? 2 : 1;
        if (gapPx + 2 * postPx > slotPx) postPx = 0; // a tiny ghost has no room for posts
        int a = (slotPx - gapPx) / 2; // where the opening starts along the edge
        int over = 1, deep = reach + 2 * over; // the gate's bar and posts also cover the edge pixels of both tiles

        // the opening: the seam filled in with the room's colour, or with the pale passage colour while the room is still fogged
        shapes.setColor(wall.set(BACKING).lerp(lit.set(base).lerp(PASSAGE, 1f - rv), vis));
        edgeRect(horizontal, x, y, s, a, gapPx, 0, reach);

        // the cable across the opening; under a gate's bar, so a closed gate visibly blocks it. Lit if the power is already through
        Room.Connector c = rv > 0.001f ? r.getConnector(connector) : null; // fog: no cables yet
        if (c != null) {
            int barPx = matchParity(slotPx, Math.max(1, slotPx / 6));
            boolean through = live && c.isLit() && c.getLitTo() >= 0.999f && (!isGate || openness >= 0.999f);
            if (through) shapes.setColor(lit.set(PANEL).lerp(POWER, power.getGlow(r) * rv));
            else shapes.setColor(lit.set(base).lerp(PANEL, rv));
            edgeRect(horizontal, x, y, s, (slotPx - barPx) / 2, barPx, 0, reach);
        }

        if (!isGate) return;
        // the posts stand a pixel proud of the bar, so the frame still shows when the gate is open
        // posts and bar take the power's colour once the power has reached the gate: when a cable beside it is lit, or whenever the
        // gate itself is open or opening (it only opens for the power, and its cables don't always report lit)
        float powered = live ? Math.max(rv > 0.001f ? powerAtGate(r, horizontal) * rv : 0f, openness * vis) : 0f;
        shapes.setColor(postColor(base, vis).lerp(POWER, powered));
        if (postPx > 0) {
            edgeRect(horizontal, x, y, s, a - postPx, postPx, -over - 1, deep + 2);
            edgeRect(horizontal, x, y, s, a + gapPx, postPx, -over - 1, deep + 2);
        }
        // the bar is the room's colour, lightened. As the gate opens it splits and each half slides back into its post.
        int half = Math.round(gapPx * 0.5f * (1f - openness));
        if (half * 2 >= gapPx) {
            bar(horizontal, x, y, s, a, 0, gapPx, reach, over, base, vis, powered);
        } else if (half > 0) {
            bar(horizontal, x, y, s, a, 0, half, reach, over, base, vis, powered);
            bar(horizontal, x, y, s, a, gapPx - half, gapPx, reach, over, base, vis, powered);
        }
    }

    /** The part of a gate's bar from pixel from to pixel to of the opening (starting a pixels along the edge): plain, covering the seam plus over pixels of each tile. */
    private void bar(boolean horizontal, float x, float y, float s, int a, int from, int to, int reach, int over, Color base, float vis, float powered) {
        shapes.setColor(gate.set(base).lerp(GATE_BAR, GATE_LIGHTEN * vis).lerp(POWER, powered)); // yellow once the power has reached the gate, like its posts
        edgeRect(horizontal, x, y, s, a + from, to - from, -over, reach + 2 * over);
    }

    /** The dark of a gate's posts: the room's tile colour darkened, fading in with vis. Written into the shared scratch colour wall. */
    private Color postColor(Color base, float vis) { return tone(wall, base, MathUtils.lerp(1f, GATE_POST_SHADE, vis)); }

    /** How lit the power is at a gate on this room's top (horizontal) or left edge: the brighter of the glows of the two cables that meet there, 0 if neither is lit. */
    private float powerAtGate(Room r, boolean horizontal) {
        Room.Connector own = r.getConnector(horizontal ? 0 : 3);
        float g = own != null && own.isLit() ? power.getGlow(r) : 0f;
        Room n = horizontal ? roomAt(r.getGridX() - 1, r.getGridY()) : roomAt(r.getGridX(), r.getGridY() - 1);
        Room.Connector facing = n != null ? n.getConnector(horizontal ? 2 : 1) : null;
        if (facing != null && facing.isLit()) g = Math.max(g, power.getGlow(n));
        return MathUtils.clamp(g, 0f, 1f);
    }

    /**
     * A rect on an edge of the tile at (x, y) with size s: along is in pixels from the tile's corner (going right along
     * the top edge, up along the left edge), across is in pixels outward from the edge (negative is inward).
     */
    private void edgeRect(boolean horizontal, float x, float y, float s, int along, int alongLen, int across, int acrossLen) {
        if (horizontal) shapes.rect(x + px(along), y + s + px(across), px(alongLen), px(acrossLen));
        else shapes.rect(x - px(across + acrossLen), y + px(along), px(acrossLen), px(alongLen));
    }

    /**
     * The colour of a room's tile: it fades from fog to a shown room, locked rooms are slightly darker, and the mouse
     * state brightens, dims or tints it. Written into the shared scratch colour tint, which is returned.
     */
    private Color tileColor(Room r) {
        float rv = shown(r);
        boolean selected = r == rooms.getDragged();
        boolean hovered = !selected && rooms.getDragged() == null && r.getGridX() == cursorX && r.getGridY() == cursorY;
        boolean movable = hovered && canSlide(r);
        float mouse = selected ? SELECT_TILE
            : movable ? 1f + HOVER_PULSE * (0.5f + 0.5f * MathUtils.sin(clock * 3f))
            : hovered ? 0.92f : 1f;
        float flash = r == pullRoom ? Math.min(1f, pullShown) * 0.5f : isShaking(r) ? (1f - shakeT) * 0.5f : 0f;
        float red = Math.max(flash, hovered && !movable ? 0.2f : 0f);
        Color base = tone(tint, mix.set(FOG).lerp(ROOM, rv), (isLocked(r) ? 1f - 0.12f * rv : 1f) * mouse);
        if (red > 0f) base.lerp(INVALID_MARK, red);
        return base;
    }

    /** Draws a room's connectors in the current colour: a bar of width bar from the middle of the s-sized tile at (x, y) out to each side that has one. */
    private void connectors(Room r, float x, float y, float s, float bar) {
        float mid = (s - bar) / 2f;
        if (r.getConnector(0) != null) shapes.rect(x + mid, y + mid, bar, s - mid); // North
        if (r.getConnector(1) != null) shapes.rect(x + mid, y + mid, s - mid, bar); // East
        if (r.getConnector(2) != null) shapes.rect(x + mid, y, bar, mid + bar); // South
        if (r.getConnector(3) != null) shapes.rect(x, y + mid, mid + bar, bar); // West
    }

    /** The lit stretch of each of a room's connectors, in the current colour. */
    private void litBars(Room r, float x, float y, float s, int slotPx, int barPx) {
        for (int d = 0; d < 4; d++) {
            Room.Connector c = r.getConnector(d);
            if (c != null && c.isLit()) litBar(x, y, s, slotPx, barPx, d, c.getLitFrom(), c.getLitTo());
        }
    }

    /**
     * Corner brackets marking a locked room: a small L in each corner, so they never touch the centre hub or the
     * connectors, which leave from the middle of each side. The colour is the tile's own, darkened, so it fades in
     * step with the fog. The arm grows with the cell and is never shorter than 2 px.
     */
    private void drawBrackets(float x, float y, float s, int slotPx, Color base) {
        int t = slotPx >= 20 ? 2 : 1, arm = Math.max(2, slotPx / 5);
        float pin = px(1), pt = px(t), pa = px(arm);
        float left = x + pin, right = x + s - pin - pt, bottom = y + pin, top = y + s - pin - pt;
        shapes.setColor(tone(edge, base, BRACKET_SHADE));
        // horizontal arms
        shapes.rect(left, bottom, pa, pt);
        shapes.rect(x + s - pin - pa, bottom, pa, pt);
        shapes.rect(left, top, pa, pt);
        shapes.rect(x + s - pin - pa, top, pa, pt);
        // vertical arms (the corner pixel is already covered above)
        shapes.rect(left, bottom + pt, pt, pa - pt);
        shapes.rect(right, bottom + pt, pt, pa - pt);
        shapes.rect(left, y + s - pin - pa, pt, pa - pt);
        shapes.rect(right, y + s - pin - pa, pt, pa - pt);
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
    private void hub(float x, float y, int slotPx, int barPx, boolean ring, Color base, Color node) {
        int nodePx = nodePx(slotPx, barPx);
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
