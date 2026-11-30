package com.badlogic.cristinarubylee.util;

import java.util.function.Predicate;

public final class Config {
    // Used for converting textures to the proper scale
    // To help prevent mixels!
    public static final float PIXELS_PER_UNIT = 32;

    public static final float WORLD_WIDTH = 16f;
    public static final float WORLD_HEIGHT = 9f;

    public static final boolean LEVEL_UNLOCKING = true;

    public static final MusicTrack MENU_MUSIC = new MusicTrack(
        "audio/music/menu_intro.ogg", "audio/music/menu_loop.ogg", 0.6f, 5f);

    public static final MusicTrack ENDING_MUSIC = new MusicTrack(
        "audio/music/menu_intro.ogg", "audio/music/menu_loop.ogg", 0.6f, 8f);

    public static final MusicTrack EARLY_EXPLORING_MUSIC = new MusicTrack(
        "audio/music/early_exploring_intro.ogg", "audio/music/early_exploring_loop.ogg", 0.7f, 30f,0);

    public static final MusicTrack MID_EXPLORING_MUSIC = new MusicTrack(
        "audio/music/mid_exploring_intro.ogg", "audio/music/mid_exploring_loop.ogg", 0.7f, 30f, 4);

    public static final MusicTrack LATE_EXPLORING_MUSIC = new MusicTrack(
        "audio/music/final_exploring_intro.ogg", "audio/music/final_exploring_loop.ogg", 0.7f, 30f, 8);

    private static final MusicTrack[] EXPLORING_MUSIC = {EARLY_EXPLORING_MUSIC, MID_EXPLORING_MUSIC, LATE_EXPLORING_MUSIC};

    /**
     * The exploring song for a level: the one with the latest start index that is not past it. If its files are missing
     * (available says false) the next earlier song is used instead, so the game is never silent just for a missing file.
     */
    public static MusicTrack exploringMusicFor(int levelIndex, Predicate<MusicTrack> available) {
        MusicTrack best = null, any = null;
        for (MusicTrack t : EXPLORING_MUSIC) {
            if (!available.test(t)) continue;
            if (any == null) any = t;
            if (t.startLevel <= levelIndex && (best == null || t.startLevel >= best.startLevel)) best = t;
        }
        if (best != null) return best;
        if (any != null) return any; // every available song starts later than this level
        return EARLY_EXPLORING_MUSIC; // nothing is available: playMusic logs the missing file
    }

    private Config() { }
}
