package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

/** Turns keyboard input into player movement, and keeps the player over rooms. */
public class PlayerController {
    private static final float SPEED = 0.5f;
    private static final float INV_SQRT2 = 0.70710678f;

    private static final float STEP_SECONDS = 0.3f; // time between footsteps while walking (two frames of the walk animation)

    private final Player player;
    private final RoomController rooms;
    private float stepTimer = STEP_SECONDS; // counts up while walking; a step sounds each time it passes STEP_SECONDS

    public PlayerController(Player player, RoomController rooms) {
        this.player = player;
        this.rooms = rooms;
    }

    public void update(float delta, boolean canMove) {
        player.tick(delta);
        if (player.isInteracting() || player.isHopping()) return;

        int ix = 0, iy = 0;
        if (canMove) {
            if (Gdx.input.isKeyPressed(Input.Keys.LEFT) || Gdx.input.isKeyPressed(Input.Keys.A)) ix -= 1;
            if (Gdx.input.isKeyPressed(Input.Keys.RIGHT) || Gdx.input.isKeyPressed(Input.Keys.D)) ix += 1;
            if (Gdx.input.isKeyPressed(Input.Keys.UP) || Gdx.input.isKeyPressed(Input.Keys.W)) iy += 1;
            if (Gdx.input.isKeyPressed(Input.Keys.DOWN) || Gdx.input.isKeyPressed(Input.Keys.S)) iy -= 1;
        }
        if (ix == 0 && iy == 0) {
            player.setState(Player.State.Idle);
            stepTimer = STEP_SECONDS; // so the first step sounds as soon as walking starts
            return;
        }
        player.face(ix, iy);

        // len will either be 1 or sqrt(2)
        float len = (float) Math.sqrt(ix * ix + iy * iy);
        float nx = ix / len;
        float ny = iy / len;

        // Screen right is (-gridX, +gridY) and screen up is (-gridX, -gridY)
        float dx = -(nx + ny) * INV_SQRT2 * SPEED * delta;
        float dy = (nx - ny) * INV_SQRT2 * SPEED * delta;

        // One axis at a time so the player slides along walls
        float x = player.getGridX();
        float y = player.getGridY();
        boolean moved = false;
        if (rooms.canStand(x + dx, y, player.getHalfW(), player.getHalfH())) { x += dx; moved = true; }
        if (rooms.canStand(x, y + dy, player.getHalfW(), player.getHalfH())) { y += dy; moved = true; }
        player.setGrid(x, y);

        player.setState(moved ? Player.State.Walking : Player.State.Idle);

        if (moved) {
            stepTimer += delta;
            if (stepTimer >= STEP_SECONDS) {
                stepTimer -= STEP_SECONDS;
                Audio.playVaried(rooms.onGrass(x, y) ? Audio.STEP_GRASS : Audio.STEP, 0.5f);
            }
        } else {
            stepTimer = STEP_SECONDS; // pushing against a wall isn't walking
        }
    }
}
