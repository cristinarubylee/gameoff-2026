package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Rumble;
import com.badlogic.gdx.graphics.OrthographicCamera;

/** Where the world camera looks: aimed at the player's room with a slight pull towards the player, plus the shake and the menu's pan. */
public class CameraController {
    private static final float PPU = Config.PIXELS_PER_UNIT;
    private static final float OFFSET_Y = 14f / PPU;
    private static final float PULL = 0.85f; // 0 = locked to room center, 1 = locked to the player
    private static final float SMOOTH = 3f; // higher = snappier, lower = floatier
    private static final float MIN_SPEED = 15f / PPU; // slowest the camera moves while catching up, world units per second (15 buffer pixels)
    private static final float SNAP_DISTANCE = 0.5f / PPU; // closer than this (half a buffer pixel), it lands on the target

    private final OrthographicCamera camera;
    private float x, y;
    private float lastPx, lastPy;
    private boolean initialized = false;
    private float subX, subY; // what snapping to the pixel grid cut off the last frame, in world units

    public CameraController(OrthographicCamera camera) {
        this.camera = camera;
    }

    /** Moves the camera towards where it should look. In a room that is sliding it rides along with the player instead. */
    public void follow(float delta, Player player, Room room) {
        float roomX = room != null ? Room.worldX(room.getGridX(), room.getGridY()) : 0f;
        float roomY = room != null ? Room.worldY(room.getGridX(), room.getGridY()) : 0f;
        float px = player.getWorldX();
        float py = player.getWorldY() + Player.getSpriteHeight() / 2f;
        boolean sliding = room == null || room.isSliding();

        float tx, ty;
        if (sliding) {
            tx = px;
            ty = py;
        } else {
            tx = roomX + (px - roomX) * PULL;
            ty = roomY + (py - roomY) * PULL;
        }

        if (!initialized) { // start exactly where the camera will settle, so nothing moves at the start
            x = tx;
            y = ty;
            lastPx = px;
            lastPy = py;
            initialized = true;
        }

        if (sliding) {
            // ride along: move the camera by exactly what the player moved this frame
            x += px - lastPx;
            y += py - lastPy;
        } else {
            // Frame-rate independent exponential smoothing, with a floor on the speed and a snap at the end.
            // A pure exponential ease crawls for seconds at under a pixel per frame, and on the pixel grid that
            // crawl is irregular one-pixel steps: it reads as jitter.
            float dx = tx - x, dy = ty - y;
            float dist = (float) Math.sqrt(dx * dx + dy * dy);
            float k = 1f - (float) Math.exp(-SMOOTH * delta);
            float step = Math.max(dist * k, MIN_SPEED * delta);
            if (dist <= SNAP_DISTANCE || step >= dist) {
                x = tx;
                y = ty;
            } else {
                x += dx / dist * step;
                y += dy / dist * step;
            }
        }
        lastPx = px;
        lastPy = py;
    }

    /**
     * Puts the camera on the pixel grid for drawing, with the shake and the menu's pan applied on top (they are only for drawing).
     * shake: false while the room rises, when the ending uses the rumble for the room instead. pan: how far the camera is pulled left, in world units.
     */
    public void place(float delta, boolean shake, float pan) {
        float shakeX = 0f, shakeY = 0f;
        if (shake && Rumble.getRumbleTimeLeft() > 0) {
            Rumble.tick(delta);
            shakeX = Rumble.getPos().x;
            shakeY = Rumble.getPos().y;
        }
        float finalX = x + shakeX - pan;
        float finalY = y + shakeY + OFFSET_Y;
        float sx = Math.round(finalX * PPU) / PPU, sy = Math.round(finalY * PPU) / PPU;
        camera.position.set(sx, sy, 0f);
        camera.update();
        subX = finalX - sx;
        subY = finalY - sy;
    }

    /** The leftover sub-pixel movement of the last place(), which the screen applies when it draws. */
    public float getSubX() {
        return subX;
    }

    public float getSubY() {
        return subY;
    }
}
