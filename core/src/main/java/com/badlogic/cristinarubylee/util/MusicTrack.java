package com.badlogic.cristinarubylee.util;

/** A song: an intro that plays once (intro can be null) and then a loop for ever, with its own volume and fade-in. See Config for the songs the game uses. */
public final class MusicTrack {
    public final String intro, loop;
    public final float volume; // 0 to 1, before the player's music volume setting
    public final float fadeInSeconds;
    public final int startLevel;

    public MusicTrack(String intro, String loop, float volume, float fadeInSeconds) {
        this(intro, loop, volume, fadeInSeconds, 0);
    }

    public MusicTrack(String intro, String loop, float volume, float fadeInSeconds, int startLevel) {
        this.intro = intro;
        this.loop = loop;
        this.volume = volume;
        this.fadeInSeconds = fadeInSeconds;
        this.startLevel = startLevel;
    }
}
