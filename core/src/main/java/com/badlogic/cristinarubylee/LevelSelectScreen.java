package com.badlogic.cristinarubylee;

import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.PixelFont;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.utils.ScreenUtils;

public class LevelSelectScreen implements Screen {
    private final GDXRoot root;
    private static final float TEXT_SCALE = 3f; // whole numbers only: the pixel font is 8 px tall
    private final BitmapFont font = PixelFont.create();
    private int selected;
    private int screenW, screenH;

    public LevelSelectScreen(GDXRoot root) {
        this.root = root;
        selected = root.getLastLevel();
        font.getData().setScale(TEXT_SCALE);
    }

    @Override
    public void render(float delta) {
        int count = root.getLevels().size;
        if (Gdx.input.isKeyJustPressed(Input.Keys.UP)) { selected = (selected + count - 1) % count; Audio.play(Audio.UI_MOVE); }
        if (Gdx.input.isKeyJustPressed(Input.Keys.DOWN)) { selected = (selected + 1) % count; Audio.play(Audio.UI_MOVE); }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ENTER)) { Audio.play(Audio.UI_SELECT); root.playLevel(selected); }
        if (Gdx.input.isKeyJustPressed(Input.Keys.ESCAPE)) { Audio.play(Audio.UI_BACK); root.showMenu(); }

        ScreenUtils.clear(0.08f, 0.08f, 0.06f, 1f);
        root.batch.getProjectionMatrix().setToOrtho2D(0, 0, screenW, screenH);
        root.batch.begin();
        for (int i = 0; i < count; i++) {
            font.draw(root.batch, (i == selected ? "> " : "  ") + (i + 1), 40, screenH - 40 - i * 36);
        }
        root.batch.end();
    }

    @Override
    public void resize(int width, int height) {
        screenW = width;
        screenH = height;
    }

    @Override
    public void show() {
        // Prepare your screen here.
    }

    @Override
    public void pause() {
        // Invoked when your application is paused.
    }

    @Override
    public void resume() {
        // Invoked when your application is resumed after pause.
    }

    @Override
    public void hide() {
        // This method is called when another screen replaces this one.
    }

    @Override
    public void dispose() {
        // Destroy screen's assets here.
        font.dispose();
    }
}
