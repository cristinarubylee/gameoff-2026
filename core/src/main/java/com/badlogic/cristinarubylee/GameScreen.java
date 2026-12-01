package com.badlogic.cristinarubylee;

import com.badlogic.cristinarubylee.levels.*;
import com.badlogic.cristinarubylee.models.*;
import com.badlogic.cristinarubylee.models.props.*;
import com.badlogic.cristinarubylee.views.*;
import com.badlogic.cristinarubylee.controllers.*;
import com.badlogic.cristinarubylee.util.*;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

/** One level being played (or the main menu over the first one). Builds the level, runs one frame of it, and draws it into the ScreenFrame. */
public class GameScreen implements Screen {
    private static final float PPU = Config.PIXELS_PER_UNIT;
    private static final float MENU_DIM = 0.45f; // main menu: how dark the world is (0 = not at all, 1 = black); eases to 0 as the camera centres
    private static final float MENU_SHIFT = 0.2f; // main menu: how far the camera is pulled left, as a fraction of the visible width
    private static final float DIM = 0.6f; // how dark everything is behind the pause menu and the notes
    private static final float MAX_DELTA = 0.1f;
    private static final int DEBUG_KEY = Input.Keys.PERIOD;

    private final GDXRoot root;
    private final Viewport viewport;
    private final ScreenFrame frame; // the buffers and the window
    private final CameraController cameraController;
    private boolean deviceWasOpen; // to play a sound when the shift device opens or closes

    // The level being played
    private final int levelIndex;
    private final LevelData level;

    // Models
    private final Player player;
    private final Inventory inventory; // starts with the story items from earlier levels
    private final Lectern startLectern, endLectern;

    // Views
    private final WorldView worldView;
    private final ShiftDeviceView shiftDeviceView;
    private final DebugView debugView;
    private final LevelCompleteView levelCompleteView;
    private final EndingSceneView endingSceneView; // null except in the last level
    private final InteractPopupView interactPopupView;
    private final InventoryView inventoryView;
    private final NotesView notesView;
    private final PauseView pauseView;
    private final SpeechBubbleView speechView;

    // Controllers
    private final RoomController roomController;
    private final RoomFader roomFader;
    private final PlayerController playerController;
    private final ShiftController shiftController;
    private final InteractionController interactionController;
    private final LevelTransitionController levelTransitionController;
    private final EndingSceneController endingScene; // null except in the last level, which ends with a scene instead of the text
    private final PowerController powerController;
    private final PauseController pause;
    private final SpeechController speech; // what the player says in this level
    private int lastChoiceUnder = -1; // the option of a question the mouse was on last frame
    private boolean speechActive; // the player is allowed to talk right now
    private int speechMoves; // rooms moved so far, to tell the speech when a new one has

    // The wake-up: null unless the player starts asleep (the main menu, or opening the first level). The menu view is null without the menu.
    private final MenuController menuController;
    private final MainMenuView menuView;

    public GameScreen(GDXRoot root, int levelIndex) {
        this(root, levelIndex, false);
    }

    /** menu: show the main menu over this level (the first one) instead of starting to play it. The first level always starts with the player asleep. */
    public GameScreen(GDXRoot root, int levelIndex, boolean menu) {
        this.root = root;
        this.levelIndex = levelIndex;
        this.inventory = root.getCarriedInto(levelIndex);
        this.level = root.getLevels().get(levelIndex);

        OrthographicCamera camera = new OrthographicCamera();
        viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
        cameraController = new CameraController(camera);

        pause = new PauseController(root::showSelector);
        player = LevelBuilder.player(level);
        LevelBuilder builder = new LevelBuilder(level, inventory);
        startLectern = builder.getStartLectern();
        endLectern = builder.getEndLectern();

        roomController = new RoomController(level.rows, level.cols, builder.getRooms(), player);
        roomFader = new RoomFader(roomController);
        roomFader.snap();
        playerController = new PlayerController(player, roomController);

        speech = new SpeechController("speech/level_" + (levelIndex + 1) + ".txt"); // before the props, because story props talk through it
        interactionController = new InteractionController(roomController, player); // before the props too: story props ask it for the grab animation
        builder.addProps(level, roomController, inventory, speech, interactionController);

        powerController = new PowerController(roomController, player, startLectern, endLectern);
        worldView = new WorldView(viewport, new GlowView(load("room/glow_halo.png"), load("room/glow_strip.png"), load("room/glow_cap.png"), roomController.getRooms(), powerController));
        debugView = new DebugView(viewport);
        shiftDeviceView = new ShiftDeviceView(roomController, powerController);
        shiftController = new ShiftController(roomController, shiftDeviceView);

        levelCompleteView = new LevelCompleteView();
        TiltShiftFilter tiltShift = Assets.tiltShift();
        tiltShift.resetDefaults(); // the filter is shared, and the last level may have left it mid-fade
        boolean lastLevel = levelIndex == root.getLevels().size - 1;
        levelTransitionController = new LevelTransitionController(player, roomController, shiftDeviceView, powerController, tiltShift, lastLevel, () -> root.nextLevel(levelIndex, inventory));
        endingScene = lastLevel ? new EndingSceneController(inventory, roomController, player, new TextureRegion(load("player/sleep.png")), () -> {
            root.completeLevel(levelIndex, inventory);
            root.showMenu();
        }) : null;
        endingSceneView = lastLevel ? new EndingSceneView(worldView, player, load("ending/background.png"), load("ending/foreground.png")) : null;
        endLectern.addTrigger(this::beginEnding);

        interactPopupView = new InteractPopupView(viewport, load("ui/interact_popup.png"));
        speechView = new SpeechBubbleView(viewport, player, speech, load("ui/speech_box.png"), load("ui/speech_tail.png"));

        inventoryView = new InventoryView(inventory, load("ui/speech_box.png"));
        notesView = new NotesView(inventory, load("ui/speech_box.png"));
        pauseView = new PauseView(load("ui/speech_box.png"), load("ui/icon_pause.png"), load("ui/icon_pause_hover.png"));
        // TODO: remove. Temporary, so the notes can be tried before the bottles are placed in the levels.
//        for (Inventory.Item item : Inventory.Item.values()) if (item.isNote()) inventory.add(item);
        startLectern.addTrigger(() -> {
            inventory.add(Inventory.Item.TABLET); // the device is in the bar once it has been picked up
            speech.trigger("device_picked_up");
        });

        if (menu || levelIndex == 0) {
            Texture sleep = loadOptional("player/sleep.png");
            if (sleep != null) player.setSleeping(new TextureRegion(sleep), loadOptional("ui/sleep_z.png"));
            levelTransitionController.skipIntro(); // the room is already in place behind the menu, or beside the sleeper
            if (menu) {
                Audio.playMusic(Config.MENU_MUSIC);
                menuView = new MainMenuView(loadOptional("ui/title.png"), ScreenFrame.PAD);
                menuController = new MenuController(root::showSelector, pause::openOptions, this::wake);
            } else {
                Audio.stopMusic(); // silent until the player wakes
                menuView = null;
                menuController = new MenuController(this::wake);
            }
        } else {
            menuView = null;
            menuController = null;
            Audio.play(Audio.INTRO_RISE);
            playGameMusic();
        }

        frame = new ScreenFrame(root.batch, viewport);
        fitBuffer();
    }

    /** The buffer is a new size: tell what is laid out in its pixels. */
    private void fitBuffer() {
        int w = frame.getBufferW(), h = frame.getBufferH();
        shiftDeviceView.resize(w / PPU, h / PPU, w, h);
        levelTransitionController.setViewHeight(h / PPU);
        if (menuView != null) menuView.setBufferSize(w, h);
    }

    /** The player wakes up and the level music begins. */
    private void wake() {
        player.wake();
        playGameMusic();
    }

    /** Every level starts the music again from the beginning, with the early, mid or late exploring song (see Config). */
    private void playGameMusic() {
        Audio.stopMusic();
        Audio.playMusic(Config.exploringMusicFor(levelIndex, Audio::musicExists));
    }

    /** A shared texture (loaded at start-up, or the first time it is asked for). It lives as long as the game, so it is not disposed with this screen. */
    private Texture load(String path) {
        return Assets.texture(path);
    }

    /** Like load, but returns null if the file isn't there. */
    private Texture loadOptional(String path) {
        return Assets.textureOrNull(path);
    }

    @Override
    public void show() {
        // Prepare your screen here.
    }

    @Override
    public void render(float delta) {
        delta = Math.min(delta, MAX_DELTA);
        boolean paused = pause.isOpen(); // the game stands still, also behind the main menu's options
        if (menuController != null && !paused) updateMenu(delta); // also after waking: the fade up from black may not be over
        boolean inMenu = menuController != null && menuController.isActive();
        boolean reading = notesView.isOpen(); // while the notes are read, the game stands still too
        if (paused) updatePause();
        else {
            handleInput(inMenu);
            if (!reading && !notesView.isOpen()) update(delta, inMenu);
        }
        draw(delta, inMenu);
    }

    /** Keys and clicks that act on the screen itself (the rest are read by the controllers and views they belong to). */
    private void handleInput(boolean inMenu) {
        boolean deviceUnlocked = isDeviceUnlocked();
        if (!deviceUnlocked && shiftDeviceView.isOpen()) shiftDeviceView.toggle();
        if (deviceUnlocked && levelTransitionController.isDeviceEnabled() && !notesView.isOpen() && (Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_LEFT) || Gdx.input.isKeyJustPressed(Input.Keys.SHIFT_RIGHT))) {
            shiftDeviceView.toggle();
        }

        if (!inMenu && !notesView.isOpen() && Gdx.input.isKeyJustPressed(Input.Keys.R)) {
            root.playLevel(levelIndex); // start the level over
        }

        notesView.update();
        if (!inMenu && Gdx.input.justTouched()) {
            if (pauseView.isOverButton(frame.mouseX(), frame.mouseY())) {
                if (notesView.isOpen()) notesView.toggle();
                pause.open();
            } else if (notesView.isOpen() ? !notesView.isOver(frame.mouseX(), frame.mouseY()) : levelTransitionController.isPlaying() && inventoryView.isOverNotes()) {
                notesView.toggle(); // opened from the notes slot, closed by a click outside the box
            }
        }

        if (Gdx.input.isKeyJustPressed(Input.Keys.P)) {
            Rumble.rumble(0.2f, 0.2f);
        }

        if (Gdx.input.isKeyJustPressed(DEBUG_KEY)) {
            debugView.toggle();
        }
    }

    /** Works out which row of the pause menu the mouse is on, and the slider if it is on one, and lets the menu react. */
    private void updatePause() {
        float mx = frame.mouseX(), my = frame.mouseY();
        if (Gdx.input.justTouched() && pauseView.isOverButton(mx, my) && !(menuController != null && menuController.isActive())) {
            pause.closeAll(); // the pause button again
            return;
        }
        int under = pauseView.rowAt(mx, my);
        float drag = Gdx.input.isTouched() ? pauseView.sliderAt(mx, my) : -1f;
        boolean moved = Gdx.input.getDeltaX() != 0 || Gdx.input.getDeltaY() != 0; // a resting mouse doesn't override the keys
        pause.update(moved || drag >= 0 ? under : -1, Gdx.input.justTouched() ? under : -1, drag);
    }

    /** Moves everything on by one frame. */
    private void update(float delta, boolean inMenu) {
        shiftController.update();
        if (shiftController.takeLockedTry()) speech.trigger("tile_locked");
        updateSpeech(delta, inMenu);

        boolean playing = levelTransitionController.isPlaying();
        boolean canWalk = (playing || endingScene != null && endingScene.canWalk()) && !inMenu && speech.canMove() && !roomController.isBusy();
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
        if (endingScene != null && levelTransitionController.isCutscene()) endingScene.update(delta, endingSceneView.isPlayerOffscreen());

        // The player is lifted with the room it stands in
        Room here = roomController.getPlayerRoom();
        player.setLift(here != null ? here.getLiftX() : 0f, here != null ? here.getLiftY() : 0f);

        if (!levelTransitionController.isCameraFrozen()) cameraController.follow(delta, player, here); // once frozen, the camera stays where it is
        // The menu pulls the camera left, so the room lands on the right of the screen. While the room rises, the ending uses the rumble for the room instead of the camera.
        float pan = menuController != null ? menuController.getPanShift() * frame.getVisibleW() / PPU * MENU_SHIFT : 0f;
        cameraController.place(delta, !levelTransitionController.isRising(), pan);
    }

    private void draw(float delta, boolean inMenu) {
        // 1) World into its low-res buffer.
        frame.beginWorld();
        worldView.render(root.batch, roomController.getRooms(), player);
        debugView.render(roomController.getRooms(), player);
        frame.end();

        // 2) The popups, shifted with the world when blitted so they don't wobble.
        frame.beginOverlay();
        interactPopupView.render(root.batch, interactionController.getPrompted(), delta);
        speechView.render(root.batch, delta, speechActive);
        frame.end();

        // 3) The UI.
        int w = frame.getBufferW(), h = frame.getBufferH();
        boolean still = pause.isOpen() || notesView.isOpen();
        frame.beginUi();
        shiftDeviceView.render(player);
        if (menuView != null && inMenu) menuView.render(root.batch, w, h, menuController.getUiAlpha(), menuController.getSelected());
        if (endingScene != null) endingSceneView.render(root.batch, w, h, endingScene);
        levelCompleteView.render(root.batch, w, h, levelTransitionController.getTextAlpha());
        inventoryView.render(root.batch, delta, w, h, ScreenFrame.PAD, frame.getVisibleW(), frame.getVisibleH(), !inMenu && levelTransitionController.isPlaying(), still ? -1f : frame.mouseX(), still ? -1f : frame.mouseY()); // nothing is hovered while paused or reading
        frame.end();

        // 3b) The notes and the pause menu, over the dimmed screen.
        frame.beginTop();
        notesView.render(root.batch, delta, w, h, ScreenFrame.PAD, frame.getVisibleW(), frame.getVisibleH());
        pauseView.render(root.batch, delta, w, h, ScreenFrame.PAD, frame.getVisibleW(), frame.getVisibleH(), pause, !inMenu && levelTransitionController.isPlaying(), frame.mouseX(), frame.mouseY()); // slides in with the inventory bar
        frame.end();

        // 4) To the window. The main menu darkens the world only, so the title and buttons stay bright.
        frame.blit(cameraController.getSubX(), cameraController.getSubY(), menuController != null ? MENU_DIM * menuController.getPanShift() : 0f, Math.max(pause.isOpen() ? DIM : 0f, DIM * notesView.getAlpha()));

        // Fade to or from black, over everything
        float fade = levelTransitionController.getFadeAlpha();
        if (menuController != null) fade = Math.max(fade, menuController.getBlackAlpha());
        if (endingScene != null) fade = Math.max(fade, endingScene.getBlackAlpha());
        frame.fade(fade);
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
        int under = speechView.optionAt(frame.mouseX(), frame.mouseY());
        boolean moved = under != lastChoiceUnder; // a resting mouse doesn't override the keys
        lastChoiceUnder = under;
        speech.answer(moved ? under : -1, Gdx.input.justTouched() ? under : -1);
        speech.update(delta);
    }

    /** Works out which menu button the mouse is on and lets the menu react. */
    private void updateMenu(float delta) {
        int under = menuView != null ? menuView.buttonAt(frame.mouseX(), frame.mouseY()) : -1;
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

    @Override
    public void resize(int width, int height) {
        if (width <= 0 || height <= 0) return;
        frame.resize(width, height);
        fitBuffer();
        // Mouse input in the device needs to know where the buffer is on screen (top-down y, like Gdx.input).
        shiftDeviceView.setScreenMapping(frame.getBlitX(), frame.getBlitTopY(), frame.getScale());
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
        frame.dispose();
        levelCompleteView.dispose();
        inventoryView.dispose();
        notesView.dispose();
        pauseView.dispose();
        speechView.dispose();
        if (menuView != null) menuView.dispose();
        debugView.dispose();
        shiftDeviceView.dispose();
    }
}
