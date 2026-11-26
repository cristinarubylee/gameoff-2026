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
import com.badlogic.gdx.graphics.g2d.TextureRegion;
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
    private boolean deviceWasOpen; // to play a sound when the shift device opens or closes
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
    private static final float MENU_DIM = 0.45f; // main menu: how dark the world is (0 = not at all, 1 = black); eases to 0 as the camera centres
    private static final float MENU_SHIFT = 0.2f; // main menu: how far the camera is pulled left, as a fraction of the visible width
    private final int baseW, baseH; // narrowest visible area (MIN_ASPECT) and its height, in pixels
    private FrameBuffer worldFbo;
    private FrameBuffer overlayFbo; // the popups: not blurred, but shifted with the world so they stay glued to it
    private FrameBuffer uiFbo;
    private int visBufW; // width of the visible area in buffer pixels
    private int fboW, fboH; // current buffer size in pixels, including PAD on every side
    private int screenW, screenH; // window size in pixels
    private float mouseBufX, mouseBufY; // the mouse in buffer pixels, y up
    private float scale = 1f; // window pixels per buffer pixel (usually fractional)
    private float blitX, blitY, blitW, blitH; // where the whole buffer lands on screen (x/y can be negative = cropped)
    private float visX, visY, visW, visH; // the part of it that is shown, on screen
    private float cropV = 0f; // fraction of buffer height that is PAD, off each of the top and bottom

    // Shared by every screen and made at start-up (see Assets): do not dispose them here
    private final TiltShiftFilter tiltShift = Assets.tiltShift();
    private final PixelUpscaleFilter pixelUpscale = Assets.pixelUpscale();

    private static final int DEBUG_KEY = Input.Keys.PERIOD;

    // The level being played
    private final int levelIndex;
    private final LevelData level;
    private final int rows, cols;
    private final Texture black = Assets.black(); // 1x1, stretched over the window to fade the screen in from black

    // Models
    private final Player player;
    private Array<Room> rooms = new Array<>();

    // Views
    private final WorldView worldView;
    private final ShiftDeviceView shiftDeviceView;
    private final DebugView debugView;
    private final EndingView endingView;
    private final InteractPopupView interactPopupView;
    private final InventoryView inventoryView;
    private final Inventory inventory; // starts with the story items from earlier levels
    private final SpeechController speech; // what the player says in this level
    private final SpeechBubbleView speechView;
    private int lastChoiceUnder = -1; // the option of a question the mouse was on last frame
    private boolean speechActive; // the player is allowed to talk right now
    private int speechMoves; // rooms moved so far, to tell the speech when a new one has

    // Controllers
    private final RoomController roomController;
    private final RoomFader roomFader;
    private final PlayerController playerController;
    private final ShiftController shiftController;
    private final InteractionController interactionController;
    private final LevelTransitionController levelTransitionController;
    private final PowerController powerController;
    private Lectern startLectern, endLectern;

    // Main menu: null unless this screen was made as the menu, which is the first level with the player asleep
    private final MenuController menuController;
    private final MainMenuView menuView;

    public GameScreen(GDXRoot root, int levelIndex) {
        this(root, levelIndex, false);
    }

    /** menu: show the main menu over this level (the first one) instead of starting to play it. */
    public GameScreen(GDXRoot root, int levelIndex, boolean menu) {
        this.root = root;
        this.levelIndex = levelIndex;
        this.inventory = new Inventory(root.getCarried());
        this.level = root.getLevels().get(levelIndex);
        this.rows = level.rows;
        this.cols = level.cols;

        visBufW = baseW = Math.round(Config.WORLD_WIDTH * PPU);
        baseH = Math.round(Config.WORLD_HEIGHT * PPU);

        camera = new OrthographicCamera();
        viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
        batch = root.batch;

        HashMap<String, Spritesheet> playerSpritesheets = getStringSpritesheetHashMap();
        player = new Player(level.startX - 0.25f, level.startY - 0.25f, playerSpritesheets);

        Texture[][] walls = new Texture[][]{{load("room/walls_0_0.png"), load("room/walls_0_1.png")}, {load("room/walls_1_0.png"), load("room/walls_1_1.png")}};
        Spritesheet leftGate = new Spritesheet(load("room/left_gate.png"), 1, 55, 0f);
        Spritesheet rightGate = new Spritesheet(load("room/right_gate.png"), 1, 55, 0f);
        Spritesheet[] doorLeft = new Spritesheet[Key.KeyType.values().length], doorRight = new Spritesheet[doorLeft.length];
        for (Key.KeyType k : Key.KeyType.values()) {
            doorLeft[k.ordinal()] = new Spritesheet(load("room/left_" + k.shape + "_door.png"), 1, Room.DOOR_FRAMES, 0f);
            doorRight[k.ordinal()] = new Spritesheet(load("room/right_" + k.shape + "_door.png"), 1, Room.DOOR_FRAMES, 0f);
        }
        RoomArt art = new RoomArt(load("room/floor.png"), walls, leftGate, rightGate, doorLeft, doorRight);
        Texture lectern = load("room/props/lectern.png");
        Spritesheet tablet = new Spritesheet(load("room/props/tablet.png"), 1, 16, 0.15f);
        Texture runes = load("room/props/lectern_runes.png");

        for (int r = 0; r < rows; r++) {
            for (int c = 0; c < cols; c++) {
                LevelData.RoomDef def = level.cells[r][c];
                if (def == null) continue;

                Room room = new Room(r, c, art, def.type, def.wallX, def.wallY, def.keyX, def.keyY, def.getConnectors());
                if (def.wallX == Room.WallState.KEYED_DOOR) room.add(new KeyedDoor(Room.WALL_X, def.keyX, inventory));
                if (def.wallY == Room.WallState.KEYED_DOOR) room.add(new KeyedDoor(Room.WALL_Y, def.keyY, inventory));

                switch (def.type) {
                    case START, UNMOVABLE_START -> {
                        startLectern = new Lectern(2, 2, lectern, tablet, runes, Lectern.LecternState.HOLDING);
                        room.add(startLectern);
                    }
                    case END, UNMOVABLE_END -> {
                        endLectern = new Lectern(2, 2, lectern, tablet, runes, Lectern.LecternState.DORMANT);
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

        speech = new SpeechController("speech/level_" + (levelIndex + 1) + ".txt"); // before the props, because story props talk through it
        interactionController = new InteractionController(roomController, player); // before the props too: story props ask it for the grab animation
        for (LevelData.Prop p : level.props) {
            Room room = roomController.get(p.roomX, p.roomY);
            if (p.type.equals("key")) room.add(new Key((int) p.tileX, (int) p.tileY, load("room/props/key_" + p.key.shape + ".png"), p.key, inventory));
            else if (p.type.equals("rotator")) room.add(new Rotator((int) p.tileX, (int) p.tileY, new Spritesheet(load("room/props/rotator.png"), 1, 4, 0f)));
            else if (p.type.equals("story")) room.add(p.story.wall() == 0 ? new StoryProp(p.tileX, p.tileY, p.story, speech, inventory, interactionController::grab)
                : new WallStoryProp(p.story, speech, inventory, interactionController::grab));
        }

        powerController = new PowerController(roomController, player, startLectern, endLectern);
        worldView = new WorldView(viewport, new GlowView(load("room/glow_halo.png"), load("room/glow_strip.png"), load("room/glow_cap.png"), roomController.getRooms(), powerController));
        debugView = new DebugView(viewport);
        shiftDeviceView = new ShiftDeviceView(roomController, powerController);
        shiftController = new ShiftController(roomController, shiftDeviceView);

        endingView = new EndingView();
        tiltShift.resetDefaults(); // the filter is shared, and the last level may have left it mid-fade
        levelTransitionController = new LevelTransitionController(player, roomController, shiftDeviceView, powerController, tiltShift, () -> root.nextLevel(levelIndex, inventory));
        endLectern.addTrigger(this::beginEnding);

        interactPopupView = new InteractPopupView(viewport, load("ui/interact_popup.png"));
        speechView = new SpeechBubbleView(viewport, player, speech, load("ui/speech_box.png"), load("ui/speech_tail.png"));

        inventoryView = new InventoryView(inventory, load("ui/speech_box.png"));
        startLectern.addTrigger(() -> {
            inventory.add(Inventory.Item.TABLET); // the device is in the bar once it has been picked up
            speech.trigger("device_picked_up");
        });

        if (menu) {
            // The player starts asleep. Without the image they simply start out idle.
            Texture sleep = loadOptional("player/sleep.png");
            if (sleep != null) player.setSleeping(new TextureRegion(sleep), loadOptional("ui/sleep_z.png"));
            levelTransitionController.skipIntro(); // the room is already in place behind the menu
            Audio.playMusic(Audio.MENU_INTRO, Audio.MENU_LOOP, 0.6f, 2f);
            menuView = new MainMenuView(loadOptional("ui/title.png"), PAD);
            menuController = new MenuController(root::showSelector, this::openOptions, this::wake);
        } else {
            menuView = null;
            menuController = null;
            Audio.play(Audio.INTRO_RISE);
            playGameMusic();
        }

        rebuildBuffers(baseW + 2 * PAD, baseH + 2 * PAD); // until the first resize() says otherwise
    }

    /** The player wakes up and the level music begins. */
    private void wake() {
        player.wake();
        playGameMusic();
    }

    /** Every level starts the music again from the beginning. */
    private void playGameMusic() {
        Audio.stopMusic();
        Audio.playMusic(Audio.EXPLORING_INTRO, Audio.EXPLORING_LOOP, 0.7f, 30f);
    }

    private void openOptions() {
        Gdx.app.log("GameScreen", "Options pressed: there is no options screen yet");
    }

    /** A shared texture (loaded at start-up, or the first time it is asked for). It lives as long as the game, so it is not disposed with this screen. */
    private Texture load(String path) {
        return Assets.texture(path);
    }

    /** Like load, but returns null if the file isn't there. */
    private Texture loadOptional(String path) {
        return Assets.textureOrNull(path);
    }

    private HashMap<String, Spritesheet> getStringSpritesheetHashMap() {
        HashMap<String, Spritesheet> playerSpritesheets = new HashMap<>();
        playerSpritesheets.put("walking", new Spritesheet(load("player/walk.png"), 5, 4, 0.15f));
        playerSpritesheets.put("idle", new Spritesheet(load("player/idle.png"), 5, 4, 0.3f));
        playerSpritesheets.put("interact", new Spritesheet(load("player/interact.png"), 5, 4, 0.25f));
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
        if (overlayFbo != null) overlayFbo.dispose();
        if (uiFbo != null) uiFbo.dispose();

        fboW = w;
        fboH = h;

        worldFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        // Linear: the tilt-shift blur needs it. The shader picks UVs itself (sharp bilinear) to keep the sharp band crisp.
        worldFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        overlayFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        overlayFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear); // like the UI buffer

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
        levelTransitionController.setViewHeight(worldH);
        if (menuView != null) menuView.setBufferSize(w, h);
    }

    @Override
    public void show() {
        // Prepare your screen here.
    }

    @Override
    public void render(float delta) {
        // Draw your screen here. "delta" is the time since last render in seconds.
        if (menuController != null && menuController.isActive()) updateMenu(delta);
        boolean inMenu = menuController != null && menuController.isActive();

        boolean deviceUnlocked = isDeviceUnlocked();
        if (!deviceUnlocked && shiftDeviceView.isOpen()) shiftDeviceView.toggle();
        updateMouse();
        if (deviceUnlocked && levelTransitionController.isDeviceEnabled() && (Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_RIGHT))) {
            shiftDeviceView.toggle();
        }

        if (!inMenu && Gdx.input.isKeyJustPressed(Input.Keys.R)) {
            root.playLevel(levelIndex); // start the level over
        }

        if (!inMenu && Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) && !shiftDeviceView.isOpen()) { // Escape also cancels in the device
            root.showSelector();
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.P)) {
            cameraShake();
        }

        if (Gdx.input.isKeyJustPressed(DEBUG_KEY)) {
            debugView.toggle();
        }

        shiftController.update();
        if (shiftController.takeLockedTry()) speech.trigger("tile_locked");
        updateSpeech(delta, inMenu);

        boolean playing = levelTransitionController.isPlaying();
        boolean canWalk = playing && !inMenu && speech.canMove() && !roomController.isBusy();
        playerController.update(delta, canWalk);

        interactionController.update(playing && !inMenu);

        roomController.update(delta);
        Audio.setListener(player.getGridX(), player.getGridY());
        powerController.update(delta);
        if (levelTransitionController.fadesRooms()) roomFader.update(delta); // once the room rises, the other rooms stay as they are
        shiftDeviceView.update(delta);
        if (shiftDeviceView.isOpen() != deviceWasOpen) {
            deviceWasOpen = shiftDeviceView.isOpen();
            Audio.play(deviceWasOpen ? Audio.DEVICE_OPEN : Audio.DEVICE_CLOSE);
            speech.trigger(deviceWasOpen ? "device_opened" : "device_closed");
        }
        levelTransitionController.update(delta);

        // The player is lifted with the room it stands in
        Room here = roomController.getPlayerRoom();
        player.setLift(here != null ? here.getLiftX() : 0f, here != null ? here.getLiftY() : 0f);

        // Shake offset for this frame. While the room rises, the ending uses the rumble for the room instead.
        float shakeX = 0f, shakeY = 0f;
        if (!levelTransitionController.isRising() && Rumble.getRumbleTimeLeft() > 0) {
            Rumble.tick(delta);
            shakeX = Rumble.getPos().x;
            shakeY = Rumble.getPos().y;
        }

        // Camera aimed towards rooms with slight player pull
        if (!levelTransitionController.isCameraFrozen()) { // once frozen, the camera stays where it is
            Room r = roomController.getPlayerRoom();
            float roomX = r != null ? Room.worldX(r.getGridX(), r.getGridY()) : 0f;
            float roomY = r != null ? Room.worldY(r.getGridX(), r.getGridY()) : 0f;
            float px = player.getWorldX();
            float py = player.getWorldY() + Player.getSpriteHeight() / 2f;
            boolean playerRoomSliding = r == null || r.isSliding();

            float tx, ty;
            if (playerRoomSliding) {
                tx = px;
                ty = py;
            } else {
                tx = roomX + (px - roomX) * CAM_PULL;
                ty = roomY + (py - roomY) * CAM_PULL;
            }

            if (!cameraInitialized) { // start exactly where the camera will settle, so nothing moves at the start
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
        float menuShift = menuController != null ? menuController.getPanShift() * visBufW / PPU * MENU_SHIFT : 0f;
        float finalX = camX + shakeX - menuShift; // pulled left, so the room lands on the right of the screen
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

        // 2) The popups into their own buffer, on a transparent background: they skip the tilt-shift blur, but are placed
        // with the world camera and shifted by the same sub-pixel offset as the world when blitted, so they don't wobble.
        overlayFbo.begin();
        ScreenUtils.clear(0, 0, 0, 0);
        Gdx.gl.glViewport(0, 0, fboW, fboH);
        interactPopupView.render(batch, interactionController.getPrompted(), delta);
        speechView.render(batch, delta, speechActive);
        overlayFbo.end();

        // 3) Shift device into its own buffer, on a transparent background.
        uiFbo.begin();
        ScreenUtils.clear(0, 0, 0, 0);
        shiftDeviceView.render(player);
        if (menuView != null && inMenu) menuView.render(batch, fboW, fboH, menuController.getUiAlpha(), menuController.getSelected());
        endingView.render(batch, fboW, fboH, levelTransitionController.getTextAlpha());
        inventoryView.render(batch, delta, fboW, fboH, PAD, visBufW, baseH, !inMenu && levelTransitionController.isPlaying(), mouseBufX, mouseBufY);
        uiFbo.end();

        // 4) Blit to the window, stretched by `scale`. Only the visible part is drawn: the padding around the buffer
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

        // Main menu: darken the world only, so the title and buttons (drawn next) stay bright
        if (menuController != null && menuController.getPanShift() > 0f) {
            batch.setShader(null); // plain colour, not the tilt-shift
            batch.begin();
            batch.setColor(0f, 0f, 0f, MENU_DIM * menuController.getPanShift());
            batch.draw(black, visX, visY, visW, visH);
            batch.setColor(Color.WHITE);
            batch.end();
        }

        // Popups, then the UI, on top, with the same sharp-bilinear scaling. The popups move with the world; the UI stays put.
        batch.setShader(pixelUpscale.getShader());
        batch.begin();
        pixelUpscale.setUniforms(fboW, fboH, scale);
        batch.draw(overlayFbo.getColorBufferTexture(),
            blitX + offX, blitY + offY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.draw(uiFbo.getColorBufferTexture(),
            blitX, blitY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.end();
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        batch.setShader(null); // the world and UI passes next frame draw with the default shader

        // Fade in from black at the start of a level
        float fade = levelTransitionController.getFadeAlpha();
        if (menuController != null) fade = Math.max(fade, menuController.getBlackAlpha());
        if (fade > 0f) {
            batch.begin();
            batch.setColor(0f, 0f, 0f, fade);
            batch.draw(black, 0, 0, screenW, screenH);
            batch.setColor(Color.WHITE);
            batch.end();
        }
    }

    /** Works out where the mouse is, in buffer pixels. */
    private void updateMouse() {
        mouseBufX = (Gdx.input.getX() - blitX) / scale;
        mouseBufY = fboH - (Gdx.input.getY() - (screenH - blitY - blitH)) / scale; // the window's y is measured from the top
    }

    /** Tells the speech what has happened and lets it run. The script decides what the player says (assets/speech). */
    private void updateSpeech(float delta, boolean inMenu) {
        speechActive = !inMenu && levelTransitionController.isPlaying();
        if (!speechActive) return;
        speech.trigger("level_start"); // does nothing after the first time
        if (roomController.getMoveCount() != speechMoves) {
            speechMoves = roomController.getMoveCount();
            speech.trigger("room_moved");
        }
        boolean click = !shiftDeviceView.isOpen() && Gdx.input.isButtonJustPressed(Input.Buttons.LEFT);
        if (click || Gdx.input.isKeyJustPressed(Input.Keys.ENTER)) speech.skip(); // a click or Enter hurries the player along
        int under = speechView.optionAt(mouseBufX, mouseBufY);
        boolean moved = under != lastChoiceUnder; // a resting mouse doesn't override the keys
        lastChoiceUnder = under;
        speech.answer(moved ? under : -1, Gdx.input.justTouched() ? under : -1);
        speech.update(delta);
    }

    /** Works out which menu button the mouse is on and lets the menu react. */
    private void updateMenu(float delta) {
        // Window pixels to buffer pixels, y up (the window's y is measured from the top)
        float bx = (Gdx.input.getX() - blitX) / scale;
        float byFromTop = (Gdx.input.getY() - (screenH - blitY - blitH)) / scale;
        int under = menuView.buttonAt(bx, fboH - byFromTop);
        boolean moved = Gdx.input.getDeltaX() != 0 || Gdx.input.getDeltaY() != 0; // a resting mouse doesn't override the keys
        menuController.update(delta, moved ? under : -1, Gdx.input.justTouched() ? under : -1);
    }

    private boolean isDeviceUnlocked() {
        return startLectern.getCurrentState() == Lectern.LecternState.EMPTY
            && endLectern.getCurrentState() != Lectern.LecternState.ACTIVATED;
    }

    /** Called by a lectern. Goes through here because the lecterns are made before the ending exists. */
    private void beginEnding() {
        levelTransitionController.begin();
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
        Audio.stopLoops();
        // Destroy screen's assets here.
        worldFbo.dispose();
        overlayFbo.dispose();
        uiFbo.dispose();
        endingView.dispose();
        inventoryView.dispose();
        speechView.dispose();
        if (menuView != null) menuView.dispose();
        debugView.dispose();
        shiftDeviceView.dispose();
    }
}
