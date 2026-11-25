package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.controllers.SpeechController;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.PixelFont;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.NinePatch;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Rectangle;
import com.badlogic.gdx.utils.viewport.Viewport;

public class SpeechBubbleView {
    private static final float GAP = 0.1f; // space between the player's head and the bubble's tail
    private static final int MAX_TEXT_WIDTH = 80; // the widest a line of text can be, in art pixels, before it wraps
    private static final int PAD_X = 5, PAD_Y = 6; // art pixels between the box's outline and the text
    private static final int PATCH = 3; // the box image has 3 pixel corners and a 1 pixel stretchy middle
    private static final String[] OPTIONS = {"Yes", "No"}; // under a question a prop asks
    private static final int OPTION_ROW = 10, OPTIONS_GAP = 3, OPTION_W = 30, OPTION_MARK = 8; // art pixels
    private static final float EDGE_MARGIN = 0.25f; // keeps the bubble this far inside the visible area (world units)

    private static final Color QUOTE = new Color(0.34f, 0.55f, 0.27f, 1f); // ^words^
    private static final Color EMPHASIS = new Color(0.10f, 0.40f, 0.15f, 1f); // *words*
    private static final Color[] COLORS = {Color.BLACK, QUOTE, EMPHASIS};

    // For the emphasized letters
    private static final float WAVE_SPEED = 7f; // radians per second
    private static final float WAVE_LAG = 0.7f;
    private static final float WAVE_HEIGHT = 1.3f;

    private final Viewport viewport;
    private final Player player;
    private final SpeechController speech;
    private final NinePatch box;
    private final Texture tail;
    private final BitmapFont font;
    private final float pixel = 1f / Config.PIXELS_PER_UNIT; // one art pixel, in world units
    private final Rectangle[] optionRects = new Rectangle[OPTIONS.length]; // where the options were drawn (world units), for the mouse

    private float alpha;
    private float time; // for the wave
    private String text = ""; // the line being shown (kept while the bubble fades out)
    private boolean[] emphasis = new boolean[0]; // tracks letters that are emphasized
    private boolean[] quoted = new boolean[0]; // tracks letters that are quoted
    private String[] letters = new String[0]; // each letter as a string, so drawing doesn't allocate
    private float[] letterX = new float[0], letterY = new float[0]; // where each letter sits, from the text's top left (world units, y goes down as negative)
    private float textW, textH; // size of the wrapped text, snapped to whole pixels
    private boolean asks; // the line being shown is a question: its box has room for the options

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
        for (int i = 0; i < optionRects.length; i++) optionRects[i] = new Rectangle();
    }

    /** visible: false while the game isn't in a state where the player should be talking; the bubble fades out. */
    public void render(SpriteBatch batch, float delta, boolean visible) {
        time += delta;
        boolean speaking = visible && speech.isSpeaking();
        alpha = MathUtils.lerp(alpha, speaking ? 1f : 0f, 1f - (float) Math.exp(-15f * delta));
        if (speech.isSpeaking() && !speech.getText().equals(text)) { // a new line: wrap and measure it
            text = speech.getText();
            emphasis = speech.getEmphasis();
            quoted = speech.getQuoted();
            asks = speech.isQuestion();
            layoutText();
        }
        if (text.isEmpty() || alpha < 0.01f) return;
        // While speaking, show what has been typed. While fading out, the whole line stays.
        int count = Math.min(speech.isSpeaking() ? speech.getShown() : text.length(), text.length());

        float boxW = Math.max(textW, asks ? OPTION_W * pixel : 0f) + 2 * PAD_X * pixel;
        float boxH = textH + (asks ? (OPTIONS_GAP + OPTIONS.length * OPTION_ROW) * pixel : 0f) + 2 * PAD_Y * pixel;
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

        float textX = snap(x + PAD_X * pixel), textY = snap(y + boxH - PAD_Y * pixel); // the text is drawn down from its top left
        float optionsTop = textY - textH - OPTIONS_GAP * pixel;
        for (int i = 0; i < OPTIONS.length; i++) { // kept for the mouse
            optionRects[i].set(x, optionsTop - (i + 1) * OPTION_ROW * pixel, boxW, OPTION_ROW * pixel);
        }

        batch.setProjectionMatrix(viewport.getCamera().combined);
        batch.begin();
        batch.setColor(1f, 1f, 1f, alpha);
        box.draw(batch, x, y, boxW, boxH);
        batch.draw(tail, tailX, y - tailH + pixel, tailW, tailH);
        batch.setColor(Color.WHITE);

        for (int i = 0; i < count; i++) { // Loops through every letter individually
            char c = text.charAt(i);
            if (c == ' ' || c == '\n') continue;
            Color colour = COLORS[state(i)];
            font.setColor(colour.r, colour.g, colour.b, alpha);
            float lift = i < emphasis.length && emphasis[i]
                ? Math.round(MathUtils.sin(time * WAVE_SPEED - i * WAVE_LAG) * WAVE_HEIGHT) * pixel
                : 0f;
            font.draw(batch, letters[i], snap(textX + letterX[i]), snap(textY + letterY[i] + lift));
        }

        if (asks && speech.isAsking()) { // like the main menu: the picked one is dark with a >, the other is grey
            for (int i = 0; i < OPTIONS.length; i++) {
                float rowTop = optionsTop - i * OPTION_ROW * pixel - pixel;
                float shade = i == speech.getChoice() ? 0f : 0.45f;
                font.setColor(shade, shade, shade, alpha);
                if (i == speech.getChoice()) font.draw(batch, ">", snap(x + PAD_X * pixel), snap(rowTop));
                font.draw(batch, OPTIONS[i], snap(x + (PAD_X + OPTION_MARK) * pixel), snap(rowTop));
            }
        }
        batch.end();
    }

    /** The option under the mouse, or -1. Only options on screen can be picked. */
    public int optionAt(float mouseX, float mouseY) {
        if (!speech.isAsking() || alpha < 0.5f) return -1;
        OrthographicCamera cam = (OrthographicCamera) viewport.getCamera(); // the buffer is the whole viewport, one buffer pixel per art pixel
        float wx = cam.position.x - viewport.getWorldWidth() / 2f + mouseX * pixel;
        float wy = cam.position.y - viewport.getWorldHeight() / 2f + mouseY * pixel;
        for (int i = 0; i < optionRects.length; i++) {
            if (optionRects[i].contains(wx, wy)) return i;
        }
        return -1;
    }

    /**
     * Word-wraps the text at MAX_TEXT_WIDTH and records where each letter goes, measured from the text's top left.
     * The font is a pixel font with no kerning, so a letter's position is just the sum of the advances before it.
     * Spaces and '\n' are break points; a word longer than a whole line is left to overflow rather than split.
     */
    private void layoutText() {
        int n = text.length();
        letterX = new float[n];
        letterY = new float[n];
        letters = new String[n];
        for (int i = 0; i < n; i++) letters[i] = String.valueOf(text.charAt(i));

        int[] lineOf = new int[n]; // which line each letter is on
        float[] lineWidths = new float[n + 1]; // width of each line, not counting trailing spaces

        float maxW = MAX_TEXT_WIDTH * pixel, lineH = font.getLineHeight();
        float x = 0, y = 0, widest = 0;
        int line = 0;
        int i = 0;
        while (i < n) {
            char c = text.charAt(i);
            if (c == '\n') { // forced line break
                lineOf[i] = line;
                line++;
                x = 0;
                y -= lineH;
                i++;
            } else if (c == ' ') {
                letterX[i] = x;
                letterY[i] = y;
                lineOf[i] = line;
                x += advance(' ');
                i++;
            } else { // a word: measure it whole, wrap first if it doesn't fit on the rest of the line
                int end = i;
                float w = 0;
                while (end < n && text.charAt(end) != ' ' && text.charAt(end) != '\n') w += advance(text.charAt(end++));
                if (x > 0 && x + w > maxW) {
                    line++;
                    x = 0;
                    y -= lineH;
                }
                for (int k = i; k < end; k++) {
                    letterX[k] = x;
                    letterY[k] = y;
                    lineOf[k] = line;
                    x += advance(text.charAt(k));
                }
                lineWidths[line] = x; // measured after words only, so trailing spaces don't count
                widest = Math.max(widest, x);
                i = end;
            }
        }
        textW = snap(widest);
        textH = snap(font.getCapHeight() - y);

        // Center each line inside the text area
        for (int k = 0; k < n; k++) {
            letterX[k] += snap(Math.max(0f, (textW - lineWidths[lineOf[k]]) / 2f));
        }
    }
    private float advance(char c) {
        BitmapFont.Glyph g = font.getData().getGlyph(c);
        return g == null ? 0f : g.xadvance * font.getData().scaleX;
    }

    /** Which of colors this letter is drawn in. Prioritize emphasized words. */
    private int state(int i) {
        if (i < emphasis.length && emphasis[i]) return 2;
        return (i < quoted.length && quoted[i]) ? 1 : 0;
    }

    private float snap(float v) {
        return Math.round(v / pixel) * pixel;
    }

    public void dispose() {
        font.dispose();
    }
}
