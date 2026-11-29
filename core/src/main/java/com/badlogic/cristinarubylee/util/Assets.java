package com.badlogic.cristinarubylee.util;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ImmediateModeRenderer20;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.utils.ObjectMap;

/**
 * Everything that is expensive to create and the same for every level: textures, shaders. It is built once while
 * the game starts so that opening a level, or going back to the menu, no longer pays for it again.
 * Nothing here belongs to a screen, so GDXRoot.dispose() is in charge of disposal
 */
public final class Assets {
    /** Textures the game always needs. Loaded one at a time during start-up so the progress bar can move. */
    public static final String[] FILEPATHS = {
        "player/walk.png", "player/idle.png", "player/interact.png", "player/sleep.png",
        "room/walls_0_0.png", "room/walls_0_1.png", "room/walls_1_0.png", "room/walls_1_1.png",
        "room/floor.png", "room/left_gate.png", "room/right_gate.png", "room/left_circle_door.png", "room/right_circle_door.png",
        "room/props/lectern.png", "room/props/tablet.png", "room/props/lectern_runes.png", "room/props/key_circle.png", "room/props/rotator.png",
        "room/glow_halo.png", "room/glow_strip.png", "room/glow_cap.png",
        "ui/interact_popup.png", "ui/speech_box.png", "ui/speech_tail.png", "ui/sleep_z.png", "ui/icon_pause.png", "ui/icon_pause_hover.png",
        "ending/background.png", "ending/foreground.png"
    };

    private static final ObjectMap<String, Texture> textures = new ObjectMap<>(); // a null value means the file is missing
    private static Texture black; // 1x1 white, tinted with the batch colour to fade things to black
    private static TiltShiftFilter tiltShift;
    private static PixelUpscaleFilter pixelUpscale;
    private static ShaderProgram shapeShader;

    private Assets() { }

    /** The texture for this path, loaded the first time it is asked for. Never dispose it. */
    public static Texture texture(String path) {
        Texture t = textures.get(path);
        if (t == null) {
            t = new Texture(Gdx.files.internal(path));
            textures.put(path, t);
        }
        return t;
    }

    /** Like texture, but null if the file isn't there. */
    /** The rows of a text file: each trimmed (which also takes off Windows line ends), without the byte order mark some editors save at the start. */
    public static String[] lines(String path) {
        String[] rows = Gdx.files.internal(path).readString("UTF-8").replace("\uFEFF", "").split("\n");
        for (int i = 0; i < rows.length; i++) rows[i] = rows[i].trim();
        return rows;
    }

    public static Texture textureOrNull(String path) {
        if (textures.containsKey(path)) return textures.get(path);
        Texture t = Gdx.files.internal(path).exists() ? texture(path) : null;
        if (t == null) textures.put(path, null);
        return t;
    }

    /** A 1x1 white texture. */
    public static Texture black() {
        if (black == null) {
            Pixmap pixel = new Pixmap(1, 1, Pixmap.Format.RGBA8888);
            pixel.setColor(Color.WHITE);
            pixel.fill();
            black = new Texture(pixel);
            pixel.dispose();
        }
        return black;
    }

    public static TiltShiftFilter tiltShift() {
        if (tiltShift == null) tiltShift = new TiltShiftFilter();
        return tiltShift;
    }

    public static PixelUpscaleFilter pixelUpscale() {
        if (pixelUpscale == null) pixelUpscale = new PixelUpscaleFilter();
        return pixelUpscale;
    }

    /** The shader a ShapeRenderer makes for itself, made once. Hand it to new ShapeRenderer(5000, shader). */
    public static ShaderProgram shapeShader() {
        if (shapeShader == null) shapeShader = ImmediateModeRenderer20.createDefaultShader(false, true, 0);
        return shapeShader;
    }

    /**
     * Draws a few pixels with every shader the game uses. WebGL often leaves the real compile and link to the first
     * draw, which would freeze the first frame the player sees. Call once, after the shaders exist.
     */
    public static void warmUp(SpriteBatch batch) {
        final int size = 8;
        FrameBuffer fbo = new FrameBuffer(Pixmap.Format.RGBA8888, size, size, false);
        fbo.begin();
        batch.getProjectionMatrix().setToOrtho2D(0, 0, size, size);

        batch.setShader(null);
        batch.begin();
        batch.draw(black(), 0, 0, size, size);
        batch.end();

        batch.setShader(tiltShift().getShader());
        batch.begin();
        tiltShift().setUniforms(size, size, 0f, 1f);
        batch.draw(black(), 0, 0, size, size);
        batch.end();

        batch.setShader(pixelUpscale().getShader());
        batch.begin();
        pixelUpscale().setUniforms(size, size, 1f);
        batch.draw(black(), 0, 0, size, size);
        batch.end();
        batch.setShader(null);

        ShapeRenderer shapes = new ShapeRenderer(16, shapeShader());
        shapes.getProjectionMatrix().setToOrtho2D(0, 0, size, size);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        shapes.rect(0, 0, size, size);
        shapes.end();
        shapes.dispose(); // does not dispose the shader: it was handed in

        fbo.end();
        fbo.dispose();
    }

    public static void dispose() {
        for (Texture t : textures.values()) if (t != null) t.dispose();
        textures.clear();
        if (black != null) black.dispose();
        black = null;
        if (tiltShift != null) tiltShift.dispose();
        tiltShift = null;
        if (pixelUpscale != null) pixelUpscale.dispose();
        pixelUpscale = null;
        if (shapeShader != null) shapeShader.dispose();
        shapeShader = null;
    }
}
