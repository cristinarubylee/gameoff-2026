package com.badlogic.cristinarubylee.models.props;

import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.graphics.Texture;

public class Lectern extends Interactable {
    // Footprint in tiles (square). Match it to the base of the art with the debug overlay.
    private static final float FOOTPRINT_TILES = 0.25f;
    // Pixels to draw the sprite lower (+) or higher (-) so its base lands on the foot point (the cyan cross in the debug overlay).
    private static final int SPRITE_OFFSET_PX = 0;

    public Lectern(Room room, int localX, int localY, Texture tex) {
        super(room, localX, localY, tex, FOOTPRINT_TILES, FOOTPRINT_TILES, SPRITE_OFFSET_PX);
    }

    @Override
    public String getPrompt() {
        return "";
    }
}
