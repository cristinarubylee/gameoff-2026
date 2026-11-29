package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Ui;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.MathUtils;

/** The main menu, and the wake-up that follows it: the sleeping player waits for any key, then wakes. */
public class MenuController {
    private enum Phase { MENU, FADING_OUT, PANNING, WAITING, DONE }

    public static final int START = 0, LEVELS = 1, OPTIONS = 2, BUTTON_COUNT = 3;

    private static final float BLACK_FADE_SECONDS = 2f;
    private static final float FADE_OUT_SECONDS = 0.5f;
    private static final float MUSIC_FADE_SECONDS = 2f; // the menu music fades out as the player leaves the menu
    private static final float PAN_SECONDS = 1.4f;
    private static final float WAKE_INPUT_DELAY = 0.3f;

    private final Runnable onLevels;
    private final Runnable onOptions;
    private final Runnable onWake;

    private Phase phase = Phase.MENU;
    private float phaseTime;
    private float totalTime;
    private int selected = START;

    public MenuController(Runnable onLevels, Runnable onOptions, Runnable onWake) {
        this.onLevels = onLevels;
        this.onOptions = onOptions;
        this.onWake = onWake;
    }

    /** No menu: the player is already asleep, with the camera centred and the screen fading up from black. */
    public MenuController(Runnable onWake) {
        this(null, null, onWake);
        phase = Phase.WAITING;
    }

    /**
     * @param hovered button the mouse has just moved onto, or -1
     * @param clicked button the mouse clicked, or -1
     */
    public void update(float delta, int hovered, int clicked) {
        totalTime += delta; // the fade up from black carries on after the player has woken, so it always ends
        if (phase == Phase.DONE) return;
        phaseTime += delta;

        switch (phase) {
            case MENU -> {
                int before = selected;
                if (hovered >= 0) selected = hovered;
                selected = (selected + BUTTON_COUNT + Ui.rowStep()) % BUTTON_COUNT;
                if (selected != before) Audio.play(Audio.UI_MOVE);
                if (clicked >= 0) {
                    selected = clicked;
                    press(selected);
                } else if (Ui.confirm()) {
                    press(selected);
                }
            }
            case FADING_OUT -> {
                if (phaseTime >= FADE_OUT_SECONDS) setPhase(Phase.PANNING);
            }
            case PANNING -> {
                if (phaseTime >= PAN_SECONDS) setPhase(Phase.WAITING);
            }
            case WAITING -> {
                // The player sleeps until any key or click
                if (phaseTime >= WAKE_INPUT_DELAY && (Gdx.input.isKeyJustPressed(Input.Keys.ANY_KEY) || Gdx.input.justTouched())) {
                    setPhase(Phase.DONE);
                    Audio.play(Audio.WAKE);
                    onWake.run();
                }
            }
            default -> { }
        }
    }

    private void press(int button) {
        Audio.play(Audio.UI_SELECT);
        switch (button) {
            case START -> {
                Audio.fadeOutMusic(MUSIC_FADE_SECONDS);
                setPhase(Phase.FADING_OUT);
            }
            case LEVELS -> {
                Audio.fadeOutMusic(MUSIC_FADE_SECONDS);
                onLevels.run();
            }
            case OPTIONS -> onOptions.run();
            default -> { }
        }
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0f;
    }

    /** True until the player has woken up. While true the game underneath is not under the player's control. */
    public boolean isActive() { return phase != Phase.DONE; }

    public int getSelected() { return selected; }

    /** 0..1: how visible the title and buttons are. */
    public float getUiAlpha() {
        return switch (phase) {
            case MENU -> 1f; // always fully visible: the fade up from black at launch covers them
            case FADING_OUT -> 1f - MathUtils.clamp(phaseTime / FADE_OUT_SECONDS, 0f, 1f);
            default -> 0f;
        };
    }

    /** 1 while the camera is pulled to the side, easing to 0 once it is centred. */
    public float getPanShift() {
        return switch (phase) {
            case MENU, FADING_OUT -> 1f;
            case PANNING -> {
                float t = MathUtils.clamp(phaseTime / PAN_SECONDS, 0f, 1f);
                yield 1f - t * t * (3f - 2f * t); // smoothstep: eases out of the side and into the centre
            }
            default -> 0f;
        };
    }

    /** How black the screen is on top of everything: 1 at launch, fading to 0. */
    public float getBlackAlpha() {
        return 1f - MathUtils.clamp(totalTime / BLACK_FADE_SECONDS, 0f, 1f);
    }
}
