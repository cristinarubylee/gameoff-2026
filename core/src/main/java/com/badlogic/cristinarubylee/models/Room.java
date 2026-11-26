package com.badlogic.cristinarubylee.models;

import com.badlogic.cristinarubylee.models.props.Interactable;
import com.badlogic.cristinarubylee.models.props.Key;
import com.badlogic.cristinarubylee.traits.Drawable;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.RoomArt;
import com.badlogic.cristinarubylee.util.Spritesheet;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;

public class Room {
    public enum RoomType {DEFAULT, START, END, UNMOVABLE, UNMOVABLE_START, UNMOVABLE_END}
    public enum WallState { NONE, DOORWAY, GATE, KEYED_DOOR }

    private final RoomType type;
    private final WallState wallX;
    private final WallState wallY;

    private static final int GATE_MID_PX = 109; // from the top of the walls image to the middle of a gate or door
    private static final int WALL_MID_PX = 81; // from the top of the walls image to the middle of a wall's face (its height, between the top and where it meets the floor) by the doorway's center
    private static final int GATE_X_PX = 139, GATE_Y_X_PX = 43; // from the left of the walls image: the wall along -x, the wall along -y

    private final RoomArt art;
    private final Connector[] connectors = new Connector[4];
    private final Spritesheet sheetX, sheetY; // what is drawn in the doorway of each wall that has a gate or a door
    private float wallXOpen = 0f, wallYOpen = 0f; // 1 means the gate is fully open
    private boolean unlockedX, unlockedY; // a keyed door that has been unlocked opens by itself and stays open

    public RoomType getType() { return type; }

    /** True if the player can never slide this room: start and end rooms are always fixed, and so is any room marked unmovable. */
    public boolean isFixed() { return type == RoomType.UNMOVABLE || type == RoomType.UNMOVABLE_START || type == RoomType.UNMOVABLE_END; }
    private int gridX, gridY;
    public static final int TILES = 5; // Floor is split into a square grid

    // Each room has a back wall along its -x edge and its -y edge. Walls sit inside the cell, so the floor you can
    // stand on is inset from those edges, except through the doorway. All in grid units; tune with the debug overlay (DebugView).
    public static final float WALL_THICKNESS = 0.12f;
    // Props are placed on a TILES by TILES grid laid over the floor you can stand on: from the inner face of the two back
    // walls to the open edges. A tile is this big (grid units), so a footprint of one tile fills a tile exactly.
    public static final float FLOOR_START = WALL_THICKNESS - 0.5f; // where the grid starts, from the room's center, along x and y
    public static final float TILE_SIZE = (1f - WALL_THICKNESS) / TILES;
    public static final float DOOR_CENTER = 0.05f; // measured along the wall from its middle (negative is toward the back corner)
    public static final float DOOR_HALF_WIDTH = 0.16f;
    public static final int WALL_X = 1; // the wall along the -x edge
    public static final int WALL_Y = 2; // the wall along the -y edge

    private Texture wallsTexture;
    private Texture floorTexture;

    private float wallOpacity = 1f;
    private float floorOpacity = 1f;

    private static final float cx = 0, cy = 0; // Where room (0,0) is in the world
    // The top of the floor only, not the whole floor image (which also has the slab under it)
    private static final float SURFACE_W_PX = 212f;
    private static final float SURFACE_H_PX = 106f;
    private static final float STEP_X_PX = SURFACE_W_PX / 2f;
    private static final float STEP_Y_PX = SURFACE_H_PX / 2f;
    private static final float OFFSET_PX = 60f;

    private static final float stepX = STEP_X_PX / Config.PIXELS_PER_UNIT;
    private static final float stepY = STEP_Y_PX / Config.PIXELS_PER_UNIT;

    private static final float SLIDE_SECONDS = 0.3f;
    public static final int DOOR_FRAMES = 76; // frames in a door's art
    private static final int DOOR_SLIDE_FRAME = 23, DOOR_CLEAR_FRAME = 46; // the frame a door starts to slide out of the doorway (before it only the keyhole lights up), and the first it can be walked through
    private static final float DOOR_OPEN_SECONDS = 3.3f;
    // A sliding room only stops on positions that are a whole number of sprite pixels apart: 1/53 of a cell moves it 2
    // pixels along x and 1 along y (STEP_X_PX is twice STEP_Y_PX). Everything in the room and everything it carries
    // then moves by the same whole pixels, so none of it rounds differently from the rest and shakes.
    private static final int SLIDE_STEPS = (int) STEP_Y_PX;
    private boolean sliding = false;
    private final Array<Interactable> props = new Array<>();
    private float liftX, liftY; // extra draw offset in world units, used by the ending to raise the room
    private float visX, visY; // where the room is drawn, in grid units (trails the cell while sliding)
    private float fromX, fromY; // where the current slide started
    private float slideProgress; // 0 - 1

    private float floorPxX() { return STEP_X_PX * (visY - visX) - floorTexture.getWidth() / 2f; }
    // The surface is at the top of the image, so its center is SURFACE_H_PX / 2 below the top
    private float floorPxY() { return -STEP_Y_PX * (visX + visY) - (floorTexture.getHeight() - SURFACE_H_PX / 2f); }
    private static float snapPx(float px) { return Math.round(px) / Config.PIXELS_PER_UNIT; }
    private static float onPixelGrid(float g) { return Math.round(g * SLIDE_STEPS) / (float) SLIDE_STEPS; }

    private final Drawable walls = new Drawable() {
        @Override
        public float getDepth() {
            return gridX + gridY;
        }
        @Override
        public void draw(SpriteBatch batch) {
            batch.draw(wallsTexture,
                snapPx(floorPxX()) + liftX,
                snapPx(floorPxY() + OFFSET_PX) + liftY,
                wallsTexture.getWidth() / Config.PIXELS_PER_UNIT,
                wallsTexture.getHeight() / Config.PIXELS_PER_UNIT);
        }
        @Override
        public float getOpacity() {
            return wallOpacity;
        }
    };

    private final Drawable floor = new Drawable() {
        @Override
        public float getDepth() {
            return gridX + gridY - 1000; // Floor should be behind everything
        }
        @Override
        public void draw(SpriteBatch batch) {
            batch.draw(floorTexture,
                snapPx(floorPxX()) + liftX,
                snapPx(floorPxY()) + liftY,
                floorTexture.getWidth() / Config.PIXELS_PER_UNIT,
                floorTexture.getHeight() / Config.PIXELS_PER_UNIT);
        }
        @Override
        public float getOpacity() {
            return floorOpacity;
        }
    };

    private final Drawable gateX = new Drawable() {
        @Override
        public float getDepth() { return gridX + gridY + 0.01f; }
        @Override
        public void draw(SpriteBatch batch) { drawGate(batch, sheetX, wallXOpen, GATE_X_PX); }
        @Override
        public float getOpacity() { return wallOpacity; }
    };

    private final Drawable gateY = new Drawable() {
        @Override
        public float getDepth() { return gridX + gridY + 0.01f; }
        @Override
        public void draw(SpriteBatch batch) { drawGate(batch, sheetY, wallYOpen, GATE_Y_X_PX); }
        @Override
        public float getOpacity() { return wallOpacity; }
    };

    private void drawGate(SpriteBatch batch, Spritesheet sheet, float open, int leftPx) {
        int frames = sheet.cols();
        int frameW = sheet.frameWidth();
        int frameH = sheet.frameHeight();
        int frame = Math.round(MathUtils.clamp(open, 0f, 1f) * (frames - 1));
        float x = snapPx(floorPxX()) + leftPx / Config.PIXELS_PER_UNIT + liftX;
        float y = snapPx(floorPxY() + OFFSET_PX) + (wallsTexture.getHeight() - GATE_MID_PX - frameH / 2f) / Config.PIXELS_PER_UNIT + liftY;
        batch.draw(sheet.texture(), x, y, frameW / Config.PIXELS_PER_UNIT, frameH / Config.PIXELS_PER_UNIT,
            frame * frameW, 0, frameW, frameH, false, false);
    }

    /** World position of the middle of the top of the art in a wall's doorway (WALL_X or WALL_Y), which is where a popup over it stands. Not lifted, like the props'. */
    public float getDoorTopX(int wall) {
        Spritesheet sheet = wall == WALL_X ? sheetX : sheetY;
        return snapPx(floorPxX()) + ((wall == WALL_X ? GATE_X_PX : GATE_Y_X_PX) + sheet.frameWidth() / 2f) / Config.PIXELS_PER_UNIT;
    }

    /** How far along a wall, in grid units, a picture this many pixels wide reaches: a grid unit along either wall is STEP_X_PX across the screen. */
    public static float alongWall(int widthPx) { return widthPx / STEP_X_PX; }

    /**
     * Where along a wall (WALL_X or WALL_Y) its bare stretch is centered, in grid units from the wall's middle (negative is
     * toward the back corner): between the corner and the doorway if there is one, else along the whole face.
     */
    public float getWallCenter(int wall) {
        float start = WALL_THICKNESS - 0.5f; // the face starts at the inner face of the other wall
        float end = (wall == WALL_X ? wallX : wallY) == WallState.NONE ? 0.5f : DOOR_CENTER - DOOR_HALF_WIDTH;
        return (start + end) / 2f;
    }

    /** World position of the middle of a wall's bare stretch, across and up the screen: where something hung on the wall is centered. Not lifted, like the props'. */
    public float getWallMidX(int wall) {
        float px = wallsTexture.getWidth() / 2f + (wall == WALL_X ? 1 : -1) * STEP_X_PX * (getWallCenter(wall) + 0.5f - WALL_THICKNESS);
        return snapPx(floorPxX()) + Math.round(px) / Config.PIXELS_PER_UNIT;
    }

    public float getWallMidY(int wall) {
        float px = wallsTexture.getHeight() - WALL_MID_PX - STEP_Y_PX * (getWallCenter(wall) - DOOR_CENTER); // the wall slopes down as it goes along
        return snapPx(floorPxY() + OFFSET_PX) + Math.round(px) / Config.PIXELS_PER_UNIT;
    }

    public float getDoorTopY(int wall) {
        Spritesheet sheet = wall == WALL_X ? sheetX : sheetY;
        return snapPx(floorPxY() + OFFSET_PX) + (wallsTexture.getHeight() - GATE_MID_PX + sheet.frameHeight() / 2f) / Config.PIXELS_PER_UNIT;
    }

    /** Moves everything drawn for this room in world units. */
    public void setLift(float x, float y) { liftX = x; liftY = y; }
    public float getLiftX() { return liftX; }
    public float getLiftY() { return liftY; }

    /** Puts a prop in this room. Its position is a tile of this room, so it moves, fades and lifts with it. */
    public void add(Interactable prop) {
        prop.setRoom(this);
        props.add(prop);
    }

    public Array<Interactable> getProps() {
        return props;
    }

    public void collectDrawables(Array<Drawable> drawables){
        drawables.add(walls);
        drawables.add(floor);
        if (hasDoor(wallX)) drawables.add(gateX);
        if (hasDoor(wallY)) drawables.add(gateY);
        drawables.addAll(props);
    }

    public Room(int x, int y, RoomArt art, RoomType type, WallState wallX, WallState wallY, Key.KeyType keyX, Key.KeyType keyY, boolean[] connectors){
        this.art = art;
        gridX = x;
        gridY = y;
        visX = x;
        visY = y;

        this.type = type;

        this.wallX = wallX;
        this.wallY = wallY;
        sheetX = wallX == WallState.KEYED_DOOR ? art.doorRight[keyX.ordinal()] : art.gateRight;
        sheetY = wallY == WallState.KEYED_DOOR ? art.doorLeft[keyY.ordinal()] : art.gateLeft;

        wallsTexture = art.wallsFor(wallX, wallY);
        floorTexture = art.floor;

        for (int d = 0; d < 4; d++){
            // N, E, S, W Connectors
            this.connectors[d] = connectors[d] ? new Connector() : null;
        }
    }

    public void update(float delta) {
        if (unlockedX) wallXOpen = openDoor(wallXOpen, delta);
        if (unlockedY) wallYOpen = openDoor(wallYOpen, delta);
        if (!sliding) return;
        slideProgress = Math.min(1f, slideProgress + delta / SLIDE_SECONDS);
        float t = Interpolation.sine.apply(slideProgress);
        visX = onPixelGrid(fromX + (gridX - fromX) * t);
        visY = onPixelGrid(fromY + (gridY - fromY) * t);
        if (slideProgress >= 1f) {
            sliding = false;
            visX = gridX;
            visY = gridY;
        }
    }

    /** Opens a door a little more. Its sound is for the moment it starts to slide. */
    private float openDoor(float open, float delta) {
        float now = Math.min(1f, open + delta / DOOR_OPEN_SECONDS);
        if (doorFrame(open) < DOOR_SLIDE_FRAME && doorFrame(now) >= DOOR_SLIDE_FRAME) Audio.playAt(Audio.GATE_OPEN, gridX, gridY, 1f, 0.15f);
        return now;
    }

    /** The frame of a door's art drawn at this open amount. */
    private static int doorFrame(float open) {
        return Math.round(open * (DOOR_FRAMES - 1));
    }

    /**
     * Moves the room to a new cell with a sliding animation.
     * Room belongs to new cell right away, visuals then catch up
     */
    public void slideTo(int gridX, int gridY) {
        fromX = visX;
        fromY = visY;
        this.gridX = gridX;
        this.gridY = gridY;
        slideProgress = 0f;
        sliding = true;
    }

    public int getGridX() {
        return gridX;
    }

    public int getGridY() {
        return gridY;
    }

    public void setGrid(int gridX, int gridY){
        this.gridX = gridX;
        this.gridY = gridY;
        visX = gridX;
        visY = gridY;
        sliding = false;
    }

    public float getVisX() {
        return visX;
    }

    public float getVisY() {
        return visY;
    }

    public static float worldX(float gridX, float gridY) {
        return cx + stepX * (gridY - gridX);
    }

    public static float worldY(float gridX, float gridY) {
        return cy - stepY * (gridX + gridY);
    }

    /** Offset from the room's center to the center of tile t (0 to TILES - 1, or between: 1.5 is the edge between tiles 1 and 2), in grid units. Tile 0 is against the back wall. */
    public static float tileOffset(float t) {
        return FLOOR_START + (t + 0.5f) * TILE_SIZE;
    }

    public float tileDrawX(float tileX, float tileY, float itemWidthPx) {
        float gx = visX + tileOffset(tileX);
        float gy = visY + tileOffset(tileY);
        return snapPx(STEP_X_PX * (gy - gx) - itemWidthPx / 2f);
    }

    /**
     * World y of the point a prop on this tile stands on, (reachX, reachY) grid units in front of the tile's
     * center. The prop's lowest visible pixel is drawn here.
     */
    public float tileFootY(float tileX, float tileY, float reachX, float reachY) {
        float gx = visX + tileOffset(tileX) + reachX;
        float gy = visY + tileOffset(tileY) + reachY;
        return snapPx(-STEP_Y_PX * (gx + gy));
    }

    public float getWallOpacity() {
        return wallOpacity;
    }

    public void setWallOpacity(float opacity) { this.wallOpacity = opacity; }

    public float getFloorOpacity() {
        return floorOpacity;
    }

    public void setFloorOpacity(float opacity) {
        this.floorOpacity = opacity;
    }

    public void setOpacity(float opacity) {
        this.wallOpacity = opacity;
        this.floorOpacity = opacity;
    }

    /** Which back walls (WALL_X, WALL_Y bits) a box centered on (x, y) with half extents (hw, hh) touches in this room. */
    public int wallsTouched(float x, float y, float hw, float hh) {
        float ox = x - gridX, oy = y - gridY; // from this room's center
        boolean inX = ox + hw > -0.5f && ox - hw < 0.5f;
        boolean inY = oy + hh > -0.5f && oy - hh < 0.5f;
        int touched = 0;
        if (inY && ox + hw > -0.5f && ox - hw < -0.5f + WALL_THICKNESS) touched |= WALL_X;
        if (inX && oy + hh > -0.5f && oy - hh < -0.5f + WALL_THICKNESS) touched |= WALL_Y;
        return touched;
    }

    /** True if the box runs into this room's walls: it touches one anywhere but fully inside the doorway. */
    public boolean blocks(float x, float y, float hw, float hh) {
        int touched = wallsTouched(x, y, hw, hh);
        if ((touched & WALL_X) != 0 && (!passable(wallX, wallXOpen) || exceedsDoorways(y - gridY, hh))) return true;
        if ((touched & WALL_Y) != 0 && (!passable(wallY, wallYOpen) || exceedsDoorways(x - gridX, hw))) return true;
        return false;
    }

    private boolean passable(WallState s, float open) {
        return s == WallState.DOORWAY || (s == WallState.GATE && open >= 0.45f) || (s == WallState.KEYED_DOOR && doorFrame(open) >= DOOR_CLEAR_FRAME);
    }

    private static boolean hasDoor(WallState s) {
        return s == WallState.GATE || s == WallState.KEYED_DOOR;
    }

    private static boolean exceedsDoorways(float along, float half) {
        return !(along - half >= DOOR_CENTER - DOOR_HALF_WIDTH) || !(along + half <= DOOR_CENTER + DOOR_HALF_WIDTH);
    }

    public boolean isSliding() {
        return sliding;
    }

    public WallState getWallX() {
        return wallX;
    }

    public WallState getWallY() {
        return wallY;
    }

    public boolean isWallXOpen() {
        return passable(wallX, wallXOpen);
    }

    public boolean isWallYOpen() {
        return passable(wallY, wallYOpen);
    }

    /** Opens the keyed door in this wall (WALL_X or WALL_Y). */
    public void unlock(int wall) {
        if (wall == WALL_X) unlockedX = true;
        else unlockedY = true;
    }

    public boolean isUnlocked(int wall) {
        return wall == WALL_X ? unlockedX : unlockedY;
    }

    public float getWallXOpenAmount() { return wallXOpen; }
    public float getWallYOpenAmount() { return wallYOpen; }
    public void setWallXOpenAmount(float open) { wallXOpen = MathUtils.clamp(open, 0f, 1f); }
    public void setWallYOpenAmount(float open) { wallYOpen = MathUtils.clamp(open, 0f, 1f); }

    /** Directions go in order of N, E, S, W */
    public Connector getConnector(int dir) {
        return connectors[dir];
    }

    public void rotateConnectors() {
        Connector[] turned = new Connector[4];
        for (int d = 0; d < 4; d++) turned[(d + 1) % 4] = connectors[d];
        System.arraycopy(turned, 0, connectors, 0, 4);
    }

    public static class Connector {
        private boolean linked;
        private boolean flowingInward;
        private float litFrom, litTo;

        public boolean isLinked() { return linked; }
        public void setLinked(boolean linked) { this.linked = linked; }
        public boolean isInward() { return flowingInward; }
        public void setInward(boolean inward) { this.flowingInward = inward; }
        public float getLitFrom() { return litFrom; }
        public float getLitTo() { return litTo; }
        public boolean isLit() { return litTo > litFrom; }

        public void setLit(float from, float to) {
            from = Math.max(0f, Math.min(1f, from));
            to = Math.max(0f, Math.min(1f, to));
            litFrom = Math.min(from, to);
            litTo = Math.max(from, to);
        }

        public void clearLit() {
            litFrom = 0f;
            litTo = 0f;
        }
    }
}
