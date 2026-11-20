package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.models.props.Interactable;
import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.utils.Array;

public class InteractionController {
    private Interactable focused;
    private final RoomController rooms;
    private final Player player;
    private final float REACH = 0.11f;
    private Interactable pending; // E was pressed on this; it acts once the player's interact animation has finished

    public InteractionController(RoomController rooms, Player player){
        this.rooms = rooms;
        this.player = player;
    }

    public Interactable getPrompted() {
        if (focused == null || !focused.canInteract() || player.isInteracting()) return null;
        return focused;
    }

    public void update(boolean canAct) {
        if (pending != null && !player.isInteracting()) {
            Interactable p = pending;
            pending = null;
            p.interact();
        }
        focused = null;
        if (!canAct) return;
        Room room = rooms.getPlayerRoom(); // only the room the player is in has anything to interact with
        if (room == null) return;
        float best = REACH * REACH;
        Array<Interactable> interactables = room.getProps();
        for (Interactable i : interactables) {
            float d = i.distanceTo(player.getGridX(), player.getGridY());
            d *= d;
            if (d < best) { best = d; focused = i; }
        }
        if (focused != null && focused.canInteract() && !player.isInteracting() && Gdx.input.isKeyJustPressed(Input.Keys.E)){
            // Face the nearest point of the item (its center if the player is standing in it)
            float px = player.getGridX(), py = player.getGridY();
            float tx = Math.max(focused.getGridX() - focused.getHalfW(), Math.min(px, focused.getGridX() + focused.getHalfW()));
            float ty = Math.max(focused.getGridY() - focused.getHalfH(), Math.min(py, focused.getGridY() + focused.getHalfH()));
            if (tx == px && ty == py) { tx = focused.getGridX(); ty = focused.getGridY(); }
            player.faceToward(tx, ty);
            pending = focused;
            Audio.play(Audio.INTERACT); // as the animation starts, not when it ends
            player.setState(Player.State.Interact);
        }
    }
}
