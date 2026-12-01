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
    private static final float FRAME_H = snap(PANEL_H - BOTTOM_EDGE); // the most space the grid's frame can use
    private static final int[] DX = {-1, 1, 0, 0}, DY = {0, 0, -1, 1};

    private static final Color PANEL = new Color(0.35f, 0.40f, 0.31f, 1f); // panel face, frame and connectors
    private static final Color LINES = new Color(0f, 0f, 0f, 1f);
    private static final Color BACKING = new Color(0.25f, 0.28f, 0.225f, 1f); // behind the grid
    private static final Color VOID = new Color(0.29f, 0.33f, 0.26f, 1f); // empty cells
    private static final Color ROOM = new Color(0.66f, 0.72f, 0.53f, 1f); // a shown room
    private static final Color POWER = new Color(1f, 0.96f, 0.60f, 1f);
    private static final Color FOG = new Color(0.47f, 0.54f, 0.52f, 1f); // a room the player hasn't been in
    private static final Color HOVER_MARK = new Color(0.34f, 0.55f, 0.27f, 1f); // frame on a slot a room will move into
    private static final Color INVALID_MARK = new Color(0.78f, 0.20f, 0.16f, 1f); // a room that can't move or a refused push
    private static final Color HOVER_RING = new Color(1f, 1f, 1f, 1f);
    private static final Color GATE_BAR = new Color(1f, 1f, 1f, 1f);
    private static final float GATE_LIGHTEN = 0.6f; // a gate's bar is its tile colour, this far toward white
    private static final float GATE_POST_SHADE = 0.15f; // a gate's posts are its tile colour at this brightness
    private static final float TARGET_SHADE = 2.5f; // the will-move frame is pale, because the target is a dark slot
    private static final float HOVER_PULSE = 0.10f; // a hovered, movable room breathes between 1.0 and 1.1 brightness
    private static final float SELECT_TILE = 1.12f;
    private static final float BRACKET_SHADE = 0.3f;
    private static final float REVEAL_SECONDS = 0.8f;
    private static final float SLIDE_SECONDS = 0.18f;
    private static final float DOORWAY_GAP = 0.5f; // fraction of the edge a doorway or gate opening spans
    private static final float DOORWAY_LIGHTEN = 1.22f;
    private static final int DOORWAY_LAND = 2; // pixels a doorway reaches into each tile
    private static final float FOCUS_WHITE = 0.35f; // the focused room's doorways lighten this far toward white
    private static final float GATE_CLOSED_SHADE = 0.5f;
    private static final float SHAKE_SECONDS = 0.42f;
    private static final float NUDGE_PX = 3f; // how far a pushed room gives, and how far a refused one shakes

    private final OrthographicCamera camera = new OrthographicCamera();
    private final Viewport viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
    private final ShapeRenderer shapes = new ShapeRenderer(5000, Assets.shapeShader());
    private final RoomController rooms;
    private final PowerController power;
    private final Vector2 tmp = new Vector2();
    private final Color edge = new Color(), tint = new Color(), lit = new Color(), mix = new Color(), wall = new Color(), gate = new Color(); // scratch colors

    private float worldW = Config.WORLD_WIDTH, worldH = Config.WORLD_HEIGHT; // visible area in world units
    private float blitX = 0f, blitTopY = 0f, blitScale = 1f; // where the buffer sits in the window
    private int bufW, bufH; // size of the buffer this view draws into, in pixels

    private boolean open = false;
    private float openAmount = 0f; // 0 is hidden, 1 is fully shown
    private float clock = 0f; // drives the hover pulse
    private int cursorX = -1, cursorY = -1;
    // Opening the device hovers nothing: the cell the player stands in is ignored until the cursor moves elsewhere or a drag starts.
    private boolean armed = true;
    private int openX = -1, openY = -1;

    private final Pull pull = new Pull();
    private final Shake shake = new Shake();

    /** A held push pulls a room a few pixels toward the push and flashes it red. */
    private static class Pull {
        Room room;
        int ux, uy; // push direction on screen (right and up are positive)
        float amount, shown; // 0 to 1 as asked for, and the eased value drawn

        boolean on(Room r) { return r == room; }
        void update(float dt) { shown += (amount - shown) * Math.min(1f, dt * 25f); }
        void clear() { room = null; shown = 0f; }
        float flash(Room r) { return on(r) ? Math.min(1f, shown) * 0.5f : 0f; }
        float offset(Room r, boolean horizontal) { return on(r) ? (horizontal ? ux : uy) * Math.min(1f, shown) * NUDGE_PX : 0f; }
    }

    /** A refused push shakes the room along the push once let go, while its red flash fades. */
    private static class Shake {
        Room room;
        float t = 1f; // 0 to 1, 1 means done
        int ux = 1, uy = 0;

        boolean on(Room r) { return r == room && t < 1f; }
        void update(float dt) { t = Math.min(1f, t + dt / SHAKE_SECONDS); }
        float flash(Room r) { return on(r) ? (1f - t) * 0.5f : 0f; }
        float offset(Room r, boolean horizontal) {
            return on(r) ? MathUtils.sin(t * MathUtils.PI2 * 3f) * NUDGE_PX * (1f - t) * (horizontal ? ux : uy) : 0f;
        }
    }

    /** What the view remembers about one room between frames. */
    private static class RoomVisual {
        float fromRow, fromCol, toRow, toCol, t = 1f, row, col; // slide state; row and col are where it is drawn now
        float reveal; // 0 fogged to 1 shown
        float inset; // pixels the room is shrunk in on every side, eased; only the selected room shrinks
        boolean seen; // the player has been in it

        RoomVisual(Room r) { fromRow = toRow = row = r.getGridX(); fromCol = toCol = col = r.getGridY(); }

        void slide(Room r, float dt) {
            if (toRow != r.getGridX() || toCol != r.getGridY()) {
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

    /** Where and how one room's entrances are being drawn. One instance is reused to avoid per-frame allocation. */
    private static class Seam {
        float x, y, s; // the room's tile
        int slotPx, reach; // tile size in pixels, and how many pixels an opening spans out to the neighbour
        float vis, rv; // how strongly doorways show (1 even in fog), and how much of the room is shown
        Color base;
        boolean live; // false for the drag ghost, whose cables carry no power
        boolean horizontal; // the edge being drawn: top (true) or left (false)
        int pass; // 0 everything, 1 doorway indicators only (under cables), 2 cables and gates only (over everything)
        float focus; // 0 to 1: this edge belongs to, or meets, the focused room
    }
    private final Seam seam = new Seam();
    private Room focusRoom; // the selected room, else the one under the cursor

    // Recomputed every update so drawing and hit-testing share one layout
    private float panelX, panelY, frameX, frameY, frameW, frameH, cell, mapX, mapTop;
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

    private void disarmCursor() {
        Room here = rooms.getPlayerRoom();
        openX = here != null ? here.getGridX() : -1;
        openY = here != null ? here.getGridY() : -1;
        armed = false;
        cursorX = cursorY = -1;
    }

    public boolean noRoomAt(int gx, int gy) { return roomAt(gx, gy) == null; }

    public boolean isLockedAt(int gx, int gy) {
        Room r = roomAt(gx, gy);
        return r != null && isLocked(r);
    }

    /** Pulls the room at (gx, gy) a few pixels toward (dx, dy), flashing red, until clearPull(). amount is 0 to 1. */
    public void setPull(int gx, int gy, int dx, int dy, float amount) {
        Room r = roomAt(gx, gy);
        if (r != pull.room) pull.shown = 0f;
        pull.room = r;
        pull.ux = dy; // grid rows run down the screen, so rows flip sign
        pull.uy = -dx;
        pull.amount = amount;
    }

    public void clearPull() { pull.clear(); }

    /** Shakes the room at (gx, gy) along the attempted move (dx, dy); (0, 0) shakes sideways. Returns false if the cell is empty. */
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
    public static boolean fits(int rows, int cols) { return cellPxFor(rows, cols) >= 12; }

    private static int cellPxFor(int rows, int cols) {
        float fit = Math.min((FRAME_H - 2 * BORDER_W) / rows, (PANEL_W - 2 * (PANEL_RADIUS + BORDER_W)) / cols);
        return (int) Math.floor(fit * Config.PIXELS_PER_UNIT);
    }

    public void setCursor(int gx, int gy) {
        if (!armed) {
            if (gx == openX && gy == openY) { // still on the cell the device opened on
                cursorX = cursorY = -1;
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
        if (visuals.size() > all.size) visuals.keySet().removeIf(r -> !all.contains(r, true)); // a new level removed rooms
        Room here = rooms.getPlayerRoom();
        if (here != null) visual(here).seen = true;
        boolean arrived = power.getEndPurple() > 0f;
        for (int i = 0; i < all.size; i++) {
            Room r = all.get(i);
            RoomVisual v = visual(r);
            if (arrived && isEndRoom(r)) v.seen = true; // the end shows once the power has arrived
            float goal = v.seen ? 1f : 0f;
            v.reveal = !started ? goal : v.reveal + MathUtils.clamp(goal - v.reveal, -dt / REVEAL_SECONDS, dt / REVEAL_SECONDS);
            v.inset += (insetTarget(r) - v.inset) * Math.min(1f, dt * 22f);
            v.slide(r, dt);
        }
        started = true;
        // openAmount is the linear "time" fed to the easing in layout()
        openAmount = MathUtils.clamp(openAmount + MathUtils.clamp((open ? 1f : 0f) - openAmount, -2f * dt, 2f * dt), 0f, 1f);
        shake.update(dt);
        pull.update(dt);
        layout();
    }

    /** The room's remembered state, made on first request (a new room appears in place, fogged and unshrunk). */
    private RoomVisual visual(Room r) {
        RoomVisual v = visuals.get(r);
        if (v == null) visuals.put(r, v = new RoomVisual(r));
        return v;
    }

    private float roomX(Room r) { return slotX(visual(r).col) + offset(r, true); }
    private float roomY(Room r) { return slotY(visual(r).row) + offset(r, false); }

    private static float px(float pixels) { return pixels / Config.PIXELS_PER_UNIT; }
    private static float snap(float v) { return px(Math.round(v * Config.PIXELS_PER_UNIT)); }

    /** Smallest size at or above want with the same parity as total, so it centers on whole pixels. */
    private static int matchParity(int total, int want) { return (total - want) % 2 != 0 ? want + 1 : want; }

    /** Thickness in pixels of small details (outlines, brackets, gate posts) on something this many pixels across. */
    private static int thickFor(int sizePx) { return sizePx >= 20 ? 2 : 1; }

    /** Connector width in pixels on a tile this many pixels across, kept centered. */
    private static int barFor(int slotPx) { return matchParity(slotPx, Math.max(1, slotPx / 6)); }

    private static int nodePx(int slotPx, int barPx) { return matchParity(slotPx, Math.max(barPx + 2, Math.round(slotPx * 0.4f))); }

    /** c darkened (k below 1) or lightened (k above 1), written into out. */
    private static Color tone(Color out, Color c, float k) { return out.set(c.r * k, c.g * k, c.b * k, 1f).clamp(); }

    /** The frame hugs the grid and is centered in the panel's face, both across and between its top and bottom edge. */
    private void layout() {
        float t = Interpolation.swingOut.apply(openAmount);
        cellPx = cellPxFor(rooms.getRows(), rooms.getCols());
        linePx = cellPx >= 16 ? 2 : 1; // dark line between neighbouring tiles (kept even)
        outlinePx = thickFor(cellPx);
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

    /** Converts a screen position (Gdx.input, y down) to panel units: window -> buffer pixels -> world units. */
    public void toPanel(int screenX, int screenY, Vector2 out) {
        float bx = (screenX - blitX) / blitScale;
        float byTop = (screenY - blitTopY) / blitScale;
        out.set(bx / Config.PIXELS_PER_UNIT, worldH - byTop / Config.PIXELS_PER_UNIT);
    }

    /** Finds the grid cell under a screen position. Returns false if it isn't over the map. */
    public boolean cellAt(int screenX, int screenY, GridPoint2 out) {
        if (cell <= 0f) return false;
        toPanel(screenX, screenY, tmp);
        int gy = MathUtils.floor((tmp.x - mapX) / cell);
        int gx = MathUtils.floor((mapTop - tmp.y) / cell);
        if (rooms.outOfBounds(gx, gy)) return false;
        out.set(gx, gy);
        return true;
    }

    /** Call from inside the buffer pass (between fbo.begin() and fbo.end()). */
    public void render(Player player) {
        if (openAmount <= 0f) return;

        viewport.apply();
        Gdx.gl.glViewport(0, 0, bufW, bufH); // exact buffer size, undoing apply()'s HiDPI scaling
        shapes.setProjectionMatrix(camera.combined);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        focusRoom = rooms.getDragged() != null ? rooms.getDragged() : roomAt(cursorX, cursorY);

        float bw = px(1); // black outline drawn outside the panel so the layout doesn't change
        shapes.setColor(Color.BLACK);
        roundRect(panelX - bw, panelY - bw, PANEL_W + 2 * bw, PANEL_H + 2 * bw, PANEL_RADIUS + bw);
        shapes.setColor(tone(edge, PANEL, 0.55f)); // shaded bottom edge
        roundRect(panelX, panelY, PANEL_W, PANEL_H, PANEL_RADIUS);
        shapes.setColor(PANEL);
        roundRect(panelX, panelY + BOTTOM_EDGE, PANEL_W, PANEL_H - BOTTOM_EDGE, PANEL_RADIUS);

        shapes.rect(frameX, frameY, frameW, frameH);
        shapes.setColor(BACKING);
        shapes.rect(frameX + px(3), frameY + px(3), frameW - 2 * px(3), frameH - 2 * px(3));

        // 1 px light bevel along the top, inset by the corner radius, drawn after the frame so it isn't covered
        shapes.setColor(tone(edge, PANEL, 1.15f));
        shapes.rect(panelX + PANEL_RADIUS, panelY + PANEL_H - px(1), PANEL_W - 2 * PANEL_RADIUS, px(1));

        shapes.setColor(VOID);
        for (int gx = 0; gx < rooms.getRows(); gx++) {
            for (int gy = 0; gy < rooms.getCols(); gy++) shapes.rect(slotX(gy), slotY(gx), slotSize(), slotSize());
        }
        Array<Room> list = rooms.getRooms();
        for (int i = 0; i < list.size; i++) drawRoom(list.get(i));
        for (int i = 0; i < list.size; i++) drawEntranceLayer(list.get(i), 1); // doorway indicators across the seams
        for (int i = 0; i < list.size; i++) drawWiring(list.get(i)); // cables and hubs over them
        drawDragPreview();
        drawHover(focusRoom);
        for (int i = 0; i < list.size; i++) drawEntranceLayer(list.get(i), 2); // cables and gates straddle the seams, over everything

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
     * Where a drag would drop the room: a ghost grows into the empty slot, with its connectors and (for start/end rooms)
     * hub at the ghost's current size. An unvisited room's ghost has no connectors or hub, so the fog isn't given away.
     * Once letting go will move it, the ghost brightens and gets a pale green frame.
     */
    private void drawDragPreview() {
        Room dragged = rooms.getDragged();
        if (dragged == null || pull.on(dragged)) return;
        float amount = rooms.getDragAmount();
        if (amount <= 0f) return;
        float tx = dragged.getGridX() + rooms.getDragDX();
        float ty = dragged.getGridY() + rooms.getDragDY();
        boolean will = rooms.dragWillMove();

        int fullPx = Math.round(slotSize() * Config.PIXELS_PER_UNIT);
        int sizePx = matchParity(fullPx, Math.min(fullPx, Math.round(fullPx * amount)));
        float size = px(sizePx), inset = px((fullPx - sizePx) / 2);
        float gx0 = slotX(ty) + inset, gy0 = slotY(tx) + inset;

        shapes.setColor(mix.set(VOID).lerp(ROOM, will ? 0.6f : 0.35f)); // mix keeps this colour for the parts below
        shapes.rect(gx0, gy0, size, size);

        float known = shown(dragged);
        float strength = will ? 1f : 0.7f;
        if (sizePx >= 6) { // entrances show even in the fog
            int reach = linePx + (fullPx - sizePx) / 2; // the ghost is still growing, so its doorways stretch across the extra gap
            drawEntrances(dragged, gx0, gy0, size, sizePx, reach, strength, known * strength, mix, false, 0);
        }
        if (known > 0.001f && sizePx >= 6) {
            int barPx = barFor(sizePx);
            lit.set(mix).lerp(PANEL, known * strength);
            shapes.setColor(lit);
            connectors(dragged, gx0, gy0, size, px(barPx));
            if (isStartRoom(dragged) || isEndRoom(dragged)) hub(gx0, gy0, sizePx, barPx, isEndRoom(dragged), mix, lit);
        }

        if (will) {
            shapes.setColor(tone(edge, HOVER_MARK, TARGET_SHADE));
            ring(slotX(ty), slotY(tx), slotSize(), px(outlinePx));
        }
    }

    /**
     * The hovered room gets a black ring just outside its tile and a bright ring on its edge: white, or red if it
     * can't move. The selected room gets only the white ring, shrunk with it. Skipped while a refused push flashes.
     */
    private void drawHover(Room r) {
        if (r == null || refused(r)) return;
        int in = insetPx(r);
        float b = px(1), s = slotSize() - 2 * px(in), x = roomX(r) + px(in), y = roomY(r) + px(in);
        if (r != rooms.getDragged()) {
            shapes.setColor(LINES);
            ring(x - b, y - b, s + 2 * b, b);
        }
        shapes.setColor(r == rooms.getDragged() || canSlide(r) ? HOVER_RING : INVALID_MARK);
        ring(x, y, s, px(outlinePx));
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

    private boolean isLocked(Room r) { return r.isFixed(); }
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

    /** True if the room isn't locked and has an empty cell next to it. */
    private boolean canSlide(Room r) {
        if (r == null || isLocked(r)) return false;
        for (int d = 0; d < 4; d++) {
            int gx = r.getGridX() + DX[d], gy = r.getGridY() + DY[d];
            if (!rooms.outOfBounds(gx, gy) && roomAt(gx, gy) == null) return true;
        }
        return false;
    }

    /** True while a push on the room is refused: held, or let go and still shaking. */
    private boolean refused(Room r) { return pull.on(r) || shake.on(r); }

    /** Pixels a room wants to be shrunk in on every side: only the selected room, and not while a push on it is refused. */
    private float insetTarget(Room r) { return r == rooms.getDragged() && !refused(r) ? outlinePx : 0f; }

    private int insetPx(Room r) { return Math.round(visual(r).inset); }

    /** 0 while a room is fogged, 1 once fully shown, eased. */
    private float shown(Room r) { return Interpolation.smooth.apply(MathUtils.clamp(visual(r).reveal, 0f, 1f)); }

    /** How far a room is off its slot along x or y, in whole pixels. */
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
        float rv = shown(r);
        boolean locked = isLocked(r);
        int in = insetPx(r);
        float s = slotSize() - 2 * px(in), b = px(1);
        int slotPx = Math.round(s * Config.PIXELS_PER_UNIT);
        float x = roomX(r) + px(in), y = roomY(r) + px(in);

        Color base = tileColor(r);
        shapes.setColor(base);
        shapes.rect(x, y, s, s);

        if (rv <= 0.001f) { // fog: a plain tile, but a locked one still shows its brackets
            if (locked) drawBrackets(x, y, s, slotPx, base);
            return;
        }
        // raised rooms are light on top and dark on the bottom; locked rooms are the other way round
        shapes.setColor(tone(edge, base, MathUtils.lerp(1f, locked ? 0.78f : 1.18f, rv)));
        shapes.rect(x, y + s - b, s, b);
        shapes.setColor(tone(edge, base, MathUtils.lerp(1f, locked ? 1.18f : 0.78f, rv)));
        shapes.rect(x, y, s, b);
        if (locked) drawBrackets(x, y, s, slotPx, base); // over the bevel, so the corners stay solid
    }

    /** A room's cables, the power along them, and the start or end hub. */
    private void drawWiring(Room r) {
        float rv = shown(r);
        if (rv <= 0.001f) return; // fog: no cables yet
        boolean start = isStartRoom(r), end = isEndRoom(r);
        int in = insetPx(r);
        float s = slotSize() - 2 * px(in);
        int slotPx = Math.round(s * Config.PIXELS_PER_UNIT);
        float x = roomX(r) + px(in), y = roomY(r) + px(in);
        Color base = tileColor(r);

        int barPx = barFor(slotPx);
        shapes.setColor(mix.set(base).lerp(PANEL, rv));
        connectors(r, x, y, s, px(barPx));

        // each lit stretch of a connector is drawn in the power's colour, with a soft edge
        float glow = power.getGlow(r) * rv;
        if (glow > 0.001f) {
            shapes.setColor(lit.set(base).lerp(POWER, glow * 0.35f));
            litBars(r, x, y, s, slotPx, barPx + 2);
            shapes.setColor(lit.set(PANEL).lerp(POWER, glow));
            litBars(r, x, y, s, slotPx, barPx);
        }

        if (start || end) {
            Color node = mix.set(base).lerp(PANEL, rv);
            node.lerp(POWER, (start ? power.getStartGlow() : power.getEndPurple()) * rv); // glows once powered
            hub(x, y, slotPx, barPx, end, base, node);
        }
    }

    /** Draws one room's entrances at its current size and position. Entrances show even in fog; only cables wait for a visit. */
    private void drawEntranceLayer(Room r, int pass) {
        int in = insetPx(r);
        float s = slotSize() - 2 * px(in);
        int slotPx = Math.round(s * Config.PIXELS_PER_UNIT);
        // a selected room is shrunk in, so the opening has further to reach its neighbour
        drawEntrances(r, roomX(r) + px(in), roomY(r) + px(in), s, slotPx, linePx + in, 1f, shown(r), tileColor(r), true, pass);
    }

    private void drawEntrances(Room r, float x, float y, float s, int slotPx, int reach, float vis, float rv, Color base, boolean live, int pass) {
        seam.pass = pass;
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
        seam.focus = focusFor(r, true);
        entrance(r, 0, r.getWallX(), r.getWallXOpenAmount());
        seam.horizontal = false;
        seam.focus = focusFor(r, false);
        entrance(r, 3, r.getWallY(), r.getWallYOpenAmount());
    }

    /** The room across r's top edge (horizontal) or left edge, or null. */
    private Room neighbour(Room r, boolean horizontal) {
        return horizontal ? roomAt(r.getGridX() - 1, r.getGridY()) : roomAt(r.getGridX(), r.getGridY() - 1);
    }

    /** 1 if this edge is the focused room's own or meets it, else 0. */
    private float focusFor(Room r, boolean horizontal) {
        return focusRoom != null && (r == focusRoom || neighbour(r, horizontal) == focusRoom) ? 1f : 0f;
    }

    /** One edge of the seam being drawn. connector is the room's cable on that side (0 north/top edge, 3 west/left edge). */
    private void entrance(Room r, int connector, Room.WallState state, float openness) {
        if (state == Room.WallState.NONE) return;
        Seam g = seam;
        boolean isGate = state != Room.WallState.DOORWAY;
        Room across = g.live ? neighbour(r, g.horizontal) : null;
        int reach = g.reach + (across != null ? insetPx(across) : 0); // cables span this far, out to the neighbour's tile
        int otherPx = across != null ? Math.round(slotSize() * Config.PIXELS_PER_UNIT) - 2 * insetPx(across) : g.slotPx;
        int gapPx = matchParity(g.slotPx, Math.max(3, Math.round(Math.min(g.slotPx, otherPx) * DOORWAY_GAP))); // same parity as the edge, so the gap is centered
        int postPx = thickFor(g.slotPx);
        if (gapPx + 2 * postPx > g.slotPx) postPx = 0; // a tiny ghost has no room for posts
        int a = (g.slotPx - gapPx) / 2; // where the opening starts along the edge
        // The doorway itself is as long as it is for a room that isn't shrunk: it moves in with a shrunk room instead of stretching
        // out to its neighbour (only the cables still do). A gate's bar and posts also cover the edge pixels of both tiles.
        int over = 1, deep = linePx + 2 * over;

        // A doorway is one solid block of the room's (or fog's) tile colour, brightened, reaching into both tiles. It is drawn under
        // the cables (pass 1). A gate has the same block, darker while shut and brightening as it opens; its posts and bar mark it.
        if (g.pass != 2) {
            int land = g.slotPx >= 12 ? DOORWAY_LAND : 0;
            Color block = doorwayColor(g);
            if (isGate) block.lerp(tone(gate, g.base, GATE_CLOSED_SHADE), 1f - openness);
            shapes.setColor(block);
            edgeRect(a, gapPx, -land, linePx + 2 * land);
        }
        if (g.pass == 1) return;

        Room.Connector c = g.rv > 0.001f ? r.getConnector(connector) : null;
        // the cable across the opening, under a gate's bar so a closed gate visibly blocks it
        if (c != null) {
            int barPx = barFor(g.slotPx);
            boolean through = g.live && c.isLit() && c.getLitTo() >= 0.999f && (!isGate || openness >= 0.999f);
            if (through) {
                // the soft edge of a lit cable carries on across the seam
                shapes.setColor(lit.set(g.base).lerp(POWER, power.getGlow(r) * g.rv * 0.35f));
                edgeRect((g.slotPx - barPx) / 2 - 1, barPx + 2, 0, reach);
                shapes.setColor(lit.set(PANEL).lerp(POWER, power.getGlow(r) * g.rv));
            } else shapes.setColor(lit.set(g.base).lerp(PANEL, g.rv));
            edgeRect((g.slotPx - barPx) / 2, barPx, 0, reach);
        }

        if (!isGate) return;
        // Posts and bar turn the power's colour once the power reaches the gate (a lit cable beside it, or the gate open or opening).
        // A keyed door ignores the power and goes yellow once unlocked.
        float reached = state == Room.WallState.KEYED_DOOR || g.rv <= 0.001f ? 0f : powerAtGate(r) * g.rv;
        float powered = g.live ? Math.max(reached, openness * g.vis) : 0f;
        shapes.setColor(postColor(g.base, g.vis).lerp(POWER, powered));
        if (postPx > 0) { // posts stand a pixel proud of the bar, so the frame shows when the gate is open
            edgeRect(a - postPx, postPx, -over - 1, deep + 2);
            edgeRect(a + gapPx, postPx, -over - 1, deep + 2);
        }
        // as the gate opens its bar splits and each half slides back into its post
        int half = Math.round(gapPx * 0.5f * (1f - openness));
        if (half * 2 >= gapPx) {
            bar(a, 0, gapPx, over, powered);
        } else if (half > 0) {
            bar(a, 0, half, over, powered);
            bar(a, gapPx - half, gapPx, over, powered);
        }
    }

    /** A doorway's colour: its tile brightened, pushed toward white while on the focused room. */
    private Color doorwayColor(Seam g) {
        tone(wall, g.base, MathUtils.lerp(1f, DOORWAY_LIGHTEN, g.vis));
        if (g.focus > 0f) wall.lerp(Color.WHITE, g.focus * FOCUS_WHITE);
        return wall;
    }

    /** The part of a gate's bar from pixel from to pixel to of the opening (starting a pixels along the edge). */
    private void bar(int a, int from, int to, int over, float powered) {
        shapes.setColor(gate.set(seam.base).lerp(GATE_BAR, GATE_LIGHTEN * seam.vis).lerp(POWER, powered));
        edgeRect(a + from, to - from, -over, linePx + 2 * over);
    }

    /** A gate post's colour: the tile colour darkened, fading in with vis. Written into the scratch colour wall. */
    private Color postColor(Color base, float vis) { return tone(wall, base, MathUtils.lerp(1f, GATE_POST_SHADE, vis)); }

    /** The brighter glow of the two cables meeting at a gate on this room's edge, 0 if neither is lit. */
    private float powerAtGate(Room r) {
        boolean horizontal = seam.horizontal;
        Room.Connector own = r.getConnector(horizontal ? 0 : 3);
        float g = own != null && own.isLit() ? power.getGlow(r) : 0f;
        Room n = neighbour(r, horizontal);
        Room.Connector facing = n != null ? n.getConnector(horizontal ? 2 : 1) : null;
        if (facing != null && facing.isLit() && visual(n).t >= 1f) g = Math.max(g, power.getGlow(n)); // a room still sliding in hasn't reached the gate yet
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

    /** A room's connectors in the current colour: a bar of width bar from the middle of the s-sized tile at (x, y) out to each side that has one. */
    private void connectors(Room r, float x, float y, float s, float bar) {
        float mid = (s - bar) / 2f;
        if (r.getConnector(0) != null) shapes.rect(x + mid, y + mid, bar, s - mid); // North
        if (r.getConnector(1) != null) shapes.rect(x + mid, y + mid, s - mid, bar); // East
        if (r.getConnector(2) != null) shapes.rect(x + mid, y, bar, mid + bar); // South
        if (r.getConnector(3) != null) shapes.rect(x, y + mid, mid + bar, bar); // West
    }

    private void litBars(Room r, float x, float y, float s, int slotPx, int barPx) {
        for (int d = 0; d < 4; d++) {
            Room.Connector c = r.getConnector(d);
            if (c != null && c.isLit()) litBar(x, y, s, slotPx, barPx, d, c.getLitFrom(), c.getLitTo());
        }
    }

    /** Corner brackets marking a locked room, kept clear of the hub and connectors, in the tile's own darkened colour. */
    private void drawBrackets(float x, float y, float s, int slotPx, Color base) {
        int t = slotPx >= 24 ? 3 : 2, arm = Math.max(t + 2, slotPx / 4);
        float pin = 0, pt = px(t), pa = px(arm);
        float left = x + pin, right = x + s - pin - pt, bottom = y + pin, top = y + s - pin - pt;
        shapes.setColor(tone(edge, base, BRACKET_SHADE));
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

    private void litBar(float x, float y, float s, int slotPx, int barPx, int d, float from, float to) {
        float mid = (s - px(barPx)) / 2f, c = slotPx / 2f;
        int lo, hi;
        if (d == 0 || d == 1) { // North and East run toward higher x or y
            lo = from <= 0f ? (slotPx - barPx) / 2 : Math.round(c + from * c);
            hi = Math.round(c + to * c);
        } else {
            hi = from <= 0f ? (slotPx + barPx) / 2 : Math.round(c - from * c);
            lo = Math.round(c - to * c);
        }
        if (hi <= lo) return;
        if (d == 0 || d == 2) shapes.rect(x + mid, y + px(lo), px(barPx), px(hi - lo));
        else shapes.rect(x + px(lo), y + mid, px(hi - lo), px(barPx));
    }

    /** The centre hub: solid for a start room, a ring with a dot for an end room. */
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

    /** Called when the off-screen buffer is (re)created: visible size in world units, and buffer size in pixels. */
    public void resize(float worldW, float worldH, int fboW, int fboH) {
        this.worldW = worldW;
        this.worldH = worldH;
        this.bufW = fboW;
        this.bufH = fboH;
        viewport.setWorldSize(worldW, worldH);
        viewport.update(fboW, fboH, true); // pinned to the buffer, not the window
        layout();
    }

    /** Where the buffer is drawn in the window (left and top edge in window pixels, window pixels per buffer pixel), for mouse conversion. */
    public void setScreenMapping(float blitX, float blitTopY, float scale) {
        this.blitX = blitX;
        this.blitTopY = blitTopY;
        this.blitScale = Math.max(0.0001f, scale);
    }

    public void dispose() {
        shapes.dispose();
    }
}
