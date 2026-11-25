package com.badlogic.cristinarubylee.models.props;

import com.badlogic.cristinarubylee.controllers.SpeechController;
import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;

import java.util.function.Consumer;

public class WallStoryProp extends StoryProp {
    private static final float DEPTH = 0.2f; // tiles from the wall's inner face into the room that the player can use it from
    private static final float ACROSS = Room.WALL_THICKNESS / Room.TILE_SIZE + DEPTH; // tiles across the wall: the wall and the depth

    public WallStoryProp(StoryType type, SpeechController speech, Inventory inventory, Consumer<Runnable> grab) {
        super(0, 0, type, onX(type) ? ACROSS : length(type), onX(type) ? length(type) : ACROSS, speech, inventory, grab);
        setSolid(false);
    }

    private static boolean onX(StoryType type) { return type.wall() == Room.WALL_X; }

    /** Tiles along the wall: as long as the picture looks on the wall (the room is isometric, so a pixel along the screen is not a pixel along the wall). */
    private static float length(StoryType type) { return Room.alongWall(Assets.texture(type.before().art()).getWidth()) / Room.TILE_SIZE; }

    // The box is across the wall and a bit more, centered along the bare stretch. The wall along -x runs along y, and the other way round.
    private float acrossCenter() { return Room.TILE_SIZE * ACROSS / 2f - 0.5f; }
    @Override public float getGridX() { return room.getVisX() + (onX(type) ? acrossCenter() : room.getWallCenter(type.wall())); }
    @Override public float getGridY() { return room.getVisY() + (onX(type) ? room.getWallCenter(type.wall()) : acrossCenter()); }

    // The picture's bottom is the foot, so the popup stands on its top like it does for a prop on the floor
    @Override public float getFootWorldX() { return room.getWallMidX(type.wall()); }
    @Override public float getFootWorldY() { return room.getWallMidY(type.wall()) - (texture().getHeight() / 2) / Config.PIXELS_PER_UNIT; }

    @Override
    public void draw(SpriteBatch batch) {
        Texture tex = texture();
        batch.draw(tex, getFootWorldX() - (tex.getWidth() / 2) / Config.PIXELS_PER_UNIT + room.getLiftX(),
            getFootWorldY() - getOffset() + room.getLiftY(),
            tex.getWidth() / Config.PIXELS_PER_UNIT, tex.getHeight() / Config.PIXELS_PER_UNIT);
    }

    @Override public float getOpacity() { return room.getWallOpacity(); }

    @Override public float getDepth() { return room.getGridX() + room.getGridY() + 0.02f; } // in front of the wall and its gate, behind everything on the floor
    // The interact popup stands on top of this, so a smaller value puts it lower
    @Override public float getHeight() { return super.getHeight() - 8 / Config.PIXELS_PER_UNIT; } // 8 sprite pixels; tune to taste
}
