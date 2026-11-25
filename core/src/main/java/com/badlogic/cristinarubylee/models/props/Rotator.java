package com.badlogic.cristinarubylee.models.props;

import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Spritesheet;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Timer;


public class Rotator extends Interactable {
    private static final float FOOTPRINT_TILES = 0.8f;
    private static final float SOUND_LEAD_SECONDS = 0.25f;

    private final Spritesheet sheet;
    private final int frameW, frameH;
    private int view; // 0 - 3: how many quarter turns it has made, which is the frame it shows
    private boolean turning; // the sound has started and the turn is still waiting

    public Rotator(int localX, int localY, Spritesheet sheet) {
        super(localX, localY, sheet.texture(), FOOTPRINT_TILES, FOOTPRINT_TILES);
        this.sheet = sheet;
        this.frameW = sheet.frameWidth();
        this.frameH = sheet.frameHeight();
    }

    @Override
    public String getPrompt() {
        return "";
    }

    @Override
    public void interact() {
        Audio.playVaried(Audio.ROTATOR_TURN, 1f);
        turning = true;
        Timer.schedule(new Timer.Task() {
            @Override public void run() {
                turning = false;
                view = (view + 1) % 4;
                room.rotateConnectors();
                Rotator.super.interact();
            }
        }, SOUND_LEAD_SECONDS);
    }

    @Override
    public boolean canInteract() {
        return !turning && !room.isSliding();
    }

    /** The sprite sheet is wider than one view, so the foot has to be worked out from a single frame. */
    @Override
    public float getFootWorldX() {
        return room.tileDrawX(localX, localY, frameW) + frameW / Config.PIXELS_PER_UNIT / 2f;
    }

    @Override
    public float getHeight() {
        return frameH / Config.PIXELS_PER_UNIT;
    }

    @Override
    public void draw(SpriteBatch batch) {
        float x = room.tileDrawX(localX, localY, frameW) + room.getLiftX();
        float y = getFootWorldY() + room.getLiftY();
        batch.draw(sheet.texture(), x, y, frameW / Config.PIXELS_PER_UNIT, frameH / Config.PIXELS_PER_UNIT,
            view * frameW, 0, frameW, frameH, false, false);
    }
}
