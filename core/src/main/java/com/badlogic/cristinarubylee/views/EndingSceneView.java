package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.util.Ui;
import com.badlogic.cristinarubylee.controllers.EndingSceneController;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Matrix4;

/**
 * The ending scene, drawn into the UI buffer in buffer pixels. Back to front: the background (with the hole in the ground),
 * the end room itself and the player, drawn by the same code as in the level and lifted out of the hole, and the foreground
 * (the ground in front of the hole, which hides the part of the room still below the surface). The player is drawn again over the
 * foreground when they are in front of the room, so they can walk out of it. The room is centred, and is level with the ground when its
 * floor surface fills the hole.
 */
public class EndingSceneView {
    private static final float PPU = Config.PIXELS_PER_UNIT;
    // From the room's art (see Room): the floor image is 119 pixels tall and the surface's middle is 53 below its top; the
    // walls image is 152 tall and drawn 60 above the floor image's bottom
    private static final float FLOOR_CENTER_Y = 66f; // from the bottom of the floor image to the middle of the floor's surface
    private static final float ROOM_HEIGHT = 212f; // from the bottom of the floor image to the top of the walls: how far the room starts below its final place
    private static final float ROOM_Y = 60f; // where the bottom of the floor image is, from the bottom of the background (the hole is drawn there)
    private static final float PAST_PROPS = 0.4f; // the player is in front of the lectern once x + y has grown this far past the room's centre
    private static final float PLAYER_PX = 24f; // the player's sprite is 24 pixels square

    private final WorldView worldView;
    private final Player player;
    private final Texture background, foreground;
    private final Matrix4 roomProjection = new Matrix4();
    private boolean playerOffscreen; // as of the last frame drawn

    public EndingSceneView(WorldView worldView, Player player, Texture background, Texture foreground) {
        this.worldView = worldView;
        this.player = player;
        this.background = background;
        this.foreground = foreground;
    }

    /** True once the player is entirely outside the picture. */
    public boolean isPlayerOffscreen() {
        return playerOffscreen;
    }

    public void render(SpriteBatch batch, int bufferW, int bufferH, EndingSceneController scene) {
        if (!scene.isSceneVisible()) return;

        Ui.begin(batch, bufferW, bufferH);
        batch.begin();
        float bgX = Math.round((bufferW - background.getWidth()) / 2f);
        float bgY = Math.round((bufferH - background.getHeight()) / 2f);
        batch.draw(background, bgX, bgY);
        batch.end();

        // The room and the player, lifted by the same amount so they rise together
        Room room = scene.getRoom();
        float lift = -Math.round((1f - scene.getRoomRise()) * ROOM_HEIGHT) / PPU;
        room.setLift(0f, lift);
        player.setLift(0f, lift);
        // Aim the world camera so the room's floor image lands with its bottom at ROOM_Y and its middle on the background's
        float roomPxX = Math.round(Room.worldX(room.getVisX(), room.getVisY()) * PPU);
        float roomPxY = Math.round(Room.worldY(room.getVisX(), room.getVisY()) * PPU);
        float camLeft = roomPxX - (bgX + background.getWidth() / 2f), camBottom = roomPxY - FLOOR_CENTER_Y - (bgY + ROOM_Y); // in pixels
        roomProjection.setToOrtho2D(camLeft / PPU, camBottom / PPU, bufferW / PPU, bufferH / PPU);
        float playerX = player.getWorldX() * PPU - camLeft, playerY = player.getWorldY() * PPU - camBottom; // the player's feet, in buffer pixels
        playerOffscreen = playerX + PLAYER_PX / 2f < 0 || playerX - PLAYER_PX / 2f > bufferW || playerY + PLAYER_PX < 0 || playerY > bufferH;
        worldView.renderRoom(batch, roomProjection, room, player);

        Ui.begin(batch, bufferW, bufferH);
        batch.begin();
        batch.draw(foreground, bgX, bgY);
        batch.end();

        // In front of the room, the player is over the ground that hides the room: past the lectern, or outside the room and not behind it
        float ox = player.getGridX() - room.getGridX(), oy = player.getGridY() - room.getGridY();
        boolean inFront = ox + oy > PAST_PROPS || Math.max(Math.abs(ox), Math.abs(oy)) > 0.5f && Math.min(ox, oy) >= -0.5f;
        if (inFront) {
            batch.setProjectionMatrix(roomProjection);
            batch.begin();
            batch.setColor(Color.WHITE);
            player.draw(batch);
            batch.end();
        }
    }
}
