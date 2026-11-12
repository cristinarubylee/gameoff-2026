package com.badlogic.cristinarubylee.util;

import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.graphics.Texture;

public final class RoomArt {
    public final Texture floor;
    private final Texture[][] walls; // [wallXOpen][wallYOpen]
    public final Spritesheet gateLeft, gateRight;

    public RoomArt(Texture floor, Texture[][] walls, Spritesheet gateLeft, Spritesheet gateRight) {
        this.floor = floor;
        this.walls = walls;
        this.gateLeft = gateLeft;
        this.gateRight = gateRight;
    }

    public Texture wallsFor(Room.WallState x, Room.WallState y) {
        int wallXOpen = 1;
        int wallYOpen = 1;

        if (x == Room.WallState.NONE) wallXOpen = 0;
        if (y == Room.WallState.NONE) wallYOpen = 0;

        return walls[wallXOpen][wallYOpen];
    }
}
