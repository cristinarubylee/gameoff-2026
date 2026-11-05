package com.badlogic.cristinarubylee;

import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.cristinarubylee.util.Spritesheet;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.ScreenUtils;
import com.badlogic.gdx.utils.viewport.FitViewport;
import com.badlogic.gdx.utils.viewport.Viewport;

import java.util.HashMap;

/** First screen of the application. Displayed after the application is created. */
public class GameScreen implements Screen {
    private final GDXRoot root;

    private final SpriteBatch batch;
    private final OrthographicCamera camera;
    private final Viewport viewport;

    private final Texture square;
    private final Player player;
    private final Room room;
    private final Room room1;

    public GameScreen(GDXRoot root) {
        this.root = root;

        camera = new OrthographicCamera();
        viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
        batch = root.batch;

        square = new Texture("room.png");
        room = new Room(0,0, square);
        room1 = new Room(0,1, square);

        HashMap<String, Spritesheet> playerSpritesheets = new HashMap<>();
        playerSpritesheets.put("walking", new Spritesheet(new Texture("player/walk.png"), 5, 4, 0.2f));
        playerSpritesheets.put("idle", new Spritesheet(new Texture("player/idle.png"), 5, 4, 0.3f));
        player = new Player(Config.WORLD_WIDTH / 2f, Config.WORLD_HEIGHT / 2f, playerSpritesheets);
    }

    @Override
    public void show() {
        // Prepare your screen here.
    }

    @Override
    public void render(float delta) {
        // Draw your screen here. "delta" is the time since last render in seconds.
        player.update(delta);
        camera.position.set(player.getX(), player.getY() + Player.getBodyWidth() / 2f, 0f);
        viewport.apply();
        camera.update();
        batch.setProjectionMatrix(camera.combined);

        ScreenUtils.clear(0.1f,0.1f,0,1);

        batch.begin();
        room.draw(batch);
        room1.draw(batch);
        player.draw(batch);
        batch.end();
    }

    @Override
    public void resize(int width, int height) {
        // If the window is minimized on a desktop (LWJGL3) platform, width and height are 0, which causes problems.
        // In that case, we don't resize anything, and wait for the window to be a normal size before updating.
        if(width <= 0 || height <= 0) return;

        // Resize your screen here. The parameters represent the new window size.
        viewport.update(width, height, true);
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
    }
}
