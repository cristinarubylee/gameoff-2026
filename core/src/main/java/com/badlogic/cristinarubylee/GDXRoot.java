package com.badlogic.cristinarubylee;

import com.badlogic.cristinarubylee.levels.LevelData;
import com.badlogic.cristinarubylee.levels.LevelLoader;
import com.badlogic.cristinarubylee.levels.StoryLoader;
import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.models.props.StoryProp.StoryType;
import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.PixelFont;
import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectMap;
import com.badlogic.gdx.utils.Queue;

/** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
public class GDXRoot extends Game {
    private static final int SELECTOR = -1;
    private static final int NOTHING = -2;
    private static final int MENU = -3;

    public SpriteBatch batch;
    private ObjectMap<String, StoryType> stories; // the kinds of story prop a level can place
    private Array<LevelData> levels;
    private int lastLevel = 0; // the level the selector highlights
    private static final String PROGRESS = "cristinarubylee_progress"; // saved between runs
    private Preferences progress;
    private int unlocked = -1; // the highest level index that can be played (loaded the first time it is needed)
    private final ObjectMap<Inventory.Item, Integer> found = new ObjectMap<>();
    private boolean foundLoaded;
    private int pending = NOTHING; // screen change asked for during a frame, done before the next one

    // Start-up work, in small steps. The web launcher runs them behind the TeaVM loading screen (BootPreloadListener
    // calls runBootStep); create() does whatever is left, so the game also starts without that listener, just with a pause.
    private final Queue<Runnable> startup = new Queue<>();
    private int startupTotal = -1; // -1: the steps have not been queued yet

    private int needAssets; // how many steps at the end of the queue need the downloaded assets (the ones before them don't)

    private void queueBoot() {
        if (startupTotal >= 0) return;
        // First the steps that need no files, only GL. A launcher can run these while the assets are still downloading.
        startup.addLast(() -> { if (batch == null) batch = new SpriteBatch(); });
        startup.addLast(Assets::tiltShift);
        startup.addLast(Assets::pixelUpscale);
        startup.addLast(Assets::shapeShader);
        startup.addLast(Assets::black);
        startup.addLast(() -> Assets.warmUp(batch)); // draws through every shader so the driver compiles them now
        int independent = startup.size;
        // Then the steps that read files, shared by every screen (see Assets) so levels open without a pause
        startup.addLast(() -> {
            stories = StoryLoader.loadAll(); // before the levels, which name them
            for (StoryType story : stories.values()) {
                Assets.texture(story.before().art());
                if (story.after() != null) Assets.texture(story.after().art());
            }
        });
        startup.addLast(() -> levels = LevelLoader.loadAll(stories));
        startup.addLast(Audio::init);
        for (String path : Assets.FILEPATHS) startup.addLast(() -> Assets.texture(path));
        for (Inventory.Item item : Inventory.Item.values()) startup.addLast(() -> Assets.texture(item.iconPath));
        startup.addLast(() -> PixelFont.create().dispose()); // loads the font's page into Assets
        startup.addLast(() -> Audio.preloadMusic(Config.exploringMusicFor(0, Audio::musicExists))); // for when the player wakes in the first level
        startupTotal = startup.size;
        needAssets = startupTotal - independent;
    }

    /**
     * True while steps are left that can run now. Before the assets have downloaded (assetsReady false) only the steps
     * that need no files count.
     */
    public boolean bootPending(boolean assetsReady) {
        queueBoot();
        return startup.size > (assetsReady ? 0 : needAssets);
    }

    /** True while any start-up step is left. */
    public boolean bootPending() {
        return bootPending(true);
    }

    /**
     * Runs the next start-up step if it can run now (see bootPending). They need libGDX to be running. A launcher can call
     * this from its own loading screen until nothing is pending; otherwise create() and render() do the work.
     */
    public void runBootStep(boolean assetsReady) {
        if (!bootPending(assetsReady)) return;
        int step = startupTotal - startup.size + 1;
        Runnable r = startup.removeFirst();
        try {
            r.run();
        } catch (Throwable e) {
            // An exception here would stop the loading screen's render loop and freeze it, so log it and carry on.
            // Look for "Boot step N failed" in the browser console: N counts from 1 in the order of queueBoot().
            Gdx.app.error("Boot", "Boot step " + step + " of " + startupTotal + " failed", e);
        }
    }

    @Override
    public void create() {
        queueBoot();
        if (batch == null) batch = new SpriteBatch();
        while (bootPending()) runBootStep(true); // normally the loading screen already did all of it
        setScreen(new GameScreen(this, 0, true)); // the main menu
    }

    public Array<LevelData> getLevels() {
        return levels;
    }

    public int getLastLevel() {
        return lastLevel;
    }

    private void loadProgress() {
        if (unlocked >= 0) return;
        progress = Gdx.app.getPreferences(PROGRESS);
        unlocked = Math.max(0, progress.getInteger("unlocked", 0));
    }

    /** The highest level index that has been unlocked (the first level is always open). */
    public int getUnlockedLevel() {
        loadProgress();
        return unlocked;
    }

    /** True if the level can be played from the level select: always, if Config.LEVEL_UNLOCKING is off. */
    public boolean isLevelUnlocked(int index) {
        return !Config.LEVEL_UNLOCKING || index <= getUnlockedLevel();
    }

    /** Opens this level (and so all before it), and keeps that for the next run. */
    private void unlockLevel(int index) {
        loadProgress();
        if (index <= unlocked || index >= levels.size) return;
        unlocked = index;
        progress.putInteger("unlocked", unlocked);
        progress.flush();
    }

    // replaces getCarried()
    private void loadFound() {
        if (foundLoaded) return;
        foundLoaded = true;
        loadProgress();
        for (String entry : progress.getString("items", "").split(",")) {
            String[] parts = entry.trim().split(":");
            if (parts.length != 2) continue;
            try {
                Inventory.Item item = Inventory.Item.valueOf(parts[0]);
                if (item.keep) found.put(item, Integer.parseInt(parts[1]));
            } catch (IllegalArgumentException e) {
                // an item that no longer exists, or a bad number: leave it out
            }
        }
    }

    public Inventory getCarriedInto(int level) {
        loadFound();
        Inventory inventory = new Inventory();
        for (Inventory.Item item : Inventory.Item.values()) { // enum order, so the bar always shows them the same way
            Integer at = found.get(item);
            if (at != null && at < level) inventory.add(item);
        }
        return inventory;
    }

    public void completeLevel(int level, Inventory inventory) {
        loadFound();
        ObjectMap<Inventory.Item, Integer> next = new ObjectMap<>();
        StringBuilder saved = new StringBuilder();
        for (Inventory.Item item : Inventory.Item.values()) {
            Integer at = found.get(item);
            Integer now = null;
            if (at != null && at > level) now = at; // found in a later level: leave it as it was
            else if (item.keep && inventory.has(item)) now = at != null && at < level ? at : level; // had it already, or found it here
            if (now == null) continue;
            next.put(item, now);
            if (saved.length() > 0) saved.append(',');
            saved.append(item.name()).append(':').append(now);
        }
        found.clear();
        found.putAll(next);
        progress.putString("items", saved.toString());
        progress.flush();
    }

    /** Starts a level (index into getLevels). Takes effect before the next frame. */
    public void playLevel(int index) {
        pending = index;
    }

    /** Goes to the level after this one, or back to the first after the last. */
    public void nextLevel(int current, Inventory inventory) {
        completeLevel(current, inventory);
        unlockLevel(current + 1); // finishing a level opens the next
        playLevel((current + 1) % levels.size);
    }

    public void showSelector() {
        pending = SELECTOR;
    }

    /** Goes to the main menu. */
    public void showMenu() {
        pending = MENU;
    }

    @Override
    public void render() {
        // Screens ask for a change from inside their own render, so the switch waits until it is over
        if (pending != NOTHING) {
            Screen old = getScreen();
            if (pending == SELECTOR) {
                setScreen(new LevelSelectScreen(this));
            } else if (pending == MENU) {
                setScreen(new GameScreen(this, 0, true));
            } else {
                lastLevel = pending;
                setScreen(new GameScreen(this, pending));
            }
            pending = NOTHING;
            if (old != null) old.dispose();
        }
        Audio.update(Math.min(Gdx.graphics.getDeltaTime(), 0.1f));
        super.render();
    }

    @Override
    public void pause() {
        super.pause();
        Audio.pause();
    }

    @Override
    public void resume() {
        super.resume();
        Audio.resume();
    }

    @Override
    public void dispose() {
        Screen screen = getScreen();
        super.dispose();
        if (screen != null) screen.dispose();
        Audio.dispose();
        Assets.dispose();
    }
}
