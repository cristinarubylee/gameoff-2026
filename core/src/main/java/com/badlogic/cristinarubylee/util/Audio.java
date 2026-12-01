package com.badlogic.cristinarubylee.util;

import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Preferences;
import com.badlogic.gdx.audio.Music;
import com.badlogic.gdx.audio.Sound;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.ObjectMap;
import com.badlogic.gdx.utils.TimeUtils;

public class Audio {
    // Sound names: the file name in assets/audio/sfx without the extension
    public static final String UI_MOVE = "ui_move";
    public static final String UI_SELECT = "ui_select";
    public static final String UI_BACK = "ui_back";
    public static final String WAKE = "wake";
    public static final String STEP = "step";
    public static final String STEP_GRASS = "step_grass"; // a step outside the rooms, in the ending scene
    public static final String INTERACT = "interact";
    public static final String DEVICE_OPEN = "device_open";
    public static final String DEVICE_CLOSE = "device_close";
    public static final String BLOCKED = "blocked"; // tried to move a room that can't move
    public static final String ROOM_SLIDE = "room_slide";
    public static final String ROOM_LAND = "room_land";
    public static final String POWER_AWAKEN = "power_awaken";
    public static final String POWER_HUM = "power_hum"; // loops in and near rooms the power has reached
    public static final String POWER_ARRIVE = "power_arrive";
    public static final String GATE_OPEN = "gate_open";
    public static final String GATE_CLOSE = "gate_close";
    public static final String INTRO_RISE = "intro_rise";
    public static final String TABLET_PLACE = "tablet_place";
    public static final String POWER_ABSORBED = "power_absorbed";
    public static final String ROOM_RUMBLE = "room_rumble";
    public static final String ROOM_RISE = "room_rise";
    public static final String ROTATOR_TURN = "rotator_turn";
    public static final String SPEECH_TYPE = "type_speech"; // one letter of a speech bubble (see Typewriter)
    public static final String TITLE_TYPE = "type_title"; // one letter of the level title

    private static final int RUNE_PIECES = 3; // each piece of runes has its own sound: rune_piece_1 (bottom) to rune_piece_3
    private static final String[] EXTENSIONS = {".ogg", ".wav", ".mp3"};
    private static final long MIN_GAP_MS = 30; // the same sound won't start twice within this
    private static final float HEARING_RANGE = 3f; // in grid cells: farther than this a sound is at its quietest

    private static final ObjectMap<String, Sound> sounds = new ObjectMap<>(); // a null value means the file is missing
    private static final ObjectMap<String, Long> loops = new ObjectMap<>(); // playing loops and their ids
    private static final ObjectMap<String, Long> lastPlayed = new ObjectMap<>();
    private static Music music, next; // next is the loop waiting for the intro to finish
    private static final ObjectMap<String, Music> preloaded = new ObjectMap<>(); // opened but not playing; playMusic takes one when it asks for that path
    private static String musicPath;
    private static float musicVolume, musicFade = 1f, fadeStep; // musicFade is 0 to 1 (the volume follows its square, so a fade starts very slowly); fadeStep is how fast it changes per second: above 0 fading in, below 0 fading out
    private static float listenerX, listenerY;
    private static boolean appPaused; // true while the app is in the background: no new sounds then
    private static final String SETTINGS = "cristinarubylee_settings"; // saved between runs
    private static float musicScale = 1f, sfxScale = 1f; // the player's volume settings, 0 to 1
    private static Preferences settings;

    /** Loads the sound effects. Call once, after libGDX has started. */
    public static void init() {
        settings = Gdx.app.getPreferences(SETTINGS);
        musicScale = settings.getFloat("music", 1f);
        sfxScale = settings.getFloat("sfx", 1f);
        String[] names = {
            UI_MOVE, UI_SELECT, UI_BACK, WAKE, STEP, STEP_GRASS, INTERACT, DEVICE_OPEN, DEVICE_CLOSE, BLOCKED, ROOM_SLIDE, ROOM_LAND,
            POWER_AWAKEN, POWER_HUM, POWER_ARRIVE, GATE_OPEN, GATE_CLOSE, INTRO_RISE, TABLET_PLACE, POWER_ABSORBED,
            ROOM_RUMBLE, ROOM_RISE, ROTATOR_TURN, SPEECH_TYPE, TITLE_TYPE
        };
        for (String name : names) sound(name);
        for (int i = 0; i < RUNE_PIECES; i++) sound(runePieceSound(i));
    }

    public static String runePieceSound(int piece) {
        return "rune_piece_" + (piece + 1);
    }

    /** The higher the piece, the louder, so the three build up. */
    public static float runePieceVolume(int piece) {
        return 0.7f + 0.15f * piece;
    }

    /** Null if the file isn't there (logged once), so the game still runs without it. */
    private static Sound sound(String name) {
        if (sounds.containsKey(name)) return sounds.get(name);
        Sound s = null;
        for (String ext : EXTENSIONS) {
            FileHandle file = Gdx.files.internal("audio/sfx/" + name + ext);
            if (file.exists()) {
                s = Gdx.audio.newSound(file);
                break;
            }
        }
        if (s == null) Gdx.app.log("Audio", "missing sound audio/sfx/" + name);
        sounds.put(name, s);
        return s;
    }

    public static void play(String name) {
        play(name, 1f, 1f, 0f);
    }

    /** Pan goes from -1 (left) to 1 (right). */
    public static void play(String name, float volume, float pitch, float pan) {
        if (appPaused) return;
        Sound s = sound(name);
        if (s == null) return;
        long now = TimeUtils.millis();
        Long last = lastPlayed.get(name);
        if (last != null && now - last < MIN_GAP_MS) return;
        lastPlayed.put(name, now);
        s.play(volume * sfxScale, pitch, pan);
    }

    /** Plays with a slightly different pitch each time, so repeats don't sound mechanical. */
    public static void playVaried(String name, float volume) {
        play(name, volume, MathUtils.random(0.92f, 1.08f), 0f);
    }

    /** Sounds that happen in the world are louder the closer they are to this. Call every frame. */
    public static void setListener(float gridX, float gridY) {
        listenerX = gridX;
        listenerY = gridY;
    }

    /** Plays a sound that happens somewhere in the world. floor is the quietest it gets however far away. */
    public static void playAt(String name, float gridX, float gridY, float volume, float floor) {
        play(name, volume * closeness(gridX, gridY, floor), 1f, panOf(gridX, gridY));
    }

    /** 1 on top of the listener, easing down to floor at the hearing range. */
    public static float closeness(float gridX, float gridY, float floor) {
        float dist = (float) Math.hypot(gridX - listenerX, gridY - listenerY);
        float t = 1f - Math.min(1f, dist / HEARING_RANGE);
        return floor + (1f - floor) * t * t;
    }

    /** -0.8 (left) to 0.8 (right), by where the place is on the screen. */
    public static float panOf(float gridX, float gridY) {
        float cell = Math.abs(Room.worldX(1, 0) - Room.worldX(0, 0));
        if (cell == 0f) return 0f;
        float dx = Room.worldX(gridX, gridY) - Room.worldX(listenerX, listenerY);
        return MathUtils.clamp(dx / (cell * HEARING_RANGE), -0.8f, 0.8f);
    }

    /** Does nothing if the sound is already looping, so it is safe to call every frame. */
    public static void startLoop(String name, float volume) {
        if (appPaused || loops.containsKey(name)) return;
        Sound s = sound(name);
        if (s == null) return;
        loops.put(name, s.loop(volume * sfxScale));
    }

    public static void setLoop(String name, float volume, float pan) {
        Long id = loops.get(name);
        if (id != null) sound(name).setPan(id, pan, volume * sfxScale);
    }

    public static void stopLoop(String name) {
        Long id = loops.remove(name);
        if (id != null) sound(name).stop(id);
    }

    public static void stopLoops() {
        for (ObjectMap.Entry<String, Long> e : loops) sound(e.key).stop(e.value);
        loops.clear();
    }

    /** Plays the intro once (it can be null), then the loop forever, fading in over fadeInSeconds. Does nothing if this loop is already playing. */
    public static void playMusic(MusicTrack track) {
        if (track.loop.equals(musicPath)) return;
        stopMusic();
        musicVolume = track.volume;
        Music loop = openMusic(track.loop);
        if (loop == null) return;
        loop.setLooping(true);
        musicPath = track.loop;
        Music intro = track.intro == null ? null : openMusic(track.intro);
        if (intro == null) music = loop;
        else {
            music = intro;
            next = loop;
            intro.setOnCompletionListener(m -> {
                if (music != m) return; // the music was stopped in the meantime
                music = next;
                next = null;
                m.dispose();
                music.setVolume(musicLevel());
                music.play();
            });
        }
        musicFade = track.fadeInSeconds > 0f ? 0f : 1f;
        fadeStep = track.fadeInSeconds > 0f ? 1f / track.fadeInSeconds : 0f;
        music.setVolume(musicLevel());
        music.play();
    }

    /** True if the song's loop file is there. */
    public static boolean musicExists(MusicTrack track) {
        return Gdx.files.internal(track.loop).exists();
    }

    /** Opens music now so that starting it later doesn't have to. Each file is used once: the next time it is played it is opened again. */
    public static void preloadMusic(MusicTrack track) {
        preloadMusic(track.intro, track.loop);
    }

    public static void preloadMusic(String... paths) {
        for (String path : paths) {
            if (path == null || preloaded.containsKey(path)) continue;
            FileHandle file = Gdx.files.internal(path);
            if (file.exists()) preloaded.put(path, Gdx.audio.newMusic(file));
        }
    }

    private static Music openMusic(String path) {
        Music ready = preloaded.remove(path);
        if (ready != null) return ready;
        FileHandle file = Gdx.files.internal(path);
        if (file.exists()) return Gdx.audio.newMusic(file);
        Gdx.app.log("Audio", "missing music " + path);
        return null;
    }

    /** Fades the music out over this long, then stops it. Playing music again before it ends starts the new music straight away. */
    public static void fadeOutMusic(float seconds) {
        if (music == null) return;
        fadeStep = -1f / seconds;
        musicPath = null;
    }

    public static void stopMusic() {
        if (music != null) music.dispose();
        if (next != null) next.dispose();
        music = next = null;
        musicPath = null;
        musicFade = 1f;
        fadeStep = 0f;
    }

    /** Call every frame. */
    public static void update(float delta) {
        if (fadeStep == 0f) return;
        musicFade = MathUtils.clamp(musicFade + fadeStep * delta, 0f, 1f);
        if (fadeStep < 0f && musicFade == 0f) stopMusic();
        else {
            if (fadeStep > 0f && musicFade == 1f) fadeStep = 0f; // faded in
            if (music != null) music.setVolume(musicLevel());
        }
    }

    private static float musicLevel() {
        return musicVolume * musicScale * musicFade * musicFade;
    }

    public static float getMusicVolume() { return musicScale; }

    public static float getSfxVolume() { return sfxScale; }

    public static void setMusicVolume(float v) {
        musicScale = MathUtils.clamp(v, 0f, 1f);
        if (music != null) music.setVolume(musicLevel());
    }

    public static void setSfxVolume(float v) {
        sfxScale = MathUtils.clamp(v, 0f, 1f);
    }

    /** Keeps the volume settings for the next run. Call when the player is done changing them. */
    public static void saveSettings() {
        settings.putFloat("music", musicScale);
        settings.putFloat("sfx", sfxScale);
        settings.flush();
    }

    public static void pause() {
        appPaused = true;
        if (music != null && music.isPlaying()) music.pause();
        stopLoops();
    }

    public static void resume() {
        appPaused = false;
        if (music != null) music.play();
    }

    public static void dispose() {
        stopLoops();
        for (Sound s : sounds.values()) if (s != null) s.dispose();
        sounds.clear();
        lastPlayed.clear();
        stopMusic();
        for (Music m : preloaded.values()) m.dispose();
        preloaded.clear();
    }
}
