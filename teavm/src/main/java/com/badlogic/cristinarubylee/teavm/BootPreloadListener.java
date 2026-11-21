package com.badlogic.cristinarubylee.teavm;

import com.badlogic.cristinarubylee.GDXRoot;
import com.badlogic.gdx.Gdx;
import com.github.xpenatan.gdx.teavm.backends.web.WebPreloadApplicationListener;


public class BootPreloadListener extends WebPreloadApplicationListener {
    private final GDXRoot game;
    private int frame; // for the trace below

    public BootPreloadListener(GDXRoot game) {
        this.game = game;
        animationSpeed = 3f; // the bar catches up quickly, so it is nearly full when the last steps start
    }

    @Override
    public void render() {
        boolean downloaded = assetsCount >= 0 && assetLoader.getQueue() == 0 && !assetLoader.isDownloading();
        if (game.bootPending(downloaded)) game.runBootStep(downloaded);

        if (downloaded && game.bootPending()) {
            // The parent's render() hands over once the bar is full and assetsCount >= 0
            int count = assetsCount;
            assetsCount = -1;
            try {
                super.render();
            } finally {
                assetsCount = count;
            }
        } else {
            super.render();
        }
    }
}
