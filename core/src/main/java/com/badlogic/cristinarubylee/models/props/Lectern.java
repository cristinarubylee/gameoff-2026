package com.badlogic.cristinarubylee.models.props;

import com.badlogic.gdx.graphics.Texture;

public class Lectern extends Interactable {
    public enum LecternState { HOLDING, EMPTY, DORMANT, POWERED, ACTIVATED};

    private LecternState currentState;

    // Footprint in tiles (square)
    private static final float FOOTPRINT_TILES = 0.25f;
    // Pixels to draw the sprite lower (+) or higher (-) so its base lands on the foot point (the cyan cross in the debug overlay).
    private static final int SPRITE_OFFSET_PX = 0;

    public Lectern(int localX, int localY, Texture tex, LecternState currentState) {
        super(localX, localY, tex, FOOTPRINT_TILES, FOOTPRINT_TILES, SPRITE_OFFSET_PX);
        this.currentState = currentState;
    }

    @Override
    public String getPrompt() {
        return "";
    }

    @Override
    public void interact() {
        switch (currentState) {
            case HOLDING -> currentState = LecternState.EMPTY;
            case POWERED -> currentState = LecternState.ACTIVATED;
        }
    }

    @Override
    public boolean canInteract() {
        return currentState == LecternState.HOLDING || currentState == LecternState.POWERED;
    }

    public LecternState getCurrentState() {
        return currentState;
    }

    public void setCurrentState(LecternState currentState) {
        this.currentState = currentState;
    }
}
