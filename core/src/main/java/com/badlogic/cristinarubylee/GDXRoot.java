package com.badlogic.cristinarubylee;

import com.badlogic.cristinarubylee.levels.LevelData;
import com.badlogic.cristinarubylee.levels.LevelLoader;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.gdx.Game;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Array;

/** {@link com.badlogic.gdx.ApplicationListener} implementation shared by all platforms. */
public class GDXRoot extends Game {
    private static final int SELECTOR = -1;
    private static final int NOTHING = -2;
    private static final int MENU = -3;

    public SpriteBatch batch;
    private Array<LevelData> levels;
    private int lastLevel = 0; // the level the selector highlights
    private int pending = NOTHING; // screen change asked for during a frame, done before the next one

    @Override
    public void create() {
        batch = new SpriteBatch();
        levels = LevelLoader.loadAll();
        Audio.init();
        setScreen(new GameScreen(this, 0, true)); // the main menu
    }

    public Array<LevelData> getLevels() {
        return levels;
    }

    public int getLastLevel() {
        return lastLevel;
    }

    /** Starts a level (index into getLevels). Takes effect before the next frame. */
    public void playLevel(int index) {
        pending = index;
    }

    /** Goes to the level after this one, or back to the first after the last. */
    public void nextLevel(int current) {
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
        Audio.update(Gdx.graphics.getDeltaTime());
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
    }
}
