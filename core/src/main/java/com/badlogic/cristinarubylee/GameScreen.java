package com.badlogic.cristinarubylee;

import com.badlogic.cristinarubylee.models.*;
import com.badlogic.cristinarubylee.views.*;
import com.badlogic.cristinarubylee.controllers.*;
import com.badlogic.cristinarubylee.util.*;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Array;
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

    // Constants
    private final int rows = 3;
    private final int cols = 3;

    // Models
    private final Player player;
    private Array<Room> rooms = new Array<>();

    // Views
    private final WorldView worldView;
    private final ShiftDeviceView shiftDeviceView;

    // Controllers
    private final RoomController roomController;
    private final RoomFader roomFader;
    private final PlayerController playerController;
    private final ShiftController shiftController;

    public GameScreen(GDXRoot root) {
        this.root = root;

        camera = new OrthographicCamera();
        viewport = new FitViewport(Config.WORLD_WIDTH, Config.WORLD_HEIGHT, camera);
        batch = root.batch;

        HashMap<String, Spritesheet> playerSpritesheets = new HashMap<>();
        playerSpritesheets.put("walking", new Spritesheet(new Texture("player/walk.png"), 5, 4, 0.2f));
        playerSpritesheets.put("idle", new Spritesheet(new Texture("player/idle.png"), 5, 4, 0.3f));
        player = new Player(0f, 0f, playerSpritesheets);

        Texture walls = new Texture("walls.png");
        Texture floor = new Texture("floor.png");
        for (int r = 0; r < rows; r ++){
            for (int c = 0; c < cols; c++){
                if (r == 1) continue;
                rooms.add(new Room(r, c, walls, floor));
            }
        }

        roomController = new RoomController(rows, cols, rooms, player);
        roomFader = new RoomFader(roomController);
        roomFader.snap();
        playerController = new PlayerController(player, roomController);

        worldView = new WorldView(viewport);
        shiftDeviceView = new ShiftDeviceView(roomController);
        shiftController = new ShiftController(roomController, shiftDeviceView);
    }

    @Override
    public void show() {
        // Prepare your screen here.
    }

    @Override
    public void render(float delta) {
        // Draw your screen here. "delta" is the time since last render in seconds.
        if (Gdx.input.isKeyJustPressed(Input.Keys.E)) {
            shiftDeviceView.toggle();
        }

        shiftController.update();

        boolean canWalk = !roomController.isBusy();
        playerController.update(delta, canWalk);

        roomController.update(delta);
        roomFader.update(delta);
        shiftDeviceView.update(delta);

        camera.position.set(player.getWorldX(), player.getWorldY() + Player.getBodyHeight() / 2f, 0f);
        viewport.apply();
        camera.update();

        ScreenUtils.clear(0.1f,0.1f,0,1);
        worldView.render(batch, roomController.getRooms(), player);
        shiftDeviceView.render(player);
    }

    @Override
    public void resize(int width, int height) {
        // If the window is minimized on a desktop (LWJGL3) platform, width and height are 0, which causes problems.
        // In that case, we don't resize anything, and wait for the window to be a normal size before updating.
        if(width <= 0 || height <= 0) return;

        // Resize your screen here. The parameters represent the new window size.
        viewport.update(width, height, true);
        shiftDeviceView.resize(width, height);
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
        shiftDeviceView.dispose();
    }
}
