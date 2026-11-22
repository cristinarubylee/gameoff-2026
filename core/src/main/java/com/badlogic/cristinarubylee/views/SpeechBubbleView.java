package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.controllers.SpeechController;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.PixelFont;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Align;
import com.badlogic.gdx.utils.viewport.Viewport;

public class SpeechBubbleView {
    private static final float GAP = 0.1f; // space between the player's head and the bubble's tail
    private static final int MAX_TEXT_WIDTH = 60; // the widest a line of text can be, in art pixels, before it wraps
    private static final int PAD_X = 5, PAD_Y = 6; // art pixels between the box's outline and the text
    private static final int PATCH = 3; // the box image has 3 pixel corners and a 1 pixel stretchy middle
    private static final float EDGE_MARGIN = 0.25f; // keeps the bubble this far inside the visible area (world units)
    private static final Color EMPHASIS = new Color(0.34f, 0.55f, 0.27f, 1f); // *words* in the script: the green of the device's accent

    private final Viewport viewport;
    private final Player player;
    private final SpeechController speech;
    private final NinePatch box;
    private final Texture tail;
    private final BitmapFont font;
    private final GlyphLayout layout = new GlyphLayout();
    private final float pixel = 1f / Config.PIXELS_PER_UNIT; // one art pixel, in world units

    private float alpha;
    private String text = ""; // the line being shown (kept while the bubble fades out)
    private boolean[] emphasis = new boolean[0]; // for each letter of text: is it emphasised

    /** boxTexture: ui/speech_box.png (7x7, 3 pixel corners). tailTexture: ui/speech_tail.png. */
    public SpeechBubbleView(Viewport viewport, Player player, SpeechController speech, Texture boxTexture, Texture tailTexture) {
        this.viewport = viewport;
        this.player = player;
        this.speech = speech;
        boxTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        tailTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
        box = new NinePatch(new TextureRegion(boxTexture), PATCH, PATCH, PATCH, PATCH);
        box.scale(pixel, pixel); // the patch is measured in pixels; this makes it world units
        tail = tailTexture;
        font = PixelFont.create();
        font.getData().setScale(pixel); // one font pixel = one art pixel
        font.setUseIntegerPositions(false); // we are in world units, so every position is snapped to a pixel by hand below
        font.getData().markupEnabled = true; // the emphasised letters are drawn with a colour tag
    }

    /** visible: false while the game isn't in a state where the player should be talking; the bubble fades out. */
    public void render(SpriteBatch batch, float delta, boolean visible) {
        boolean speaking = visible && speech.isSpeaking();
        alpha = MathUtils.lerp(alpha, speaking ? 1f : 0f, 1f - (float) Math.exp(-15f * delta));
        if (speech.isSpeaking() && speech.getText() != text) { // a new line: measure it, wrapped
            text = speech.getText();
            emphasis = speech.getEmphasis();
            layout.setText(font, markup(text.length(), 1f), Color.WHITE, MAX_TEXT_WIDTH * pixel, Align.left, true);
        }
        if (text.isEmpty() || alpha < 0.01f) return;
        // While speaking, show what has been typed. While fading out, the whole line stays.
        int count = speech.isSpeaking() ? speech.getShown() : text.length();

        float boxW = Math.round(layout.width / pixel) * pixel + 2 * PAD_X * pixel;
        float boxH = Math.round(layout.height / pixel) * pixel + 2 * PAD_Y * pixel;
        float tailW = tail.getWidth() * pixel, tailH = tail.getHeight() * pixel;

        // Above the player's head, snapped to whole pixels like the player is, and kept inside the visible area
        float headX = player.getWorldX();
        float x = snap(headX - boxW / 2f);
        float y = snap(player.getWorldY() + Player.getSpriteHeight() + GAP + tailH - pixel); // the tail overlaps the box's bottom outline by a pixel
        OrthographicCamera cam = (OrthographicCamera) viewport.getCamera();
        float left = cam.position.x - viewport.getWorldWidth() / 2f + EDGE_MARGIN;
        float right = cam.position.x + viewport.getWorldWidth() / 2f - EDGE_MARGIN;
        float top = cam.position.y + viewport.getWorldHeight() / 2f - EDGE_MARGIN;
        x = snap(MathUtils.clamp(x, left, Math.max(left, right - boxW)));
        y = snap(Math.min(y, top - boxH));
        float tailX = snap(MathUtils.clamp(headX - tailW / 2f, x + 3 * pixel, x + boxW - 3 * pixel - tailW)); // stays under the box, pointing at the head

        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();
        batch.setColor(1f, 1f, 1f, alpha);
        box.draw(batch, x, y, boxW, boxH);
        batch.draw(tail, tailX, y - tailH + pixel, tailW, tailH);
        batch.setColor(Color.WHITE);
        font.draw(batch, markup(count, alpha), snap(x + PAD_X * pixel), snap(y + boxH - PAD_Y * pixel), MAX_TEXT_WIDTH * pixel, Align.left, true); // drawn down from its top
        batch.end();
    }

    /**
     * The whole line with colour tags: the first count letters in black (green if emphasised), the rest invisible. The
     * invisible part is still laid out, so the line wraps the same way from the first letter to the last. A literal [ is doubled.
     */
    private String markup(int count, float a) {
        String black = new Color(0f, 0f, 0f, a).toString(), green = new Color(EMPHASIS.r, EMPHASIS.g, EMPHASIS.b, a).toString(); // RRGGBBAA
        StringBuilder out = new StringBuilder();
        String last = "";
        for (int i = 0; i < text.length(); i++) {
            String colour = i >= count ? "00000000" : i < emphasis.length && emphasis[i] ? green : black;
            if (!colour.equals(last)) out.append("[#").append(last = colour).append(']');
            out.append(text.charAt(i));
            if (text.charAt(i) == '[') out.append('[');
        }
        return out.toString();
    }

    private float snap(float v) {
        return Math.round(v / pixel) * pixel;
    }

    public void dispose() {
        font.dispose();
    }
}
