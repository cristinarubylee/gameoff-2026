package com.badlogic.cristinarubylee.util;


public class Typewriter {
    private static final float PAUSE_COMMA = 0.12f, PAUSE_STOP = 0.3f; // extra seconds after punctuation

    private final String text;
    private final float secondsPerChar;
    private final String sound;
    private final float volume;
    private final int lettersPerSound; // a sound for every this many letters, so fast text isn't a buzz
    private float clock; // counts down to the next letter
    private int shown;
    private int sinceSound;

    public Typewriter(String text, float charsPerSecond, String sound, float volume, int lettersPerSound) {
        this.text = text;
        this.secondsPerChar = 1f / charsPerSecond;
        this.sound = sound;
        this.volume = volume;
        this.lettersPerSound = lettersPerSound;
    }

    public void update(float delta) {
        if (isDone()) return;
        clock -= delta;
        while (clock <= 0f && !isDone()) {
            char c = text.charAt(shown++);
            clock += secondsPerChar + pauseAfter(c);
            if (c == ' ' || c == '\n') continue; // no sound for blanks
            if (++sinceSound >= lettersPerSound) {
                sinceSound = 0;
                Audio.playVaried(sound, volume);
            }
        }
    }

    private static float pauseAfter(char c) {
        return switch (c) {
            case ',', ';', ':' -> PAUSE_COMMA;
            case '.', '!', '?' -> PAUSE_STOP;
            default -> 0f;
        };
    }

    /** The part of the text that has been revealed so far. */
    public String visible() {
        return text.substring(0, shown);
    }

    /** How many letters have been revealed. */
    public int getShown() {
        return shown;
    }

    public boolean isDone() {
        return shown >= text.length();
    }

    /** Shows all of the text at once, for a key press that skips ahead. */
    public void skip() {
        shown = text.length();
    }
}
