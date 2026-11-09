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
    private static final float CAM_PULL = 0.85f; // 0 = locked to room center, 1 = locked to the player
    private static final float CAM_SMOOTH = 2f; // higher = snappier, lower = floatier

    private final Viewport viewport;

    // Pixel-perfect rendering with two off-screen buffers (1 buffer pixel = 1 sprite pixel)
    // Both are blitted at an integer scale and resized with the window so they fill the screen
    private static final float PPU = Config.PIXELS_PER_UNIT;
    private final int baseW, baseH; // minimum visible area, in pixels
    private FrameBuffer worldFbo;
    private FrameBuffer uiFbo;
    private int fboW, fboH; // current buffer size in pixels
    private int screenW, screenH; // window size in pixels
    private int scale = 1; // integer window pixels per buffer pixel
    private int blitX, blitY, blitW, blitH; // where the buffers land on screen (x/y may be slightly negative = cropped)
    private float cropV = 0f; // fraction of buffer height cropped off the top and bottom of the window

    private final TiltShiftFilter tiltShift = new TiltShiftFilter();

    private static final int DEBUG_KEY = Input.Keys.SPACE;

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
        player = new Player(level.startX, level.startY, playerSpritesheets);

        Texture walls = load("walls.png");
        Texture floor = load("floor.png");
        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                Room.RoomType type = level.cells[r][c];
                if (type != null) rooms.add(new Room(r, c, walls, floor, type));
            }
        }

        roomController = new RoomController(rows, cols, rooms, player);
        roomFader = new RoomFader(roomController);
        roomFader.snap();
        playerController = new PlayerController(player, roomController);

        Texture lectern = load("lectern.png");
        for (LevelData.Prop p : level.props) {
            Room room = roomController.get(p.roomX, p.roomY);
            if (p.type.equals("lectern")) {
                Lectern l = new Lectern(p.tileX, p.tileY, lectern);
                l.addTrigger(this::beginEnding); // every lectern ends the level
                room.add(l);
            }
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
        ending = new LevelTransitionController(player, roomController, shiftDeviceView, tiltShift, () -> root.nextLevel(levelIndex));

        rebuildBuffers(baseW, baseH);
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
        // Linear: the tilt-shift blur needs it. The shader snaps UVs itself to keep the sharp band crisp.
        worldFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        uiFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        uiFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);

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
        if (ending.isDeviceEnabled() && (Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_RIGHT))) {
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
            float tx = playerRoomSliding ? px : roomX + (px - roomX) * CAM_PULL;
            float ty = playerRoomSliding ? py : roomY + (py - roomY) * CAM_PULL;
            if (!cameraInitialized) { // start on the target instead of swooping in
                camX = tx;
                camY = ty;
                lastPx = px;
                lastPy = py;
                cameraInitialized = true;
            }
            if (playerRoomSliding) {
                // ride along: move the camera by exactly what the player moved this frame
                camX += px - lastPx;
                camY += py - lastPy;
            } else {
                // frame-rate independent exponential smoothing
                float k = 1f - (float) Math.exp(-CAM_SMOOTH * delta);
                camX += (tx - camX) * k;
                camY += (ty - camY) * k;
            }
            lastPx = px;
            lastPy = py;
        }

        // Apply the shake on top, only for drawing
        float finalX = camX + shakeX;
        float finalY = camY + shakeY;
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
        ScreenUtils.clear(0.1f, 0.1f, 0, 1); // keep alpha at 1
        worldView.render(batch, roomController.getRooms(), player);
        debugView.render(roomController.getRooms(), player);
        worldFbo.end();

        // 2) Shift device into its own buffer, on a transparent background.
        uiFbo.begin();
        ScreenUtils.clear(0, 0, 0, 0);
        shiftDeviceView.render(player);
        endingView.render(batch, fboW, fboH, ending.getTextAlpha());
        uiFbo.end();

        // 3) Blit to the window at an integer scale: world through the tilt-shift filter
        Gdx.gl.glViewport(0, 0, Gdx.graphics.getBackBufferWidth(), Gdx.graphics.getBackBufferHeight());
        ScreenUtils.clear(0, 0, 0, 1);
        batch.getProjectionMatrix().setToOrtho2D(0, 0, screenW, screenH);
        batch.setColor(Color.WHITE);

        batch.setShader(tiltShift.getShader());
        batch.begin();
        tiltShift.setUniforms(fboW, fboH, cropV);
        batch.draw(worldFbo.getColorBufferTexture(),
            blitX + offX, blitY + offY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.end();

        // UI on top, unfiltered.
        batch.setShader(null);
        batch.begin();
        batch.draw(uiFbo.getColorBufferTexture(),
            blitX, blitY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);

        // Fade in from black at the start of a level
        float fade = ending.getFadeAlpha();
        if (fade > 0f) {
            batch.setColor(0f, 0f, 0f, fade);
            batch.draw(black, 0, 0, screenW, screenH);
            batch.setColor(Color.WHITE);
        }
        batch.end();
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

        scale = Math.max(1, Math.min(width / baseW, height / baseH));
        int w = even((int) Math.ceil(width / (float) scale)) + 2;
        int h = even((int) Math.ceil(height / (float) scale)) + 2;
        rebuildBuffers(w, h);

        // The buffers can overshoot the window by a few pixels; they're centered and the overflow is cropped.
        blitW = fboW * scale;
        blitH = fboH * scale;
        blitX = (width - blitW) / 2;
        blitY = (height - blitH) / 2;

        // Used by the tilt-shift shader so the focus band is centered on the visible window, not the buffer.
        cropV = Math.max(0f, (blitH - height) / 2f) / blitH;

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
        endingView.dispose();
        debugView.dispose();
        shiftDeviceView.dispose();
        for (Texture t : textures) t.dispose();
    }
}
