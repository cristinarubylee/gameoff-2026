package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.controllers.RoomController;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.viewport.Viewport;

public class TutorialView {
    private enum Hint { NONE, OPEN_DEVICE, MOVE_ROOM, CLOSE_DEVICE }

    private static final float GAP = 0.1f; // space between the player's head and a hint

    private final Viewport viewport;
    private final Player player;
    private final RoomController rooms;
    private final ShiftDeviceView device;
    private final Texture openDeviceIcon; // each may be null until the art exists
    private final Texture moveRoomIcon;
    private final Texture closeDeviceIcon;

    private boolean started; // the player has the tablet
    private boolean moved; // a room has been moved
    private boolean done; // and the device has been closed again; the hints never come back
    private int movesAtStart;
    private Hint hint = Hint.NONE;
    private Hint shownHint = Hint.NONE; // the hint on screen, which lags behind while the old one fades out
    private float alpha;

    public TutorialView(Viewport viewport, Player player, RoomController rooms, ShiftDeviceView device,
                        Texture openDeviceIcon, Texture moveRoomIcon, Texture closeDeviceIcon) {
        this.viewport = viewport;
        this.player = player;
        this.rooms = rooms;
        this.device = device;
        this.openDeviceIcon = openDeviceIcon;
        this.moveRoomIcon = moveRoomIcon;
        this.closeDeviceIcon = closeDeviceIcon;
    }

    /** deviceAvailable: the player has the tablet and the device can currently be opened. */
    public void update(boolean deviceAvailable) {
        if (done || !deviceAvailable) {
            hint = Hint.NONE;
            return;
        }
        if (!started) {
            started = true;
            movesAtStart = rooms.getMoveCount();
        }
        if (rooms.getMoveCount() > movesAtStart) moved = true;
        if (moved) {
            done = !device.isOpen(); // closed again: that was the last step
            hint = done ? Hint.NONE : Hint.CLOSE_DEVICE;
            return;
        }
        // Closing the device again before moving anything brings the first hint back
        hint = device.isOpen() ? Hint.MOVE_ROOM : Hint.OPEN_DEVICE;
    }

    public void render(SpriteBatch batch, float delta) {
        float goal = hint == shownHint && hint != Hint.NONE ? 1f : 0f;
        alpha = MathUtils.lerp(alpha, goal, 1f - (float) Math.exp(-15f * delta));
        if (hint != shownHint && alpha < 0.01f) { // the old hint has faded out: swap
            shownHint = hint;
            alpha = 0f;
        }
        Texture icon = switch (shownHint) {
            case OPEN_DEVICE -> openDeviceIcon;
            case MOVE_ROOM -> moveRoomIcon;
            case CLOSE_DEVICE -> closeDeviceIcon;
            default -> null;
        };
        if (icon == null || alpha <= 0f) return;

        float ppu = Config.PIXELS_PER_UNIT;
        float w = icon.getWidth() / ppu;
        float h = icon.getHeight() / ppu;
        // The player's feet are at getWorldX/Y; the head is a sprite height above. Snapped to whole sprite pixels, like the player.
        float x = Math.round((player.getWorldX() - w / 2f) * ppu) / ppu;
        float y = Math.round((player.getWorldY() + Player.getSpriteHeight() + GAP) * ppu) / ppu;

        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();
        batch.setColor(1f, 1f, 1f, alpha);
        batch.draw(icon, x, y, w, h);
        batch.setColor(Color.WHITE);
        batch.end();
    }
}
