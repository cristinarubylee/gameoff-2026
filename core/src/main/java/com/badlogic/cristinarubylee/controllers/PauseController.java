package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Ui;

/** The pause menu and its options page. While it is open the game stands still. Both pages have three rows. */
public class PauseController {
    private enum Page { CLOSED, MAIN, OPTIONS }

    public static final int ROWS = 3;
    private static final int RESUME = 0, SETTINGS = 1, LEVELS = 2; // the rows of the pause page
    public static final int MUSIC = 0, SOUND = 1; // the sliders: the options page's first two rows (the third is Back)
    private static final float STEP = 0.1f; // how much a key press changes a volume

    private final Runnable onLevels;
    private Page page = Page.CLOSED;
    private int selected;
    private boolean fromMenu; // the options were opened from the main menu: closing them closes everything

    public PauseController(Runnable onLevels) {
        this.onLevels = onLevels;
    }

    public boolean isOpen() { return page != Page.CLOSED; }

    public boolean isOptions() { return page == Page.OPTIONS; }

    public int getSelected() { return selected; }

    public void open() {
        show(Page.MAIN, false);
    }

    /** The pause button again: back to the game, whichever page is open. */
    public void closeAll() {
        if (isOpen()) {
            Audio.saveSettings();
            close();
        }
    }

    public void openOptions() {
        show(Page.OPTIONS, true);
    }

    private void show(Page next, boolean menu) {
        page = next;
        fromMenu = menu;
        selected = 0;
        Audio.play(Audio.UI_SELECT);
    }

    /**
     * @param hovered row the mouse has just moved onto, or -1
     * @param clicked row the mouse clicked, or -1
     * @param dragAt  how far along a slider the mouse is while the button is down (0..1), or -1; the slider is the row hovered
     */
    public void update(int hovered, int clicked, float dragAt) {
        int before = selected;
        if (hovered >= 0) selected = hovered;
        selected = (selected + ROWS + Ui.rowStep()) % ROWS;
        if (selected != before) Audio.play(Audio.UI_MOVE);

        boolean confirm = clicked >= 0 || Ui.confirm();
        if (clicked >= 0) selected = clicked;
        if (page == Page.MAIN) {
            if (confirm) pressMain();
            return;
        }
        if (selected > SOUND) {
            if (confirm) back();
            return;
        }
        float now = selected == MUSIC ? Audio.getMusicVolume() : Audio.getSfxVolume();
        float value = dragAt >= 0 && hovered == selected ? dragAt : now + Ui.sideStep() * STEP;
        if (Math.abs(value - now) < 0.001f) return;
        if (selected == MUSIC) Audio.setMusicVolume(value);
        else {
            Audio.setSfxVolume(value);
            Audio.play(Audio.UI_MOVE); // so the new volume can be heard
        }
    }

    private void pressMain() {
        switch (selected) {
            case RESUME -> close();
            case SETTINGS -> {
                page = Page.OPTIONS;
                selected = 0;
                Audio.play(Audio.UI_SELECT);
            }
            case LEVELS -> {
                Audio.play(Audio.UI_SELECT);
                onLevels.run();
            }
            default -> { }
        }
    }

    /** The Back row, or the pause button again: from the options to the pause page (or out of the menu's options), from the pause page to the game. */
    private void back() {
        if (page != Page.OPTIONS) {
            close();
            return;
        }
        Audio.saveSettings();
        if (fromMenu) close();
        else {
            page = Page.MAIN;
            selected = SETTINGS;
            Audio.play(Audio.UI_BACK);
        }
    }

    private void close() {
        page = Page.CLOSED;
        Audio.play(Audio.UI_BACK);
    }
}
