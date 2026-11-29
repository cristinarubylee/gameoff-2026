package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Rumble;
import com.badlogic.cristinarubylee.util.TiltShiftFilter;
import com.badlogic.cristinarubylee.views.ShiftDeviceView;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.math.MathUtils;

public class LevelTransitionController {
    private enum Phase { INTRO, PLAYING, PLACING_DEVICE, SHOWING_DEVICE, ROOM_RUMBLING, ROOM_RISING, TEXT, CUTSCENE }

    private static final float DEVICE_SHOW_SECONDS = 3.2f; // the tablet rises and spins for a while before the room starts to shake
    private static final float RUMBLE_SECONDS = 1f; // the room shakes in place before it starts to rise
    private static final float INTRO_SECONDS = 3; // the level starts with the room rising up into place
    private static final float INTRO_FADE_SECONDS = 1.5f; // the screen fades in from black over the start of the intro
    private static final float INTRO_RUMBLE_POWER = 0.04f; // fades out as the room settles
    private static final float RISE_SECONDS = 3f;
    private static final float RISE_MARGIN = 1f; // extra world units so the room is fully gone, not just touching the edge
    private static final float RUMBLE_POWER = 0.06f;
    private static final float BLUR_SECONDS = 1f;
    private static final float MAX_BLUR_RADIUS = 8f; // buffer pixels
    private static final float TEXT_DELAY = 0.5f; // seconds after the blur starts before the text fades in
    private static final float TEXT_FADE_SECONDS = 1f;
    private static final float ANY_KEY_DELAY = 1f; // seconds before a key press moves on

    private final Player player;
    private final RoomController rooms;
    private final ShiftDeviceView device;
    private final TiltShiftFilter tiltShift;
    private final PowerController power;
    private final Runnable onFinished;
    private final boolean cutsceneEnding; // the room's rise leads to the ending scene (see EndingSceneController) instead of the text
    private final float baseFocusHalf, baseBlurRadius; // tilt-shift settings to go back to on reset

    private Phase phase = Phase.INTRO;
    private float phaseTime; // seconds spent in the current phase
    private float lift = 0f;
    private float riseDistance = 10f; // world units; set from the visible height so the room always leaves the screen

    public LevelTransitionController(Player player, RoomController rooms, ShiftDeviceView device, PowerController power,
                                     TiltShiftFilter tiltShift, boolean cutsceneEnding, Runnable onFinished) {
        this.player = player;
        this.rooms = rooms;
        this.device = device;
        this.tiltShift = tiltShift;
        this.power = power;
        this.cutsceneEnding = cutsceneEnding;
        this.onFinished = onFinished;
        baseFocusHalf = tiltShift.focusHalfHeight;
        baseBlurRadius = tiltShift.maxRadius;
        Rumble.rumble(INTRO_RUMBLE_POWER, INTRO_SECONDS);
    }

    /** Called by a lectern. The lectern takes the device away and the ending starts. */
    public void begin() {
        if (phase != Phase.PLAYING) return;
        device.close();
        rooms.cancelDrag();
        setPhase(Phase.PLACING_DEVICE);
    }

    /** Goes straight to playing, with the room in place and no fade: the main menu starts the level this way. */
    public void skipIntro() {
        if (phase != Phase.INTRO) return;
        Rumble.stop();
        lift = 0f;
        for (Room room : rooms.getRooms()) room.setLift(0f, 0f);
        setPhase(Phase.PLAYING);
    }

    public void reset() {
        phase = Phase.INTRO;
        Rumble.rumble(INTRO_RUMBLE_POWER, INTRO_SECONDS);
        phaseTime = 0f;
        lift = 0f;
        for (Room room : rooms.getRooms()) room.setLift(0f, 0f);
        tiltShift.focusHalfHeight = baseFocusHalf;
        tiltShift.maxRadius = baseBlurRadius;
    }

    /** How tall the screen is in world units. The room rises this far, which takes it off the top of the screen. */
    public void setViewHeight(float worldUnits) {
        riseDistance = worldUnits + RISE_MARGIN;
    }

    // What GameScreen needs to know

    /** True when the player is in control: no ending has started */
    public boolean isPlaying() { return phase == Phase.PLAYING; }
    /** The shift device is taken away from the moment the ending begins */
    public boolean isDeviceEnabled() { return phase == Phase.PLAYING; }
    /** The room keeps fading with the player's position until the device has been placed */
    public boolean fadesRooms() { return phase == Phase.PLAYING || phase == Phase.PLACING_DEVICE || phase == Phase.SHOWING_DEVICE; }
    /** The camera stops following the player once the room starts to rise */
    public boolean isCameraFrozen() { return phase == Phase.ROOM_RUMBLING || phase == Phase.ROOM_RISING || phase == Phase.TEXT || phase == Phase.CUTSCENE; }
    /** True while the player's room is being moved (coming up at the start, or rising at the end). The rumble shakes that room, not the camera. */
    public boolean isRising() { return phase == Phase.INTRO || isCameraFrozen() && phase != Phase.CUTSCENE; }
    /** True once the room has gone: the ending scene takes over from here */
    public boolean isCutscene() { return phase == Phase.CUTSCENE; }
    /** How black the screen is: 1 at the very start of a level, down to 0 once the intro has faded in. */
    public float getFadeAlpha() {
        return phase == Phase.INTRO ? 1f - MathUtils.clamp(phaseTime / INTRO_FADE_SECONDS, 0f, 1f) : 0f;
    }
    /** 0 until the text starts to show, then fades up to 1 */
    public float getTextAlpha() {
        return phase == Phase.TEXT ? MathUtils.clamp((phaseTime - TEXT_DELAY) / TEXT_FADE_SECONDS, 0f, 1f) : 0f;
    }

    public void update(float delta) {
        if (phase == Phase.PLAYING) return;
        phaseTime += delta;

        switch (phase) {
            case INTRO -> {
                // The room comes up from below the screen and slows as it settles
                float t = Math.min(1f, phaseTime / INTRO_SECONDS);
                lift = -riseDistance * (1f - t) * (1f - t);
                if (t >= 1f) {
                    lift = 0f;
                    Room here = rooms.getPlayerRoom();
                    if (here != null) here.setLift(0f, 0f);
                    setPhase(Phase.PLAYING);
                }
            }
            case PLACING_DEVICE -> {
                // Wait for the device to slide away and the interact animation to finish
                if (device.isHidden() && !player.isInteracting() && !rooms.isAnySliding()) {
                    power.useEnd(); // the tablet goes on the lectern, then the glow fades out and the lectern turns blue
                    setPhase(Phase.SHOWING_DEVICE);
                }
            }
            case SHOWING_DEVICE -> {
                if (phaseTime >= DEVICE_SHOW_SECONDS) {
                    Rumble.rumble(RUMBLE_POWER, RUMBLE_SECONDS + RISE_SECONDS); // keeps going while the room rises
                    setPhase(Phase.ROOM_RUMBLING);
                }
            }
            case ROOM_RUMBLING -> {
                // Shake in place, then start to rise
                if (phaseTime >= RUMBLE_SECONDS) setPhase(Phase.ROOM_RISING);
            }
            case ROOM_RISING -> {
                float t = Math.min(1f, phaseTime / RISE_SECONDS);
                lift = riseDistance * t * t; // speeds up as it goes
                if (t >= 1f) setPhase(cutsceneEnding ? Phase.CUTSCENE : Phase.TEXT);
            }
            case TEXT -> {
                // Blur everything: no sharp band left in the tilt-shift
                float b = Math.min(1f, phaseTime / BLUR_SECONDS);
                tiltShift.focusHalfHeight = MathUtils.lerp(baseFocusHalf, -tiltShift.falloff, b);
                tiltShift.maxRadius = MathUtils.lerp(baseBlurRadius, MAX_BLUR_RADIUS, b);
                if (phaseTime >= ANY_KEY_DELAY && (Gdx.input.isKeyJustPressed(Input.Keys.ANY_KEY) || Gdx.input.justTouched())) {
                    Audio.play(Audio.UI_SELECT); // the press is registered
                    onFinished.run();
                }
            }
            default -> { }
        }
        if (isRising()) liftPlayerRoom(delta);
    }

    /** Lifts the player's room by the rise height plus this frame's rumble. */
    private void liftPlayerRoom(float delta) {
        float shakeX = 0f, shakeY = 0f;
        if (Rumble.getRumbleTimeLeft() > 0) {
            Rumble.tick(delta);
            shakeX = Rumble.getPos().x;
            shakeY = Rumble.getPos().y;
        }
        float x = snap(shakeX), y = snap(lift + shakeY);
        Room here = rooms.getPlayerRoom();
        if (here != null) here.setLift(x, y);
    }

    private static float snap(float v) {
        return Math.round(v * Config.PIXELS_PER_UNIT) / Config.PIXELS_PER_UNIT;
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0f;
        switch (next) {
            case ROOM_RUMBLING -> {
                Audio.play(Audio.ROOM_RUMBLE);
                Audio.fadeOutMusic(4f); // the music fades out as the level ends
            }
            case ROOM_RISING -> Audio.play(Audio.ROOM_RISE);
            default -> { }
        }
    }
}
