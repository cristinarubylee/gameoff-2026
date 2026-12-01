package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;

/**
 * The ending of the last level, after the room has risen out of sight: the end room comes up out of a hole in the ground
 * until it is level with the surface, with the player standing where they start a level. Then the player walks, as in the
 * level, until they have left the screen. Without the stone piece they only get a few steps past the room before they stop
 * and lie down.
 */
public class EndingSceneController {
    private enum Phase { FADE_OUT, RISING, HOLD, WALKING, WAITING, FADE_TO_BLACK, DONE }

    private static final float FADE_OUT_SECONDS = 1f; // the world goes to black
    private static final float FADE_IN_SECONDS = 1f; // the surface fades up while the room starts to rise
    private static final float RISE_SECONDS = 3.5f;
    private static final float HOLD_SECONDS = 1f; // the room sits level with the ground before the player can move
    private static final float GONE_SECONDS = 1.5f; // the pause once the player has left the screen
    private static final float DOWN_SECONDS = 5f; // the pause while the player lies there
    private static final float FADE_TO_BLACK_SECONDS = 1.5f;

    private static final float START_OFFSET = -0.25f; // where the player starts in the room, from its centre: the same corner as at the start of a level
    private static final float FEW_STEPS = 0.3f; // grid units past the edge of the room that the player gets without the stone piece

    private final Inventory inventory;
    private final RoomController rooms;
    private final Player player;
    private final TextureRegion sleepFrame;
    private final Runnable onFinished;

    private Phase phase = Phase.FADE_OUT;
    private float phaseTime;
    private float downSeconds; // how long the scene waits at the death, set when the player stops
    private Room room; // the room the player was in at the end: the end room

    public EndingSceneController(Inventory inventory, RoomController rooms, Player player, TextureRegion sleepFrame, Runnable onFinished) {
        this.inventory = inventory;
        this.rooms = rooms;
        this.player = player;
        this.sleepFrame = sleepFrame;
        this.onFinished = onFinished;
    }

    /**
     * @param playerOffscreen the player has walked out of the picture (only the view knows where its edges are)
     */
    public void update(float delta, boolean playerOffscreen) {
        phaseTime += delta;

        switch (phase) {
            case FADE_OUT -> { if (phaseTime >= FADE_OUT_SECONDS) setPhase(Phase.RISING); }
            case RISING -> { if (phaseTime >= RISE_SECONDS) setPhase(Phase.HOLD); }
            case HOLD -> { if (phaseTime >= HOLD_SECONDS) setPhase(Phase.WALKING); }
            case WALKING -> { if (dies() ? pastRoom() : playerOffscreen) setPhase(Phase.WAITING); }
            case WAITING -> { if (phaseTime >= (dies() ? downSeconds : GONE_SECONDS)) setPhase(Phase.FADE_TO_BLACK); }
            case FADE_TO_BLACK -> {
                if (phaseTime >= FADE_TO_BLACK_SECONDS) {
                    setPhase(Phase.DONE);
                    onFinished.run(); // the main menu, which fades up from black itself
                }
            }
            default -> { }
        }
    }

    private void setPhase(Phase next) {
        phase = next;
        phaseTime = 0f;
        switch (next) {
            case RISING -> {
                room = rooms.getPlayerRoom();
                rooms.standAlone(room); // the room's walls and props stop the player; outside it is open ground
                float x = room.getGridX() + START_OFFSET, y = room.getGridY() + START_OFFSET;
                player.setGrid(x, y);
                player.faceToward(x + 1f, y + 1f); // screen down is +x and +y
                player.setState(Player.State.Idle);
                Audio.play(Audio.INTRO_RISE); // the same sound as the room rising at the start of a level (GameScreen)
                Audio.playMusic(Config.ENDING_MUSIC);
            }
            case FADE_TO_BLACK -> Audio.fadeOutMusic(FADE_TO_BLACK_SECONDS);
            case WAITING -> {
                if (dies()) {
                    if (player.die()) downSeconds = player.getDeathSeconds() + DOWN_SECONDS; // the pause starts once they have fallen
                    else { // no death sheet: the old lying-down frame, no Z's
                        player.setSleeping(sleepFrame, null);
                        downSeconds = DOWN_SECONDS;
                    }
                }
            }
            default -> { }
        }
    }

    /** Without the stone piece the player does not get far. */
    private boolean dies() { return !inventory.has(Inventory.Item.TEMPLE_PIECE); }

    /** True once the player is a few steps beyond the edge of the room, on any side. */
    private boolean pastRoom() {
        float beyondX = Math.abs(player.getGridX() - room.getGridX()) - 0.5f;
        float beyondY = Math.abs(player.getGridY() - room.getGridY()) - 0.5f;
        return Math.max(beyondX, beyondY) > FEW_STEPS;
    }

    // What GameScreen and the view need to know

    /** The player can walk, as in the level. */
    public boolean canWalk() { return phase == Phase.WALKING; }
    /** The end room (null until the rise starts). */
    public Room getRoom() { return room; }
    /** The surface, the room and the player are drawn from the start of the rise on. */
    public boolean isSceneVisible() { return phase.ordinal() >= Phase.RISING.ordinal(); }

    /** 0 while the room is still below the ground, 1 once it is level with it. It slows as it settles. */
    public float getRoomRise() {
        if (phase == Phase.FADE_OUT) return 0f;
        float t = phase == Phase.RISING ? MathUtils.clamp(phaseTime / RISE_SECONDS, 0f, 1f) : 1f;
        return 1f - (1f - t) * (1f - t);
    }

    /** How black the screen is on top of everything: up as the world is left, down as the surface appears, up again at the end. */
    public float getBlackAlpha() {
        return switch (phase) {
            case FADE_OUT -> MathUtils.clamp(phaseTime / FADE_OUT_SECONDS, 0f, 1f);
            case RISING -> 1f - MathUtils.clamp(phaseTime / FADE_IN_SECONDS, 0f, 1f);
            case FADE_TO_BLACK -> MathUtils.clamp(phaseTime / FADE_TO_BLACK_SECONDS, 0f, 1f);
            case DONE -> 1f;
            default -> 0f;
        };
    }
}
