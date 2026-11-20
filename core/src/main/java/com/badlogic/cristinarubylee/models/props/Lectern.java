package com.badlogic.cristinarubylee.models.props;

import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Spritesheet;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.TextureData;
import com.badlogic.gdx.graphics.g2d.Animation;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;

public class Lectern extends Interactable {
    public enum LecternState { HOLDING, EMPTY, DORMANT, POWERED, ACTIVATED }

    private static final float FOOTPRINT_TILES = 0.3f; // square footprint, in units
    private static final int SPRITE_OFFSET_PX = 0;

    private static final float TABLET_FLOAT_PX = 5f; // float height above the lectern's top
    private static final float TABLET_PLACED_DROP_PX = 6f; // a just-placed tablet starts this far below the top
    private static final float TABLET_BOB_PX = 2f; // up/down drift
    private static final float TABLET_RISE_SECONDS = 1.4f; // placed to floating
    private static final float TABLET_START_FRAMES = 3f; // a placed tablet starts this many frames into the spin (0 = square on)

    private final Animation<TextureRegion> tabletSpin;
    private final float lecternHeight;
    private LecternState currentState;
    public static final int RUNE_TOP = 1, RUNES = 12; // the rows of the lectern art that hold runes, counted from the top: RUNES rows from RUNE_TOP down
    public final Color[] runes = new Color[RUNES]; // the colour of each row of runes, set by PowerController
    public static final int PIECES = 3; // the runes are in three separate pieces, which light up one after another from the bottom
    // Bottom row of each rune piece, as an index into runes[] (lowest piece first)
    private final int[] pieceBottoms;
    private final Texture runeTex; // the lectern's size, white where there is a rune
    public final Color halo = new Color(0f, 0f, 0f, 0f); // the light on the floor round it, set by PowerController; a is how strong

    private boolean tabletDriven; // until setTablet is called, the lectern animates the tablet itself
    private boolean tabletShown, tabletPlaced;
    private float tabletHeight, tabletTime;
    private float idleTime, placedTime, spinTime;
    private long lastFrame = -1;

    public Lectern(int localX, int localY, Texture tex, Spritesheet tablet, Texture runeTex, LecternState currentState) {
        super(localX, localY, tex, FOOTPRINT_TILES, FOOTPRINT_TILES, SPRITE_OFFSET_PX);
        Texture t = tablet.texture();
        TextureRegion[][] frames = TextureRegion.split(t, t.getWidth() / tablet.cols(), t.getHeight() / tablet.rows());
        this.tabletSpin = new Animation<>(tablet.frameRate(), frames[0]);
        this.lecternHeight = tex.getHeight();
        this.runeTex = runeTex;
        for (int i = 0; i < RUNES; i++) runes[i] = new Color(0.16f, 0.02f, 0.18f, 1f);
        this.pieceBottoms = findPieceBottoms(runeTex);
        this.currentState = currentState;
    }

    /** The piece (0 is the lowest) whose bottom row is this rune row, or -1. */
    public int pieceStartingAt(int runeIndex) {
        for (int p = 0; p < PIECES; p++) if (pieceBottoms[p] == runeIndex) return p;
        return -1;
    }

    /** Finds the bottom row of each piece from the rune mask, or splits the rows evenly if it can't. */
    private static int[] findPieceBottoms(Texture mask) {
        int[] even = new int[PIECES];
        for (int p = 0; p < PIECES; p++) even[p] = RUNES - 1 - p * (RUNES / PIECES);
        try {
            TextureData data = mask.getTextureData();
            if (!data.isPrepared()) data.prepare();
            Pixmap pixmap = data.consumePixmap();
            boolean[] has = new boolean[RUNES];
            for (int i = 0; i < RUNES; i++) {
                int row = RUNE_TOP + i;
                if (row >= pixmap.getHeight()) continue;
                for (int x = 0; x < pixmap.getWidth() && !has[i]; x++) {
                    int pixel = pixmap.getPixel(x, row); // RGBA8888
                    has[i] = (pixel >>> 24) > 127 && (pixel & 0xff) > 127; // bright red and some alpha: the mask is white where there is a rune
                }
            }
            if (data.disposePixmap()) pixmap.dispose();
            int[] bottoms = new int[RUNES];
            int groups = 0;
            for (int i = 0; i < RUNES; i++) if (has[i] && (i == RUNES - 1 || !has[i + 1])) bottoms[groups++] = i; // the last row of a group
            if (groups == PIECES) {
                int[] found = new int[PIECES];
                for (int p = 0; p < PIECES; p++) found[p] = bottoms[PIECES - 1 - p]; // lowest group first
                Gdx.app.log("Lectern", "rune pieces end at rows (lowest piece first): " + java.util.Arrays.toString(found));
                return found;
            }
            Gdx.app.log("Lectern", "the rune mask has " + groups + " groups of rows, not " + PIECES + ": splitting the rows evenly");
        } catch (RuntimeException e) {
            Gdx.app.log("Lectern", "couldn't read the rune mask (" + e.getMessage() + "): splitting the rows evenly");
        }
        return even;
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
        super.interact();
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

    @Override
    public float getHeight() {
        if (currentState == LecternState.HOLDING) { // up to the top of the floating tablet
            // The tablet is centred on the lectern's tile, but the foot point is the front corner of it
            float centerAbove = (Room.worldY(getGridX(), getGridY()) - getFootWorldY()) * Config.PIXELS_PER_UNIT;
            float tabletTop = centerAbove + lecternHeight + TABLET_FLOAT_PX + TABLET_BOB_PX + tabletSpin.getKeyFrame(0f).getRegionHeight() / 2f;
            return tabletTop / Config.PIXELS_PER_UNIT;
        } else {
            return lecternHeight / Config.PIXELS_PER_UNIT;
        }
    }

    public void placeTablet() {
        tabletPlaced = true;
        placedTime = 0f;
        spinTime = 0f;
    }

    @Override
    public void draw(SpriteBatch batch) {
        long frame = Gdx.graphics.getFrameId();
        if (frame != lastFrame) { // several draws in one frame must not advance the clocks twice
            lastFrame = frame;
            float dt = Gdx.graphics.getDeltaTime();
            idleTime += dt;
            if (tabletPlaced) {
                placedTime += dt;
                spinTime += dt * Interpolation.smooth.apply(MathUtils.clamp(placedTime / TABLET_RISE_SECONDS, 0f, 1f)); // the spin eases in with the lift
            }
        }
        super.draw(batch);
        drawRunes(batch);

        if (!tabletDriven) {
            float rise = tabletPlaced ? Interpolation.smooth.apply(MathUtils.clamp(placedTime / TABLET_RISE_SECONDS, 0f, 1f)) : 1f;
            tabletShown = currentState == LecternState.HOLDING || tabletPlaced;
            tabletHeight = lecternHeight - (1f - rise) * TABLET_PLACED_DROP_PX
                + rise * (TABLET_FLOAT_PX + TABLET_BOB_PX * MathUtils.sin(idleTime * 1.6f));
            tabletTime = tabletPlaced ? spinTime + TABLET_START_FRAMES * tabletSpin.getFrameDuration() : idleTime;
        }
        if (tabletShown) drawTablet(batch);
    }

    /** The runes are drawn over the lectern one row at a time, so each row can have its own colour. The circle on top is drawn in the top row's colour. */
    private void drawRunes(SpriteBatch batch) {
        float a = batch.getColor().a, w = tex.getWidth() / Config.PIXELS_PER_UNIT, h = 1f / Config.PIXELS_PER_UNIT;
        float x = room.tileDrawX(localX, localY, tex.getWidth()) + room.getLiftX();
        float y = getFootWorldY() - SPRITE_OFFSET_PX / Config.PIXELS_PER_UNIT + room.getLiftY();
        for (int i = 0; i < RUNES; i++) {
            int row = RUNE_TOP + i;
            batch.setColor(runes[i].r, runes[i].g, runes[i].b, a);
            batch.draw(runeTex, x, y + (tex.getHeight() - 1 - row) * h, w, h, 0, row, tex.getWidth(), 1, false, false);
        }
        batch.setColor(1f, 1f, 1f, a);
    }

    private void drawTablet(SpriteBatch batch) {
        TextureRegion frame = tabletSpin.getKeyFrame(tabletTime, true);
        float w = frame.getRegionWidth(), h = frame.getRegionHeight();
        float cx = Room.worldX(getGridX(), getGridY()) * Config.PIXELS_PER_UNIT;
        float cy = Room.worldY(getGridX(), getGridY()) * Config.PIXELS_PER_UNIT;
        float x = Math.round(cx - w / 2f) / Config.PIXELS_PER_UNIT + room.getLiftX();
        float y = Math.round(cy + tabletHeight - h / 2f) / Config.PIXELS_PER_UNIT + room.getLiftY();
        batch.draw(frame, x, y, w / Config.PIXELS_PER_UNIT, h / Config.PIXELS_PER_UNIT);
    }
}
