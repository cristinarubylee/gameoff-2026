package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.controllers.PowerController;
import com.badlogic.cristinarubylee.controllers.RoomController;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Assets;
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

import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.Map;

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
    private static final float SLIDE_SECONDS = 0.18f; // a room slides to its new cell over this long
    private static final float SHAKE_SECONDS = 0.42f; // a refused push shakes for this long
    private static final float NUDGE_PX = 3f; // how far a pushed room gives, and how far a refused one shakes

    private final OrthographicCamera camera = new OrthographicCamera();
    private final Viewport viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
    private final ShapeRenderer shapes = new ShapeRenderer(5000, Assets.shapeShader());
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
    private final Pull pull = new Pull();
    private final Shake shake = new Shake();

    /** How a held push moves a room: it is pulled a few pixels toward the push, and flashes red while it is. */
    private static class Pull {
        Room room;
        int ux, uy; // direction of the push on screen (right and up are positive)
        float amount, shown; // 0 to 1 as asked for, and the eased value actually drawn

        boolean on(Room r) { return r == room; }
        void update(float dt) { shown += (amount - shown) * Math.min(1f, dt * 25f); } // eased, so a jittery mouse doesn't make the room flicker
        void clear() { room = null; shown = 0f; }
        float flash(Room r) { return on(r) ? Math.min(1f, shown) * 0.5f : 0f; }
        float offset(Room r, boolean horizontal) { return on(r) ? (horizontal ? ux : uy) * Math.min(1f, shown) * NUDGE_PX : 0f; }
    }

    /** How a refused push moves a room once let go: it shakes along the push and its red flash fades. */
    private static class Shake {
        Room room;
        float t = 1f; // 0 to 1, 1 means done
        int ux = 1, uy = 0; // direction of the shake on screen (right and up are positive)

        boolean on(Room r) { return r == room && t < 1f; }
        void update(float dt) { t = Math.min(1f, t + dt / SHAKE_SECONDS); }
        float flash(Room r) { return on(r) ? (1f - t) * 0.5f : 0f; }
        /** Starts at 0, swings toward the attempted move first, then back and forth, fading out linearly (3 swings). */
        float offset(Room r, boolean horizontal) {
            return on(r) ? MathUtils.sin(t * MathUtils.PI2 * 3f) * NUDGE_PX * (1f - t) * (horizontal ? ux : uy) : 0f;
        }
    }

    /** Everything the view remembers about one room between frames. */
    private static class RoomVisual {
        // Where the room is drawn. Its grid position changes in one step; this slides it there over SLIDE_SECONDS.
        float fromRow, fromCol, toRow, toCol, t = 1f, row, col; // t is progress 0 to 1; row and col are where it is drawn now
        float reveal; // 0 fogged to 1 shown
        float inset; // how many pixels the room is shrunk in on every side, eased; only the selected room shrinks
        boolean seen; // the player has been in it; only seen rooms show their connectors and markers

        RoomVisual(Room r) { fromRow = toRow = row = r.getGridX(); fromCol = toCol = col = r.getGridY(); }

        /** Moves the drawn position toward the room's grid cell: it starts from wherever it is drawn now and eases out. */
        void slide(Room r, float dt) {
            if (toRow != r.getGridX() || toCol != r.getGridY()) { // it was moved
                fromRow = row;
                fromCol = col;
                toRow = r.getGridX();
                toCol = r.getGridY();
                t = 0f;
            }
            if (t < 1f) {
                t = Math.min(1f, t + dt / SLIDE_SECONDS);
                float k = Interpolation.pow2Out.apply(t);
                row = fromRow + (toRow - fromRow) * k;
                col = fromCol + (toCol - fromCol) * k;
            }
        }
    }
    private final Map<Room, RoomVisual> visuals = new IdentityHashMap<>();
    private boolean started;

    /** Where and how one room's entrances are being drawn. One instance is reused, so nothing is allocated per frame. */
    private static class Seam {
        float x, y, s; // the room's tile
        int slotPx, reach; // the tile's size in pixels, and how many pixels an opening spans, from this tile's edge out to the neighbour's
        float vis, rv; // how strongly the doorways show (1 even in fog), and how much of the room is shown (0 in fog)
        Color base; // the tile's colour
        boolean live; // false for the drag ghost, whose cables aren't carrying power
        boolean horizontal; // the edge being drawn: the top (true) or the left (false)
    }
    private final Seam seam = new Seam();

    // Recomputed every update so drawing and hit-testing use the same layout
    private float panelX, panelY, frameX, frameY, frameW, frameH, cell, mapX, mapTop;
    // Seams and outlines thin out on small cells so the rooms keep as much room as possible
    private int cellPx, linePx, outlinePx;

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
        if (r != pull.room) pull.shown = 0f;
        pull.room = r;
        pull.ux = dy; // grid rows run down the screen, so rows flip sign
        pull.uy = -dx;
        pull.amount = amount;
    }

    public void clearPull() { pull.clear(); }

    /**
     * Shakes the room at (gx, gy) back and forth along the move it attempted, (dx, dy) in grid steps.
     * With no direction (0, 0) it shakes sideways. Returns false if the cell is empty.
     */
    public boolean shakeAt(int gx, int gy, int dx, int dy) {
        Room r = roomAt(gx, gy);
        if (r == null) return false;
        shake.room = r;
        shake.t = 0f;
        shake.ux = Integer.signum(dy);
        shake.uy = -Integer.signum(dx);
        if (shake.ux == 0 && shake.uy == 0) shake.ux = 1;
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
        Array<Room> all = rooms.getRooms();
        if (visuals.size() > all.size) forgetRemovedRooms(all);
        Room here = rooms.getPlayerRoom();
        if (here != null) visual(here).seen = true; // a room is revealed the first time the player stands in it
        if (power.getEndPurple() > 0f) for (int i = 0; i < all.size; i++) if (isEndRoom(all.get(i))) visual(all.get(i)).seen = true; // the end shows once the power has arrived
        for (int i = 0; i < all.size; i++) { // each room fades from fog to shown (except the rooms already seen when the level starts), shrinks in or out, and slides
            Room r = all.get(i);
            RoomVisual v = visual(r);
            float goal = v.seen ? 1f : 0f;
            v.reveal = !started ? goal : v.reveal + MathUtils.clamp(goal - v.reveal, -dt / REVEAL_SECONDS, dt / REVEAL_SECONDS);
            v.inset += (insetTarget(r) - v.inset) * Math.min(1f, dt * 22f);
            v.slide(r, dt);
        }
        started = true;
        // Constant linear step: openAmount is the "time" fed to the easing in layout()
        openAmount = MathUtils.clamp(openAmount + MathUtils.clamp((open ? 1f : 0f) - openAmount, -2f * dt, 2f * dt), 0f, 1f);
        shake.update(dt);
        pull.update(dt);
        layout();
    }

    /** The room's remembered state, made the first time it is asked for (a new room appears in place, fogged and unshrunk). */
    private RoomVisual visual(Room r) {
        RoomVisual v = visuals.get(r);
        if (v == null) visuals.put(r, v = new RoomVisual(r));
        return v;
    }

    /** Rooms were removed (a new level), so drop what was remembered about them. */
    private void forgetRemovedRooms(Array<Room> keep) {
        for (Iterator<Room> it = visuals.keySet().iterator(); it.hasNext(); ) if (!keep.contains(it.next(), true)) it.remove();
    }

    /** Where a room is drawn, including its pull or shake offset. */
    private float roomX(Room r) { return slotX(visual(r).col) + offset(r, true); }
    private float roomY(Room r) { return slotY(visual(r).row) + offset(r, false); }

    private static float px(float pixels) { return pixels / Config.PIXELS_PER_UNIT; }
    private static float snap(float v) { return px(Math.round(v * Config.PIXELS_PER_UNIT)); }

    /** Smallest size at or above want that has the same parity as total, so it centers on whole pixels. */
    private static int matchParity(int total, int want) { return (total - want) % 2 != 0 ? want + 1 : want; }

    /** Thickness in pixels of the small details (outlines, brackets, gate posts) on something this many pixels across. */
    private static int thickFor(int sizePx) { return sizePx >= 20 ? 2 : 1; }

    /** Width in pixels of a connector on a tile this many pixels across, kept centered. */
    private static int barFor(int slotPx) { return matchParity(slotPx, Math.max(1, slotPx / 6)); }

    /** c darkened (k below 1) or lightened (k above 1), written into out so nothing is allocated per frame. */
    private static Color tone(Color out, Color c, float k) { return out.set(c.r * k, c.g * k, c.b * k, 1f).clamp(); }

    /**
     * The grid's frame hugs the grid (the cells plus a border on every side), and is centered in the space between
     * the top of the panel and the bottom of its face, as well as across the panel.
     */
    private void layout() {
        float t = Interpolation.swingOut.apply(openAmount);
        cellPx = cellPxFor(rooms.getRows(), rooms.getCols());
        linePx = cellPx >= 16 ? 2 : 1; // dark line between neighbouring tiles (keep it even)
        outlinePx = thickFor(cellPx); // the hover ring and the will-move frame
        cell = px(cellPx);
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
        if (dragged == null || pull.on(dragged)) return; // a pushed room is flashing and shrunk back out instead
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
            int reach = linePx + (fullPx - sizePx) / 2; // the ghost is still growing, so its doorways stretch across the extra gap
            drawEntrances(dragged, gx0, gy0, size, sizePx, reach, will ? 1f : 0.7f, known * (will ? 1f : 0.7f), mix, false);
        }
        if (known > 0.001f && sizePx >= 6) {
            int barPx = barFor(sizePx);
            lit.set(mix).lerp(PANEL, known * (will ? 1f : 0.7f)); // connector and hub colour
            shapes.setColor(lit);
            connectors(dragged, gx0, gy0, size, px(barPx));
            if (isStartRoom(dragged) || isEndRoom(dragged)) hub(gx0, gy0, sizePx, barPx, isEndRoom(dragged), mix, lit);
        }

        if (will) {
            shapes.setColor(tone(edge, HOVER_MARK, TARGET_SHADE)); // pale green, because the target is a dark slot
            ring(slotX(ty), slotY(tx), slotSize(), px(outlinePx));
        }
    }

    /**
     * The room under the cursor gets a black ring just outside its tile, which sits in the dark seam between
     * tiles, and a bright ring on its edge. The bright ring is white, or red if the room can't move (locked or
     * boxed in). The selected room gets only the white ring, and it has shrunk in (see insetTarget), so the ring shrinks with it.
     * It is left out while the room is flashing from a refused push.
     */
    private void drawHover(Room r) {
        if (r == null || refused(r)) return;
        int in = insetPx(r);
        float b = px(1), s = slotSize() - 2 * px(in), x = roomX(r) + px(in), y = roomY(r) + px(in);
        if (r != rooms.getDragged()) { // the selected room gets just the white ring
            shapes.setColor(LINES);
            ring(x - b, y - b, s + 2 * b, b); // outer black ring
        }
        shapes.setColor(r == rooms.getDragged() || canSlide(r) ? HOVER_RING : INVALID_MARK);
        ring(x, y, s, px(outlinePx)); // bright inner ring
    }

    /** A hollow square outline of thickness t. */
    private void ring(float x, float y, float s, float t) {
        shapes.rect(x, y, s, t);
        shapes.rect(x, y + s - t, s, t);
        shapes.rect(x, y + t, t, s - 2 * t);
        shapes.rect(x + s - t, y + t, t, s - 2 * t);
    }

    // Rounded to whole pixels, so a room sliding between cells never lands between pixels
    private float slotX(float gy) { return mapX + px(Math.round(gy * cellPx)) + px(linePx / 2); }
    private float slotY(float gx) { return mapTop - px(Math.round((gx + 1) * cellPx)) + px(linePx / 2); }
    private float slotSize() { return cell - px(linePx); }

    /** Any room can be locked in place, whatever its type. This is the one place that asks the Room. */
    private boolean isLocked(Room r) { return r.isFixed(); }

    /** A start or end room, movable or not. */
    private static boolean isStartRoom(Room r) { return r.getType() == Room.RoomType.START || r.getType() == Room.RoomType.UNMOVABLE_START; }
    private static boolean isEndRoom(Room r) { return r.getType() == Room.RoomType.END || r.getType() == Room.RoomType.UNMOVABLE_END; }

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

    /** True while a push on the room is being refused: it is held, or has been let go and is still shaking. */
    private boolean refused(Room r) { return pull.on(r) || shake.on(r); }

    /** How many pixels a room wants to be shrunk in on every side: only the selected room, and not while a push on it is being refused. */
    private float insetTarget(Room r) {
        return r == rooms.getDragged() && !refused(r) ? thickFor(cellPx) : 0f;
    }

    private int insetPx(Room r) { return Math.round(visual(r).inset); }

    /** 0 while a room is fogged, 1 once it is fully shown, eased. */
    private float shown(Room r) { return Interpolation.smooth.apply(MathUtils.clamp(visual(r).reveal, 0f, 1f)); }

    /** How far a room is off its slot along x or y, in whole pixels: pulled toward the push while the mouse is held, then shaking. */
    private float offset(Room r, boolean horizontal) {
        return px(Math.round(pull.offset(r, horizontal) + shake.offset(r, horizontal)));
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

    private void drawRoom(Room r) {
        float rv = shown(r); // 0 is fog, 1 is fully shown
        boolean start = isStartRoom(r), end = isEndRoom(r), locked = isLocked(r);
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
        int barPx = barFor(slotPx);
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
        drawEntrances(r, roomX(r) + px(in), roomY(r) + px(in), s, slotPx, linePx + in, 1f, rv, tileColor(r), true);
    }

    private void drawEntrances(Room r, float x, float y, float s, int slotPx, int reach, float vis, float rv, Color base, boolean live) {
        seam.x = x;
        seam.y = y;
        seam.s = s;
        seam.slotPx = slotPx;
        seam.reach = reach;
        seam.vis = vis;
        seam.rv = rv;
        seam.base = base;
        seam.live = live;
        seam.horizontal = true;
        entrance(r, 0, r.getWallX(), r.getWallXOpenAmount());
        seam.horizontal = false;
        entrance(r, 3, r.getWallY(), r.getWallYOpenAmount());
    }

    /** One edge of the seam being drawn. connector is the room's cable on that side (0 north, the top edge, or 3 west, the left edge). */
    private void entrance(Room r, int connector, Room.WallState state, float openness) {
        if (state == Room.WallState.NONE) return; // a solid wall: nothing is drawn
        Seam g = seam;
        boolean isGate = state != Room.WallState.DOORWAY;
        int gapPx = matchParity(g.slotPx, Math.max(3, Math.round(g.slotPx * 0.4f))); // the same parity as the edge, so the gap sits centered
        int postPx = thickFor(g.slotPx);
        if (gapPx + 2 * postPx > g.slotPx) postPx = 0; // a tiny ghost has no room for posts
        int a = (g.slotPx - gapPx) / 2; // where the opening starts along the edge
        int over = 1, deep = g.reach + 2 * over; // the gate's bar and posts also cover the edge pixels of both tiles

        // the opening: the seam filled in with the room's own colour, which is the fog's while the room hasn't been visited
        shapes.setColor(wall.set(BACKING).lerp(g.base, g.vis));
        edgeRect(a, gapPx, 0, g.reach);

        // the cable across the opening; under a gate's bar, so a closed gate visibly blocks it. Lit if the power is already through
        Room.Connector c = g.rv > 0.001f ? r.getConnector(connector) : null; // fog: no cables yet
        if (c != null) {
            int barPx = barFor(g.slotPx);
            boolean through = g.live && c.isLit() && c.getLitTo() >= 0.999f && (!isGate || openness >= 0.999f);
            if (through) shapes.setColor(lit.set(PANEL).lerp(POWER, power.getGlow(r) * g.rv));
            else shapes.setColor(lit.set(g.base).lerp(PANEL, g.rv));
            edgeRect((g.slotPx - barPx) / 2, barPx, 0, g.reach);
        }

        if (!isGate) return;
        // the posts stand a pixel proud of the bar, so the frame still shows when the gate is open
        // posts and bar take the power's colour once the power has reached the gate: when a cable beside it is lit, or whenever the
        // gate itself is open or opening (it only opens for the power, and its cables don't always report lit). A keyed door is yellow once it is unlocked
        float reached = state == Room.WallState.KEYED_DOOR || g.rv <= 0.001f ? 0f : powerAtGate(r) * g.rv; // a keyed door doesn't care about the power
        float powered = g.live ? Math.max(reached, openness * g.vis) : 0f;
        shapes.setColor(postColor(g.base, g.vis).lerp(POWER, powered));
        if (postPx > 0) {
            edgeRect(a - postPx, postPx, -over - 1, deep + 2);
            edgeRect(a + gapPx, postPx, -over - 1, deep + 2);
        }
        // the bar is the room's colour, lightened. As the gate opens it splits and each half slides back into its post.
        int half = Math.round(gapPx * 0.5f * (1f - openness));
        if (half * 2 >= gapPx) {
            bar(a, 0, gapPx, over, powered);
        } else if (half > 0) {
            bar(a, 0, half, over, powered);
            bar(a, gapPx - half, gapPx, over, powered);
        }
    }

    /** The part of a gate's bar from pixel from to pixel to of the opening (starting a pixels along the edge): plain, covering the seam plus over pixels of each tile. */
    private void bar(int a, int from, int to, int over, float powered) {
        shapes.setColor(gate.set(seam.base).lerp(GATE_BAR, GATE_LIGHTEN * seam.vis).lerp(POWER, powered)); // yellow once the power has reached the gate, like its posts
        edgeRect(a + from, to - from, -over, seam.reach + 2 * over);
    }

    /** The dark of a gate's posts: the room's tile colour darkened, fading in with vis. Written into the shared scratch colour wall. */
    private Color postColor(Color base, float vis) { return tone(wall, base, MathUtils.lerp(1f, GATE_POST_SHADE, vis)); }

    /** How lit the power is at a gate on this room's edge in the seam being drawn: the brighter of the glows of the two cables that meet there, 0 if neither is lit. */
    private float powerAtGate(Room r) {
        boolean horizontal = seam.horizontal;
        Room.Connector own = r.getConnector(horizontal ? 0 : 3);
        float g = own != null && own.isLit() ? power.getGlow(r) : 0f;
        Room n = horizontal ? roomAt(r.getGridX() - 1, r.getGridY()) : roomAt(r.getGridX(), r.getGridY() - 1);
        Room.Connector facing = n != null ? n.getConnector(horizontal ? 2 : 1) : null;
        if (facing != null && facing.isLit()) g = Math.max(g, power.getGlow(n));
        return MathUtils.clamp(g, 0f, 1f);
    }

    private void edgeRect(int along, int alongLen, int across, int acrossLen) {
        Seam g = seam;
        if (g.horizontal) shapes.rect(g.x + px(along), g.y + g.s + px(across), px(alongLen), px(acrossLen));
        else shapes.rect(g.x - px(across + acrossLen), g.y + px(along), px(acrossLen), px(alongLen));
    }

    private Color tileColor(Room r) {
        float rv = shown(r);
        boolean selected = r == rooms.getDragged();
        boolean hovered = !selected && rooms.getDragged() == null && r.getGridX() == cursorX && r.getGridY() == cursorY;
        boolean movable = hovered && canSlide(r);
        float mouse = selected ? SELECT_TILE
            : movable ? 1f + HOVER_PULSE * (0.5f + 0.5f * MathUtils.sin(clock * 3f))
            : hovered ? 0.92f : 1f;
        float flash = pull.on(r) ? pull.flash(r) : shake.flash(r);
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
        int t = thickFor(slotPx), arm = Math.max(2, slotPx / 5);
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

    private static int nodePx(int slotPx, int barPx) { return matchParity(slotPx, Math.max(barPx + 2, Math.round(slotPx * 0.4f))); }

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
