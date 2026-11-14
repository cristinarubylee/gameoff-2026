package com.badlogic.cristinarubylee;

import com.badlogic.cristinarubylee.levels.LevelData;
import com.badlogic.cristinarubylee.models.*;
import com.badlogic.cristinarubylee.models.props.*;
import com.badlogic.cristinarubylee.views.*;
import com.badlogic.cristinarubylee.controllers.*;
import com.badlogic.cristinarubylee.util.*;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.util.HashMap;

/** First screen of the application. Displayed after the application is created. */
public class GameScreen implements Screen {
    private final GDXRoot root;

    private final SpriteBatch batch;

    private final OrthographicCamera camera;
    private float camX, camY;
    private float lastPx, lastPy;
    private boolean cameraInitialized = false;
    private boolean playerHasMoved = false; // until the player first moves, the camera holds on the room center
    private static final float MOVE_EPSILON = 0.0001f; // world units; smaller than this isn't counted as movement
    private static final float CAM_OFFSET_Y = 14f / Config.PIXELS_PER_UNIT;
    private static final float CAM_PULL = 0.85f; // 0 = locked to room center, 1 = locked to the player
    private static final float CAM_SMOOTH = 3f; // higher = snappier, lower = floatier
    private static final float CAM_MIN_SPEED = 15f / Config.PIXELS_PER_UNIT; // slowest the camera moves while catching up, world units per second (15 buffer pixels)
    private static final float CAM_SNAP_DISTANCE = 0.5f / Config.PIXELS_PER_UNIT; // closer than this (half a buffer pixel), it lands on the target

    private final Viewport viewport;

    private static final float PPU = Config.PIXELS_PER_UNIT;
    private static final Color BACKGROUND = new Color(0.1f, 0.1f, 0f, 1f); // behind the world, and the bars around it
    private static final float MIN_ASPECT = Config.WORLD_WIDTH / Config.WORLD_HEIGHT; // the view you designed: never narrower
    private static final float MAX_ASPECT = 21f / 9f;
    // Spare buffer pixels around the visible area. The camera's sub-pixel offset slides the buffer by less than one
    // buffer pixel, and this keeps its edge from ever showing.
    private static final int PAD = 1;
    private final int baseW, baseH; // narrowest visible area (MIN_ASPECT) and its height, in pixels
    private FrameBuffer worldFbo;
    private FrameBuffer uiFbo;
    private int fboW, fboH; // current buffer size in pixels, including PAD on every side
    private int screenW, screenH; // window size in pixels
    private float scale = 1f; // window pixels per buffer pixel (usually fractional)
    private float blitX, blitY, blitW, blitH; // where the whole buffer lands on screen (x/y can be negative = cropped)
    private float visX, visY, visW, visH; // the part of it that is shown, on screen
    private float cropV = 0f; // fraction of buffer height that is PAD, off each of the top and bottom

    private final TiltShiftFilter tiltShift = new TiltShiftFilter();
    private final PixelUpscaleFilter pixelUpscale = new PixelUpscaleFilter();

    private static final int DEBUG_KEY = Input.Keys.PERIOD;

    // The level being played
    private final int levelIndex;
    private final LevelData level;
    private final int rows, cols;
    private final Array<Texture> textures = new Array<>(); // everything this screen loaded, disposed with it
    private Texture black; // 1x1, stretched over the window to fade the screen in from black

    // Models
    private final Player player;
    private Array<Room> rooms = new Array<>();

    // Views
    private final WorldView worldView;
    private final ShiftDeviceView shiftDeviceView;
    private final DebugView debugView;
    private final EndingView endingView;

    // Controllers
    private final RoomController roomController;
    private final RoomFader roomFader;
    private final PlayerController playerController;
    private final ShiftController shiftController;
    private final InteractionController interactionController;
    private final LevelTransitionController ending;
    private Lectern startLectern, endLectern;

    public GameScreen(GDXRoot root, int levelIndex) {
        this.root = root;
        this.levelIndex = levelIndex;
        this.level = root.getLevels().get(levelIndex);
        this.rows = level.rows;
        this.cols = level.cols;

        baseW = Math.round(Config.WORLD_WIDTH * PPU);
        baseH = Math.round(Config.WORLD_HEIGHT * PPU);

        camera = new OrthographicCamera();
        viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
        batch = root.batch;

        HashMap<String, Spritesheet> playerSpritesheets = getStringSpritesheetHashMap();
        player = new Player(level.startX - 0.02f, level.startY + 0.16f, playerSpritesheets);

        Texture[][] walls = new Texture[][]{{load("room/walls_0_0.png"), load("room/walls_0_1.png")}, {load("room/walls_1_0.png"), load("room/walls_1_1.png")}};
        Spritesheet leftGate = new Spritesheet(load("room/left_gate.png"), 1, 55, 0f);
        Spritesheet rightGate = new Spritesheet(load("room/right_gate.png"), 1, 55, 0f);
        RoomArt art = new RoomArt(load("room/floor.png"), walls, leftGate, rightGate);
        Texture lectern = load("room/props/lectern.png");
        Spritesheet tablet = new Spritesheet(load("room/props/tablet.png"), 1, 16, 0.15f);

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                LevelData.RoomDef def = level.cells[r][c];
                if (def == null) continue;

                Room room = new Room(r, c, art, def.type, def.wallX, def.wallY, def.getConnectors());

                switch (def.type) {
                    case START -> {
                        startLectern = new Lectern(1, 1, lectern, tablet, Lectern.LecternState.HOLDING);
                        room.add(startLectern);
                    }
                    case END -> {
                        endLectern = new Lectern(1, 1, lectern, tablet, Lectern.LecternState.DORMANT);
                        room.add(endLectern);
                    }
                    default -> { }
                }
                rooms.add(room);
            }
        }

        roomController = new RoomController(rows, cols, rooms, player);
        roomFader = new RoomFader(roomController);
        roomFader.snap();
        playerController = new PlayerController(player, roomController);

        for (LevelData.Prop p : level.props) {
            Room room = roomController.get(p.roomX, p.roomY);
        }
        interactionController = new InteractionController(roomController, player);

        worldView = new WorldView(viewport);
        debugView = new DebugView(viewport);
        shiftDeviceView = new ShiftDeviceView(roomController);
        shiftController = new ShiftController(roomController, shiftDeviceView);

        endingView = new EndingView();
        Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
        pixel.setColor(Color.WHITE);
        pixel.fill();
        black = new Texture(pixel);
        textures.add(black);
        pixel.dispose();
        ending = new LevelTransitionController(player, roomController, shiftDeviceView, tiltShift, () -> endLectern.placeTablet(), () -> root.nextLevel(levelIndex));
        endLectern.addTrigger(this::beginEnding);

        rebuildBuffers(baseW + 2 * PAD, baseH + 2 * PAD); // until the first resize() says otherwise
    }

    /** Loads a texture that is disposed along with this screen. */
    private Texture load(String path) {
        Texture t = new Texture(path);
        textures.add(t);
        return t;
    }

    private HashMap<String, Spritesheet> getStringSpritesheetHashMap() {
        HashMap<String, Spritesheet> playerSpritesheets = new HashMap<>();
        playerSpritesheets.put("walking", new Spritesheet(load("player/walk.png"), 5, 4, 0.15f));
        playerSpritesheets.put("idle", new Spritesheet(load("player/idle.png"), 5, 4, 0.3f));
        playerSpritesheets.put("interact", new Spritesheet(load("player/interact.png"), 5, 4, 0.3f));
        return playerSpritesheets;
    }

    /** Snaps a world coordinate to the sprite-pixel grid. */
    private static float snap(float v) {
        return Math.round(v * PPU) / PPU;
    }

    /** (Re)creates both off-screen buffers at the given pixel size and resizes the world and UI viewports to match. */
    private void rebuildBuffers(int w, int h) {
        if (worldFbo != null && w == fboW && h == fboH) return;
        if (worldFbo != null) worldFbo.dispose();
        if (uiFbo != null) uiFbo.dispose();

        fboW = w;
        fboH = h;

        worldFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        // Linear: the tilt-shift blur needs it. The shader picks UVs itself (sharp bilinear) to keep the sharp band crisp.
        worldFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        uiFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        // Linear too: PixelUpscaleFilter picks the exact pixel itself, same as the tilt-shift does for the world
        uiFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        float worldW = w / PPU;
        float worldH = h / PPU;
        // World stays in world units; screen bounds are pinned to the buffer's pixel size
        // so the camera is set up correctly; the GL viewport itself is set to the buffer size in render().
        viewport.setWorldSize(worldW, worldH);
        viewport.update(w, h, true);
        shiftDeviceView.resize(worldW, worldH, w, h);
        ending.setViewHeight(worldH);
    }

    @Override
    public void show() {
        // Prepare your screen here.
    }

    @Override
    public void render(float delta) {
        // Draw your screen here. "delta" is the time since last render in seconds.
        boolean deviceUnlocked = isDeviceUnlocked();
        // TODO: Have state change triggered by power system
        if (deviceUnlocked && endLectern.getCurrentState() == Lectern.LecternState.DORMANT) endLectern.setCurrentState(Lectern.LecternState.POWERED);
        if (!deviceUnlocked && shiftDeviceView.isOpen()) shiftDeviceView.toggle();
        if (deviceUnlocked && ending.isDeviceEnabled() && (Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_RIGHT))) {
            shiftDeviceView.toggle();
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.R)) {
            root.playLevel(levelIndex); // start the level over
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) && !shiftDeviceView.isOpen()) { // Escape also cancels in the device
            root.showSelector();
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.P)) {
            cameraShake();
        }

        if (Gdx.input.isKeyJustPressed(DEBUG_KEY)) {
            debugView.toggle();
        }

        shiftController.update();

        boolean playing = ending.isPlaying();
        boolean canWalk = playing && !roomController.isBusy();
        playerController.update(delta, canWalk);

        interactionController.update(playing);

        roomController.update(delta);
        if (ending.fadesRooms()) roomFader.update(delta); // once the room rises, the other rooms stay as they are
        shiftDeviceView.update(delta);
        ending.update(delta);

        // The player is lifted with the room it stands in
        Room here = roomController.getPlayerRoom();
        player.setLift(here != null ? here.getLiftX() : 0f, here != null ? here.getLiftY() : 0f);

        // Shake offset for this frame. While the room rises, the ending uses the rumble for the room instead.
        float shakeX = 0f, shakeY = 0f;
        if (!ending.isRising() && Rumble.getRumbleTimeLeft() > 0) {
            Rumble.tick(delta);
            shakeX = Rumble.getPos().x;
            shakeY = Rumble.getPos().y;
        }

        // Camera aimed towards rooms with slight player pull
        if (!ending.isCameraFrozen()) { // once frozen, the camera stays where it is
            Room r = roomController.getPlayerRoom();
            float roomX = r != null ? Room.worldX(r.getGridX(), r.getGridY()) : 0f;
            float roomY = r != null ? Room.worldY(r.getGridX(), r.getGridY()) : 0f;
            float px = player.getWorldX();
            float py = player.getWorldY() + Player.getSpriteHeight() / 2f;
            boolean playerRoomSliding = r == null || r.isSliding();

            if (!cameraInitialized) { // start centered on the room instead of swooping in
                camX = r != null ? roomX : px;
                camY = r != null ? roomY : py;
                lastPx = px;
                lastPy = py;
                cameraInitialized = true;
            }

            // The camera holds on the room center until the player first moves
            if (!playerHasMoved && (Math.abs(px - lastPx) > MOVE_EPSILON || Math.abs(py - lastPy) > MOVE_EPSILON)) {
                playerHasMoved = true;
            }
            boolean holdCenter = !playerHasMoved && r != null;

            float tx, ty;
            if (playerRoomSliding) {
                tx = px;
                ty = py;
            } else if (holdCenter) {
                tx = roomX;
                ty = roomY;
            } else {
                tx = roomX + (px - roomX) * CAM_PULL;
                ty = roomY + (py - roomY) * CAM_PULL;
            }

            if (playerRoomSliding) {
                // ride along: move the camera by exactly what the player moved this frame
                camX += px - lastPx;
                camY += py - lastPy;
            } else {
                // Frame-rate independent exponential smoothing, with a floor on the speed and a snap at the end.
                // A pure exponential ease crawls for seconds at under a pixel per frame, and on the pixel grid that
                // crawl is irregular one-pixel steps: it reads as jitter.
                float dx = tx - camX, dy = ty - camY;
                float dist = (float) Math.sqrt(dx * dx + dy * dy);
                float k = 1f - (float) Math.exp(-CAM_SMOOTH * delta);
                float step = Math.max(dist * k, CAM_MIN_SPEED * delta);
                if (dist <= CAM_SNAP_DISTANCE || step >= dist) {
                    camX = tx;
                    camY = ty;
                } else {
                    camX += dx / dist * step;
                    camY += dy / dist * step;
                }
            }
            lastPx = px;
            lastPy = py;
        }

        // Apply the shake on top, only for drawing
        float finalX = camX + shakeX;
        float finalY = camY + shakeY + CAM_OFFSET_Y;
        float sx = snap(finalX), sy = snap(finalY);
        camera.position.set(sx, sy, 0f);
        camera.update();

        // leftover sub-pixel movement, converted to whole window pixels
        int offX = Math.round(-(finalX - sx) * PPU * scale);
        int offY = Math.round(-(finalY - sy) * PPU * scale);

        // 1) World into its low-res buffer.
        worldFbo.begin();
        viewport.apply();
        // The buffer is sized in real pixels. viewport.apply() scales its GL viewport on HiDPI screens (Retina, browser
        // zoom), so set it back to the exact buffer size.
        Gdx.gl.glViewport(0, 0, fboW, fboH);
        ScreenUtils.clear(BACKGROUND.r, BACKGROUND.g, BACKGROUND.b, 1f); // keep alpha at 1
        worldView.render(batch, roomController.getRooms(), player);
        debugView.render(roomController.getRooms(), player);
        worldFbo.end();

        // 2) Shift device into its own buffer, on a transparent background.
        uiFbo.begin();
        ScreenUtils.clear(0, 0, 0, 0);
        shiftDeviceView.render(player);
        endingView.render(batch, fboW, fboH, ending.getTextAlpha());
        uiFbo.end();

        // 3) Blit to the window, stretched by `scale`. Only the visible part is drawn: the padding around the buffer
        // and anything outside the bars is cut off by the scissor box.
        int backW = Gdx.graphics.getBackBufferWidth();
        int backH = Gdx.graphics.getBackBufferHeight();
        Gdx.gl.glViewport(0, 0, backW, backH);
        ScreenUtils.clear(BACKGROUND.r, BACKGROUND.g, BACKGROUND.b, 1f); // the bars are the background color too
        batch.getProjectionMatrix().setToOrtho2D(0, 0, screenW, screenH);
        batch.setColor(Color.WHITE);

        // The scissor box is in back-buffer pixels, which differ from window units on HiDPI screens
        float toBack = backW / (float) screenW;
        int clipX0 = Math.max(0, Math.round(visX * toBack));
        int clipY0 = Math.max(0, Math.round(visY * toBack));
        int clipX1 = Math.min(backW, Math.round((visX + visW) * toBack));
        int clipY1 = Math.min(backH, Math.round((visY + visH) * toBack));
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
        Gdx.gl.glScissor(clipX0, clipY0, Math.max(0, clipX1 - clipX0), Math.max(0, clipY1 - clipY0));

        // World through the tilt-shift filter (which also does the sharp-bilinear scaling)
        batch.setShader(tiltShift.getShader());
        batch.begin();
        tiltShift.setUniforms(fboW, fboH, cropV, scale);
        batch.draw(worldFbo.getColorBufferTexture(),
            blitX + offX, blitY + offY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.end();

        // UI on top, with the same sharp-bilinear scaling.
        batch.setShader(pixelUpscale.getShader());
        batch.begin();
        pixelUpscale.setUniforms(fboW, fboH, scale);
        batch.draw(uiFbo.getColorBufferTexture(),
            blitX, blitY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.end();
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        batch.setShader(null); // the world and UI passes next frame draw with the default shader

        // Fade in from black at the start of a level
        float fade = ending.getFadeAlpha();
        if (fade > 0f) {
            batch.begin();
            batch.setColor(0f, 0f, 0f, fade);
            batch.draw(black, 0, 0, screenW, screenH);
            batch.setColor(Color.WHITE);
            batch.end();
        }
    }

    private boolean isDeviceUnlocked() {
        return startLectern.getCurrentState() == Lectern.LecternState.EMPTY
            && endLectern.getCurrentState() != Lectern.LecternState.ACTIVATED;
    }

    /** Called by a lectern. Goes through here because the lecterns are made before the ending exists. */
    private void beginEnding() {
        ending.begin();
    }

    private void cameraShake() {
        Rumble.rumble(0.2f, 0.2f);
    }

    @Override
    public void resize(int width, int height) {
        if(width <= 0 || height <= 0) return;

        screenW = width;
        screenH = height;

        // The visible area is always baseH buffer pixels tall. Its width follows the window, between MIN_ASPECT
        // and MAX_ASPECT.
        int visBufW;
        if (width / (float) height < MIN_ASPECT) {
            // Narrower than the narrowest view: fit the width, bars above and below
            scale = width / (float) baseW;
            visBufW = baseW;
        } else {
            // Fit the height. Wider windows see more world at the sides; past MAX_ASPECT the rest is bars
            scale = height / (float) baseH;
            int maxW = even(Math.round(baseH * MAX_ASPECT));
            visBufW = Math.min(maxW, even((int) Math.ceil(width / scale)));
        }
        rebuildBuffers(visBufW + 2 * PAD, baseH + 2 * PAD);

        // The whole buffer, centered. The padding hangs off the edges of the visible part.
        blitW = fboW * scale;
        blitH = fboH * scale;
        // On whole window pixels, so at a whole-number scale the buffer pixels line up with the screen's and stay crisp
        blitX = Math.round((width - blitW) / 2f);
        blitY = Math.round((height - blitH) / 2f);

        // The part that is shown (the buffer minus its padding)
        visW = visBufW * scale;
        visH = baseH * scale;
        visX = blitX + PAD * scale;
        visY = blitY + PAD * scale;

        // Used by the tilt-shift shader so the focus band is centered on the visible part, not the buffer.
        cropV = PAD / (float) fboH;

        // Mouse input needs to know where the buffer is on screen (top-down y, like Gdx.input).
        shiftDeviceView.setScreenMapping(blitX, screenH - blitY - blitH, scale);
    }

    private static int even(int n) {
        return (n + 1) & ~1;
    }

    @Override
    public void pause() {
        // Invoked when your application is paused.
    }

    @Override
    public void resume() {
        // Invoked when your application is resumed after pause.
    }

    @Override
    public void hide() {
        // This method is called when another screen replaces this one.
    }

    @Override
    public void dispose() {
        // Destroy screen's assets here.
        worldFbo.dispose();
        uiFbo.dispose();
        tiltShift.dispose();
        pixelUpscale.dispose();
        endingView.dispose();
        debugView.dispose();
        shiftDeviceView.dispose();
        for (Texture t : textures) t.dispose();
    }
}
