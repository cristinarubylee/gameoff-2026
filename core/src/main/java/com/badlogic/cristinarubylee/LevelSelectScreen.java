package com.badlogic.cristinarubylee;

import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.PixelFont;
import com.badlogic.cristinarubylee.util.Ui;
import com.badlogic.cristinarubylee.views.ScreenFrame;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.utils.viewport.FitViewport;

/**
 * The level select screen: a grid of cards, 3 rows of 4, and a Back button under it. Arrow keys (or WASD) and Enter, or the
 * mouse, steer it like the other menus. Whether a level can be played comes from GDXRoot.isLevelUnlocked, which follows
 * Config.LEVEL_UNLOCKING. It is drawn through the same ScreenFrame as the game, so it scales and sits like the other screens.
 * The art (assets/ui/level_card*.png and icon_lock.png) was drawn with tools/bake_level_select.py.
 */
public class LevelSelectScreen implements Screen {
    private static final int COLS = 4, ROWS = 3, SLOTS = COLS * ROWS; // the cards; one more "item" after them is Back
    private static final int BACK = SLOTS;

    // In buffer pixels (the game's own pixels), measured from the bottom left of the visible area, y up
    private static final int CARD_W = 100, CARD_H = 50, GAP_X = 12, GAP_Y = 12;
    private static final int CARD_PIC_H = CARD_H + 2; // the card pictures are 2 pixels taller and wider than the card, for the selected card's shadow
    private static final int GRID_W = COLS * CARD_W + (COLS - 1) * GAP_X;
    private static final int GRID_TOP = 230; // y of the top edge of the cards
    private static final int TITLE_TOP = 266, RULE_Y = 244;
    private static final int BACK_Y = 19, BACK_H = 14, BACK_W = 60; // the Back button's box, centred on the screen (y of its bottom edge)
    private static final float TITLE_SCALE = 2f; // whole numbers only: the pixel font is 8 px tall
    private static final float NUMBER_SCALE = 2f;

    // Like the main menu's buttons
    private static final Color SELECTED = new Color(1f, 1f, 1f, 1f);
    private static final Color IDLE = new Color(0.65f, 0.65f, 0.65f, 1f);
    private static final Color RULE = new Color(0.26f, 0.33f, 0.23f, 1f); // the dark green of the floors
    private static final Color CARD_TEXT = new Color(0.82f, 0.81f, 0.74f, 1f); // numbers on the dark cards
    private static final Color ACCENT = new Color(0.95f, 0.82f, 0.52f, 1f); // the selected card's number
    private static final Color DIMMED_LOCK = new Color(0.6f, 0.6f, 0.6f, 1f);

    private final GDXRoot root;
    private final FitViewport viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, new OrthographicCamera());
    private final ScreenFrame frame;
    private final BitmapFont font = PixelFont.create();
    private final GlyphLayout layout = new GlyphLayout();
    private final Texture card = Assets.texture("ui/level_card.png"), cardSelected = Assets.texture("ui/level_card_selected.png"),
        cardLocked = Assets.texture("ui/level_card_locked.png"), cardLockedSelected = Assets.texture("ui/level_card_locked_selected.png"),
        cardEmpty = Assets.texture("ui/level_card_empty.png"), cardEmptySelected = Assets.texture("ui/level_card_empty_selected.png"),
        lock = Assets.texture("ui/icon_lock.png");
    private final Texture pixel = Assets.black(); // a white pixel
    private final int levelCount;
    private int selected;
    private int backColumn; // where Down goes from Back: the column the cursor left the grid from
    private int gridX, pad, centerX; // the left edge of the cards (the grid is centred on the visible area), the spare pixels around the visible area, and its middle

    public LevelSelectScreen(GDXRoot root) {
        this.root = root;
        frame = new ScreenFrame(root.batch, viewport);
        levelCount = root.getLevels().size;
        int last = root.getLastLevel();
        selected = last >= 0 && last < SLOTS ? last : 0;
        backColumn = selected % COLS;
        for (Texture t : new Texture[] {card, cardSelected, cardLocked, cardLockedSelected, cardEmpty, cardEmptySelected, lock}) t.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
    }

    // ---------------------------------------------------------------- input

    private void update() {
        pad = ScreenFrame.PAD;
        gridX = pad + (frame.getVisibleW() - GRID_W) / 2;
        centerX = pad + frame.getVisibleW() / 2;

        int before = selected;
        int under = itemAt(frame.mouseX(), frame.mouseY());
        boolean moved = Gdx.input.getDeltaX() != 0 || Gdx.input.getDeltaY() != 0; // a resting mouse doesn't override the keys
        if (moved && under >= 0) selected = under;
        navigate(Ui.sideStep(), Ui.rowStep());
        if (selected != before) {
            if (selected < SLOTS) backColumn = selected % COLS;
            Audio.play(Audio.UI_MOVE);
        }

        boolean clicked = Gdx.input.justTouched() && under >= 0;
        if (clicked) selected = under;
        if (clicked || Ui.confirm()) choose(selected);
        else if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE) || Gdx.input.isKeyJustPressed(Input.Keys.BACKSPACE)) choose(BACK);
    }

    /** Moves the cursor around the grid. Past the bottom row it goes to Back, and past Back to the top row (the same way up). */
    private void navigate(int side, int rowDown) {
        if (selected == BACK) {
            if (rowDown > 0) selected = backColumn;
            else if (rowDown < 0) selected = (ROWS - 1) * COLS + backColumn;
            return;
        }
        int col = (selected % COLS + COLS + side) % COLS;
        int row = selected / COLS + rowDown;
        if (row >= ROWS || row < 0) {
            backColumn = col;
            selected = BACK;
        } else {
            selected = row * COLS + col;
        }
    }

    private void choose(int item) {
        if (item == BACK) {
            Audio.play(Audio.UI_BACK);
            root.showMenu();
        } else if (item < levelCount && root.isLevelUnlocked(item)) {
            Audio.play(Audio.UI_SELECT);
            root.playLevel(item);
        } else {
            Audio.play(Audio.BLOCKED); // locked, or no level in this card yet
        }
    }

    /** The card or Back under a point (buffer pixels, y up), or -1. */
    private int itemAt(float x, float y) {
        for (int i = 0; i < SLOTS; i++) {
            if (x >= cardX(i) && x < cardX(i) + CARD_W && y >= cardY(i) && y < cardY(i) + CARD_H) return i;
        }
        if (x >= centerX - BACK_W / 2 && x < centerX + BACK_W / 2 && y >= pad + BACK_Y && y < pad + BACK_Y + BACK_H) return BACK;
        return -1;
    }

    private int cardX(int i) { return gridX + (i % COLS) * (CARD_W + GAP_X); }

    private int cardY(int i) { return pad + GRID_TOP - CARD_H - (i / COLS) * (CARD_H + GAP_Y); } // the card's bottom edge

    // ---------------------------------------------------------------- drawing

    @Override
    public void render(float delta) {
        update();

        // Every buffer is drawn each frame (the blit uses all four); only the UI has anything in it
        frame.beginWorld();
        frame.end();
        frame.beginOverlay();
        frame.end();
        frame.beginTop();
        frame.end();

        frame.beginUi();
        Ui.begin(root.batch, frame.getBufferW(), frame.getBufferH());
        root.batch.begin();
        root.batch.setColor(Color.WHITE);

        font.getData().setScale(TITLE_SCALE);
        text("Select Level", gridX, pad + TITLE_TOP, SELECTED);
        font.getData().setScale(1f);
        if (Config.LEVEL_UNLOCKING) {
            String progress = (Math.min(root.getUnlockedLevel(), levelCount - 1) + 1) + " / " + levelCount;
            layout.setText(font, progress);
            text(progress, gridX + GRID_W - layout.width, pad + TITLE_TOP - 4, IDLE);
        }
        root.batch.setColor(RULE);
        root.batch.draw(pixel, gridX, pad + RULE_Y, GRID_W, 1);
        root.batch.setColor(Color.WHITE);

        for (int i = 0; i < SLOTS; i++) drawCard(i);
        drawBack();

        font.getData().setScale(1f);
        root.batch.setColor(Color.WHITE);
        root.batch.end();
        frame.end();

        frame.blit(0f, 0f, 0f, 0f);
    }

    private void drawCard(int i) {
        int x = cardX(i), y = cardY(i);
        boolean exists = i < levelCount;
        boolean open = exists && root.isLevelUnlocked(i);
        boolean isSelected = i == selected;
        Texture art = !exists ? (isSelected ? cardEmptySelected : cardEmpty)
            : !open ? (isSelected ? cardLockedSelected : cardLocked)
            : isSelected ? cardSelected : card;
        root.batch.draw(art, x, y - (CARD_PIC_H - CARD_H), art.getWidth(), art.getHeight()); // the picture's top left is the card's

        if (open) {
            font.getData().setScale(NUMBER_SCALE);
            layout.setText(font, String.valueOf(i + 1));
            text(String.valueOf(i + 1), x + (CARD_W - layout.width) / 2f, y + (CARD_H + layout.height) / 2f, isSelected ? ACCENT : CARD_TEXT, false);
            font.getData().setScale(1f);
        } else if (exists) {
            root.batch.setColor(isSelected ? Color.WHITE : DIMMED_LOCK);
            root.batch.draw(lock, x + (CARD_W - lock.getWidth()) / 2, y + (CARD_H - lock.getHeight()) / 2);
            root.batch.setColor(Color.WHITE);
        }
    }

    private void drawBack() {
        boolean isSelected = selected == BACK;
        float textTop = pad + BACK_Y + (BACK_H + 7f) / 2f; // BitmapFont draws from the top of the text; the font is 7 pixels tall in the box
        layout.setText(font, "Back");
        float x = centerX - layout.width / 2f + (isSelected ? 3f : 0f);
        if (isSelected) text(">", x - 8f, textTop, SELECTED);
        text("Back", x, textTop, isSelected ? SELECTED : IDLE);
    }

    /** Text with a one pixel drop shadow, like the main menu. y is the top of the text (the font draws down from it). */
    private void text(String s, float x, float y, Color color) {
        text(s, x, y, color, true);
    }

    private void text(String s, float x, float y, Color color, boolean shadow) {
        if (shadow) {
            font.setColor(0f, 0f, 0f, 1f);
            font.draw(root.batch, s, x + 1, y - 1);
        }
        font.setColor(color);
        font.draw(root.batch, s, x, y);
    }

    // ---------------------------------------------------------------- Screen

    @Override
    public void resize(int width, int height) {
        frame.resize(width, height);
    }

    @Override
    public void show() { }

    @Override
    public void pause() { }

    @Override
    public void resume() { }

    @Override
    public void hide() { }

    @Override
    public void dispose() {
        frame.dispose();
        font.dispose();
    }
}
