package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.props.Interactable;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.utils.Array;

public class InteractionController {
    private Interactable focused;
    private Array<Interactable> interactables = new Array<>();
    private Player player;
    private final float REACH = 0.11f;
    private static final float MIN_OPACITY = 0.5f;

    public InteractionController(Array<Interactable> interactables, Player player){
        this.interactables = interactables;
        this.player = player;
    }

    public void update(boolean canAct) {
        focused = null;
        if (!canAct) return;
        float best = REACH * REACH;
        for (Interactable i : interactables) {
            if (i.getOpacity() < MIN_OPACITY) continue; // in a faded-out room
            float d = i.distanceTo(player.getGridX(), player.getGridY());
            d *= d;
            if (d < best) { best = d; focused = i; }
        }
        if (focused != null && !player.isInteracting() && Gdx.input.isKeyJustPressed(Input.Keys.E)){
            // Face the nearest point of the item (its center if the player is standing in it)
            float px = player.getGridX(), py = player.getGridY();
            float tx = Math.max(focused.getGridX() - focused.getHalfW(), Math.min(px, focused.getGridX() + focused.getHalfW()));
            float ty = Math.max(focused.getGridY() - focused.getHalfH(), Math.min(py, focused.getGridY() + focused.getHalfH()));
            if (tx == px && ty == py) { tx = focused.getGridX(); ty = focused.getGridY(); }
            player.faceToward(tx, ty);
            focused.interact();
            player.setState(Player.State.Interact);
        }
    }

    public Array<Interactable> getInteractables() {
        return interactables;
    }
}
