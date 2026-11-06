package com.badlogic.cristinarubylee.util;

import com.badlogic.cristinarubylee.controllers.RoomController;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

/** Sets each room's opacity from where the player is. Only reads the grid. */
public class RoomFader {
    private static final float REST_OPACITY = 0.1f;
    private static final float APPROACH_OPACITY = 0.2f;
    private static final float SMOOTHING = 4f;
    private static final float HEADING_START = 0.05f;
    private static final float HEADING_FULL = 0.25f;
    private static final float HANDOVER = 0.08f; // half-width of the zone around a wall where the player is "in" both rooms

    private final RoomController rooms;

    public RoomFader(RoomController rooms) {
        this.rooms = rooms;
    }

    public void snap() {
        update(1000f);
    }

    public void update(float delta) {
        float px = rooms.getFocusX();
        float py = rooms.getFocusY();
        float k = 1f - (float) Math.exp(-SMOOTHING * delta);
        Array<Room> list = rooms.getRooms();
        for (int i = 0; i < list.size; i++) {
            Room r = list.get(i);
            float target = targetOpacity(r.getGridX(), r.getGridY(), px, py);
            r.setOpacity(MathUtils.lerp(r.getFloorOpacity(), target, k));
        }
    }

    private float targetOpacity(int gx, int gy, float playerX, float playerY) {
        int cx = MathUtils.floor(playerX + 0.5f);
        int cy = MathUtils.floor(playerY + 0.5f);

        float total = 0f, result = 0f;
        for (int i = cx - 1; i <= cx + 1; i++) {
            float wx = axisWeight(playerX - i);
            if (wx <= 0f) continue;
            for (int j = cy - 1; j <= cy + 1; j++) {
                if (rooms.get(i, j) == null) continue; // player can't be in a room that doesn't exist
                float w = wx * axisWeight(playerY - j);
                if (w <= 0f) continue;
                total += w;
                result += w * level(gx - i, gy - j, playerX - i, playerY - j);
            }
        }
        return total > 0f ? result / total : 0f;
    }

    /** 1 well inside a cell along one axis, 0 well outside */
    private static float axisWeight(float offset) {
        float t = MathUtils.clamp((Math.abs(offset) - (0.5f - HANDOVER)) / (2f * HANDOVER), 0f, 1f);
        return Interpolation.smooth.apply(1f, 0f, t);
    }

    /** Opacity of a room, given the player is in room Y. (dx, dy) is the room's offset from Y, (ox, oy) is the player's offset from Y's center */
    private static float level(int dx, int dy, float ox, float oy) {
        if (dx == 0 && dy == 0) return 1f;
        if (Math.abs(dx) + Math.abs(dy) != 1) return 0f; // doesn't share a wall with Y

        float toward = dx != 0 ? ox * dx : oy * dy; // 0 at center, 0.5 at the shared wall
        float h = MathUtils.clamp((toward - HEADING_START) / (HEADING_FULL - HEADING_START), 0f, 1f);
        return Interpolation.smooth.apply(REST_OPACITY, APPROACH_OPACITY, h);
    }
}
