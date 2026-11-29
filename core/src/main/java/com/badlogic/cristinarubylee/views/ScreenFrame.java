package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.PixelUpscaleFilter;
import com.badlogic.cristinarubylee.util.TiltShiftFilter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.Viewport;

/**
 * The window side of the game: the low-res buffers everything is drawn into (the world, the popups, the UI, and the top layer), and how they are
 * scaled, centred and letterboxed onto the window. The screen draws into the buffers between begin...() and end(), then blit()s.
 */
public class ScreenFrame {
    private static final float PPU = Config.PIXELS_PER_UNIT;
    private static final Color BACKGROUND = new Color(0.1f, 0.1f, 0f, 1f); // behind the world, and the bars around it
    private static final float MIN_ASPECT = Config.WORLD_WIDTH / Config.WORLD_HEIGHT; // the view you designed: never narrower
    private static final float MAX_ASPECT = 21f / 9f;
    /**
     * Spare buffer pixels around the visible area. The camera's sub-pixel offset slides the buffer by less than one
     * buffer pixel, and this keeps its edge from ever showing.
     */
    public static final int PAD = 1;

    private final SpriteBatch batch;
    private final Viewport viewport; // the world's: kept the size of the buffer
    // Shared by every screen and made at start-up (see Assets): do not dispose them here
    private final TiltShiftFilter tiltShift = Assets.tiltShift();
    private final PixelUpscaleFilter pixelUpscale = Assets.pixelUpscale();
    private final Texture black = Assets.black(); // 1x1, stretched over the window to dim or fade it

    private final int baseW, baseH; // narrowest visible area (MIN_ASPECT) and its height, in pixels
    private FrameBuffer worldFbo;
    private FrameBuffer overlayFbo; // the popups: not blurred, but shifted with the world so they stay glued to it
    private FrameBuffer uiFbo;
    private FrameBuffer topFbo; // over everything, and over the dimming of everything: the pause menu
    private FrameBuffer drawing; // the one between begin...() and end()
    private int visBufW; // width of the visible area in buffer pixels
    private int fboW, fboH; // current buffer size in pixels, including PAD on every side
    private int screenW, screenH; // window size in pixels
    private float scale = 1f; // window pixels per buffer pixel (usually fractional)
    private float blitX, blitY, blitW, blitH; // where the whole buffer lands on screen (x/y can be negative = cropped)
    private float visX, visY, visW, visH; // the part of it that is shown, on screen
    private float cropV = 0f; // fraction of buffer height that is PAD, off each of the top and bottom

    public ScreenFrame(SpriteBatch batch, Viewport viewport) {
        this.batch = batch;
        this.viewport = viewport;
        visBufW = baseW = Math.round(Config.WORLD_WIDTH * PPU);
        baseH = Math.round(Config.WORLD_HEIGHT * PPU);
        rebuildBuffers(baseW + 2 * PAD, baseH + 2 * PAD); // until the first resize() says otherwise
    }

    /** (Re)creates the off-screen buffers at the given pixel size and resizes the world viewport to match. */
    private void rebuildBuffers(int w, int h) {
        if (worldFbo != null && w == fboW && h == fboH) return;
        dispose();

        fboW = w;
        fboH = h;

        worldFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        // Linear: the tilt-shift blur needs it. The shader picks UVs itself (sharp bilinear) to keep the sharp band crisp.
        worldFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        overlayFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        overlayFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear); // like the UI buffer

        uiFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        // Linear too: PixelUpscaleFilter picks the exact pixel itself, same as the tilt-shift does for the world
        uiFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        // World stays in world units; screen bounds are pinned to the buffer's pixel size
        // so the camera is set up correctly; the GL viewport itself is set to the buffer size in beginWorld().
        topFbo = new FrameBuffer(Pixmap.Format.RGBA8888, w, h, false);
        topFbo.getColorBufferTexture().setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);

        viewport.setWorldSize(w / PPU, h / PPU);
        viewport.update(w, h, true);
    }

    public void resize(int width, int height) {
        screenW = width;
        screenH = height;

        // The visible area is always baseH buffer pixels tall. Its width follows the window, between MIN_ASPECT
        // and MAX_ASPECT.
        if (width / (float) height < MIN_ASPECT) {
            // Narrower than the narrowest view: fit the width, bars above and below
            scale = width / (float) baseW;
            visBufW = baseW;
        } else {
            // Fit the height. Wider windows see more world at the sides; past MAX_ASPECT the rest is bars
            scale = height / (float) baseH;
            int maxW = even(Math.round(baseH * MAX_ASPECT));
            visBufW = Math.min(maxW, even((int) Math.ceil(width / scale)));
        }
        rebuildBuffers(visBufW + 2 * PAD, baseH + 2 * PAD);

        // The whole buffer, centered. The padding hangs off the edges of the visible part.
        blitW = fboW * scale;
        blitH = fboH * scale;
        // On whole window pixels, so at a whole-number scale the buffer pixels line up with the screen's and stay crisp
        blitX = Math.round((width - blitW) / 2f);
        blitY = Math.round((height - blitH) / 2f);

        // The part that is shown (the buffer minus its padding)
        visW = visBufW * scale;
        visH = baseH * scale;
        visX = blitX + PAD * scale;
        visY = blitY + PAD * scale;

        // Used by the tilt-shift shader so the focus band is centered on the visible part, not the buffer.
        cropV = PAD / (float) fboH;
    }

    private static int even(int n) {
        return (n + 1) & ~1;
    }

    /** The world's buffer, opaque. */
    public void beginWorld() {
        worldFbo.begin();
        drawing = worldFbo;
        viewport.apply();
        // The buffer is sized in real pixels. viewport.apply() scales its GL viewport on HiDPI screens (Retina, browser
        // zoom), so set it back to the exact buffer size.
        Gdx.gl.glViewport(0, 0, fboW, fboH);
        ScreenUtils.clear(BACKGROUND.r, BACKGROUND.g, BACKGROUND.b, 1f); // keep alpha at 1
    }

    /** The popups' buffer, on a transparent background: they skip the tilt-shift blur, but are placed with the world camera. */
    public void beginOverlay() {
        begin(overlayFbo);
    }

    /** The UI's buffer, on a transparent background. */
    public void beginUi() {
        begin(uiFbo);
    }

    private void begin(FrameBuffer fbo) {
        fbo.begin();
        drawing = fbo;
        ScreenUtils.clear(0, 0, 0, 0);
        Gdx.gl.glViewport(0, 0, fboW, fboH);
    }

    /** The top layer's buffer, on a transparent background. */
    public void beginTop() {
        begin(topFbo);
    }

    public void end() {
        drawing.end();
    }

    /**
     * Draws the buffers to the window, stretched by `scale`. Only the visible part is drawn: the padding around the buffer
     * and anything outside the bars is cut off by the scissor box. The world and the popups are shifted by the camera's leftover
     * sub-pixel movement (world units), the UI stays put. dim darkens the world only (0 = not at all), so the UI stays bright;
     * topDim darkens everything under the top layer.
     */
    public void blit(float subX, float subY, float dim, float topDim) {
        // leftover sub-pixel movement, converted to whole window pixels
        int offX = Math.round(-subX * PPU * scale);
        int offY = Math.round(-subY * PPU * scale);

        int backW = Gdx.graphics.getBackBufferWidth();
        int backH = Gdx.graphics.getBackBufferHeight();
        Gdx.gl.glViewport(0, 0, backW, backH);
        ScreenUtils.clear(BACKGROUND.r, BACKGROUND.g, BACKGROUND.b, 1f); // the bars are the background color too
        batch.getProjectionMatrix().setToOrtho2D(0, 0, screenW, screenH);
        batch.setColor(Color.WHITE);

        // The scissor box is in back-buffer pixels, which differ from window units on HiDPI screens
        float toBack = backW / (float) screenW;
        int clipX0 = Math.max(0, Math.round(visX * toBack));
        int clipY0 = Math.max(0, Math.round(visY * toBack));
        int clipX1 = Math.min(backW, Math.round((visX + visW) * toBack));
        int clipY1 = Math.min(backH, Math.round((visY + visH) * toBack));
        Gdx.gl.glEnable(GL20.GL_SCISSOR_TEST);
        Gdx.gl.glScissor(clipX0, clipY0, Math.max(0, clipX1 - clipX0), Math.max(0, clipY1 - clipY0));

        // World through the tilt-shift filter (which also does the sharp-bilinear scaling)
        batch.setShader(tiltShift.getShader());
        batch.begin();
        tiltShift.setUniforms(fboW, fboH, cropV, scale);
        batch.draw(worldFbo.getColorBufferTexture(),
            blitX + offX, blitY + offY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.end();

        if (dim > 0f) {
            batch.setShader(null); // plain colour, not the tilt-shift
            batch.begin();
            batch.setColor(0f, 0f, 0f, dim);
            batch.draw(black, visX, visY, visW, visH);
            batch.setColor(Color.WHITE);
            batch.end();
        }

        // Popups, then the UI, on top, with the same sharp-bilinear scaling. The popups move with the world; the UI stays put.
        batch.setShader(pixelUpscale.getShader());
        batch.begin();
        pixelUpscale.setUniforms(fboW, fboH, scale);
        batch.draw(overlayFbo.getColorBufferTexture(),
            blitX + offX, blitY + offY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.draw(uiFbo.getColorBufferTexture(),
            blitX, blitY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.end();

        if (topDim > 0f) {
            batch.setShader(null);
            batch.begin();
            batch.setColor(0f, 0f, 0f, topDim);
            batch.draw(black, visX, visY, visW, visH);
            batch.setColor(Color.WHITE);
            batch.end();
        }
        batch.setShader(pixelUpscale.getShader());
        batch.begin();
        batch.draw(topFbo.getColorBufferTexture(),
            blitX, blitY, blitW, blitH,
            0, 0, fboW, fboH,
            false, true);
        batch.end();
        Gdx.gl.glDisable(GL20.GL_SCISSOR_TEST);
        batch.setShader(null); // the world and UI passes next frame draw with the default shader
    }

    /** Black over the whole window, drawn after the blit. (In the UI buffer a see-through draw would be applied twice.) */
    public void fade(float alpha) {
        if (alpha <= 0f) return;
        batch.begin();
        batch.setColor(0f, 0f, 0f, alpha);
        batch.draw(black, 0, 0, screenW, screenH);
        batch.setColor(Color.WHITE);
        batch.end();
    }

    /** The mouse in buffer pixels, y up. */
    public float mouseX() {
        return (Gdx.input.getX() - blitX) / scale;
    }

    public float mouseY() {
        return fboH - (Gdx.input.getY() - (screenH - blitY - blitH)) / scale; // the window's y is measured from the top
    }

    /** Where the buffer is drawn in the window (left and top edge in window pixels), and window pixels per buffer pixel, for mouse conversion elsewhere. */
    public float getBlitX() {
        return blitX;
    }

    public float getBlitTopY() {
        return screenH - blitY - blitH;
    }

    public float getScale() {
        return scale;
    }

    public int getBufferW() {
        return fboW;
    }

    public int getBufferH() {
        return fboH;
    }

    /** Width of the visible area in buffer pixels. */
    public int getVisibleW() {
        return visBufW;
    }

    /** Height of the visible area in buffer pixels. */
    public int getVisibleH() {
        return baseH;
    }

    public void dispose() {
        if (worldFbo != null) worldFbo.dispose();
        if (overlayFbo != null) overlayFbo.dispose();
        if (uiFbo != null) uiFbo.dispose();
        if (topFbo != null) topFbo.dispose();
    }
}
