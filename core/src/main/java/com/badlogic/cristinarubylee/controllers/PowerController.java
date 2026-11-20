package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.models.Player;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.models.props.Lectern;
import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.Interpolation;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.ObjectFloatMap;

import java.util.Arrays;

public class PowerController {
    public static final int[] DX = {-1, 0, 1, 0}, DY = {0, 1, 0, -1}; // N, E, S, W as steps in grid x and y
    public static final float BLUE_SECONDS = 2.7f;
    private static final float CLIMB_START = 0.6f; // the blue starts to climb the end lectern's runes once blue passes this (see runes())

    private static final float FRONT_SPEED = 0.38f, FLOW_SPEED = 0.15f; // grid units per second
    private static final float FADE_SECONDS = 1f; // a room's glow fades in or out over this long
    private static final float GATE_OPEN_SECONDS = 2.4f, DIM = 0.75f;
    private static final float HUM_VOLUME = 0.5f; // the hum, when standing in a room the power has reached
    private static final float CHIME_VOLUME = 0.4f; // the chimes, when standing at the start lectern
    private static final float PULSE_SECONDS = 3f, PULSE_DEPTH = 0.3f; // the start lectern's halo and runes dip by this much and come back, once the power flows
    private static final float HUM_FADE_IN = 1.5f, HUM_FADE_OUT = 1.2f; // the hum grows out of the awakening sound, and fades as the end lectern goes blue
    public static final Color FLOW = new Color(0.86f, 0.88f, 0.62f, 1f); // the colour of the glow along the cable
    private static final Color RUNE_DARK = new Color(0.16f, 0.02f, 0.18f, 1f), RUNE_GREY = new Color(0.18f, 0.21f, 0.15f, 1f), RUNE_OFF = new Color(0.10f, 0.12f, 0.09f, 1f);
    private static final Color RUNE_PALE = new Color(0.92f, 0.96f, 0.75f, 1f), MAGENTA = new Color(0.88f, 0.12f, 0.90f, 1f);
    private static final Color BLUE = new Color(0.35f, 0.68f, 1f, 1f), PURPLE = new Color(0.80f, 0.10f, 0.88f, 1f);

    private final RoomController rooms;
    private final Player player;
    private final Lectern startLectern, endLectern;
    private final Room startRoom, endRoom;
    private final ObjectFloatMap<Room> hub = new ObjectFloatMap<>(); // distance to each room's hub, for rooms the power reaches
    private final ObjectFloatMap<Room> glow = new ObjectFloatMap<>(); // 0 to 1: how much of its glow each room shows
    private final Array<Room> queue = new Array<>();
    private final float[] openX, openY; // where each room's gates should be, 0 shut to 1 open
    private float time, front, flow, limit, purple, blue, startBlue = 1f; // startBlue: how blue the halo round the start lectern still is; it has to turn to the colour of the flow before the power moves
    private final boolean[] runeLit = new boolean[Lectern.RUNES]; // which rows of the end lectern's runes have turned blue, so each piece sounds once
    private boolean wasOn; // the start lectern's tablet was already taken last frame
    private float humVolume; // 0 to 1: the hum fading in and out, once the start lectern has been awakened
    private boolean used; // the end lectern has been used and its tablet is on it: the glow fades out, the lectern goes from purple to blue

    public PowerController(RoomController rooms, Player player, Lectern startLectern, Lectern endLectern) {
        this.rooms = rooms;
        this.player = player;
        this.startLectern = startLectern;
        this.endLectern = endLectern;
        Room s = null, e = null;
        for (Room r : rooms.getRooms()) {
            if (r.getType() == Room.RoomType.START) s = r;
            if (r.getType() == Room.RoomType.END) e = r;
        }
        startRoom = s;
        endRoom = e;
        openX = new float[rooms.getRooms().size];
        openY = new float[openX.length];
    }

    public float getFlow() { return flow; }
    /** Called once the interaction has finished: the tablet goes on the end lectern and the glow starts to fade out. */
    public void useEnd() {
        used = true;
        endLectern.placeTablet();
        Audio.play(Audio.TABLET_PLACE);
        Audio.playAt(Audio.POWER_ABSORBED, endLectern.getGridX(), endLectern.getGridY(), 1f, 0.6f); // the power is taken in; the purple turns blue
    }

    public float getGlow(Room room) { return glow.get(room, 0f); }

    /** How much of the start lectern's glow shows: all of it until the end, when it fades out with the glow. */
    public float getStartGlow() { return used ? glow.get(startRoom, 0f) : 1f; }

    /** 0 to 1: how much the end lectern shows that the power has arrived (purple); it stays up while the lectern turns blue. */
    public float getEndPurple() { return purple; }

    /** Grid units from a room's hub, the middle of the room, to its edge in that direction. */
    public static float length(int dir) { return 0.5f; }

    public void update(float delta) {
        if (rooms.isAnySliding()) return; // everything holds still until the rooms have landed
        boolean on = startLectern.getCurrentState() == Lectern.LecternState.EMPTY;
        if (on && !wasOn) Audio.playAt(Audio.POWER_AWAKEN, startLectern.getGridX(), startLectern.getGridY(), 1f, 0.6f); // the blue starts to turn
        wasOn = on;
        startBlue = on ? Math.max(0f, startBlue - delta / FADE_SECONDS) : 1f;
        if (on && startBlue <= 0f) { // the power only starts to flow once the start lectern's blue has gone
            flow += FLOW_SPEED * delta;
            front += FRONT_SPEED * delta;
        }
        humVolume = on && startBlue <= 0f && !used ? Math.min(1f, humVolume + delta / HUM_FADE_IN) : Math.max(0f, humVolume - delta / HUM_FADE_OUT);
        front = Math.min(front, limit);

        link();
        for (Room r : rooms.getRooms()) {
            float g = glow.get(r, 0f), target = hub.containsKey(r) && !used ? 1f : 0f; // cut off, or used up: fade out
            g = target > g ? Math.min(target, g + delta / FADE_SECONDS) : Math.max(target, g - delta / FADE_SECONDS);
            glow.put(r, g);
            if (g == 0f && !hub.containsKey(r)) for (int d = 0; d < 4; d++) if (r.getConnector(d) != null) r.getConnector(d).clearLit();
        }
        light();
        sounds();
        gates(delta);

        float endHub = hub.get(endRoom, -1f);
        boolean reached = endHub >= 0f && front >= endHub;
        if (endLectern.getCurrentState() == Lectern.LecternState.DORMANT && reached) {
            endLectern.setCurrentState(Lectern.LecternState.POWERED);
            Audio.playAt(Audio.POWER_ARRIVE, endLectern.getGridX(), endLectern.getGridY(), 1f, 0.35f);
        }
        if (endLectern.getCurrentState() == Lectern.LecternState.POWERED && !reached) endLectern.setCurrentState(Lectern.LecternState.DORMANT);
        float blueBefore = blue;
        if (used) blue = Math.min(1f, blue + delta / BLUE_SECONDS); // from the moment the tablet is placed
        if (blueBefore < CLIMB_START && blue >= CLIMB_START) // the bottom rune turns blue: the climb begins, and the crescendo is timed to its 12 steps
            Audio.playAt(Audio.RUNES_BLUE, endLectern.getGridX(), endLectern.getGridY(), 1f, 0.6f);
        time += delta;
        halos(delta);
        runes();
    }

    /** Works out how far each room's hub is from the source, and which connectors face each other. */
    private void link() {
        hub.clear();
        queue.clear();
        float far = 0f;
        hub.put(startRoom, 0f); // rooms the power no longer reaches keep how they were while their glow fades out
        queue.add(startRoom);
        for (int i = 0; i < queue.size; i++) {
            Room r = queue.get(i);
            float h = hub.get(r, 0f);
            far = Math.max(far, h);
            for (int d = 0; d < 4; d++) {
                Room.Connector c = r.getConnector(d);
                if (c == null) continue;
                Room n = rooms.get(r.getGridX() + DX[d], r.getGridY() + DY[d]);
                Room.Connector back = n == null ? null : n.getConnector((d + 2) % 4);
                c.setLinked(back != null);
                if (back == null) { c.setInward(false); continue; }
                if (!hub.containsKey(n)) { hub.put(n, h + 1f); queue.add(n); }
                c.setInward(hub.get(n, 0f) < h); // a connector that faces back toward the source carries power in
            }
        }
        limit = far + 0.55f; // the front stops once it has run out to the end of the last cable
    }

    /** Both loops are silent until the start lectern is awakened. The chimes come from that lectern; the hum is loud in and near rooms the power has reached. */
    private void sounds() {
        if (humVolume <= 0f) {
            Audio.stopLoop(Audio.POWER_CHIME);
            Audio.stopLoop(Audio.POWER_HUM);
            return;
        }
        Audio.startLoop(Audio.POWER_CHIME, 0f);
        Audio.setLoopAt(Audio.POWER_CHIME, startLectern.getGridX(), startLectern.getGridY(), CHIME_VOLUME * humVolume);

        float loud = 0f, pan = 0f, sum = 0f;
        for (Room r : rooms.getRooms()) {
            float v = glow.get(r, 0f) * Audio.closeness(r.getVisX(), r.getVisY(), 0f);
            if (hub.containsKey(r)) v *= MathUtils.clamp((front - hub.get(r, 0f) + 0.5f) / 0.5f, 0f, 1f); // not until the front arrives
            loud = Math.max(loud, v);
            pan += v * Audio.panOf(r.getVisX(), r.getVisY());
            sum += v;
        }
        if (loud > 0.001f) {
            Audio.startLoop(Audio.POWER_HUM, 0f);
            Audio.setLoop(Audio.POWER_HUM, HUM_VOLUME * humVolume * loud, pan / sum);
        } else Audio.stopLoop(Audio.POWER_HUM);
    }

    /** Lights the stretch of each connector between the source and the front. */
    private void light() {
        for (Room r : rooms.getRooms()) {
            if (!hub.containsKey(r)) continue;
            float h = hub.get(r, 0f);
            for (int d = 0; d < 4; d++) {
                Room.Connector c = r.getConnector(d);
                if (c == null) continue;
                float len = length(d);
                if (c.isInward()) c.setLit((h - front) / len, 1f);
                else c.setLit(0f, (front - h) / len);
            }
        }
    }

    /** A gate is open once the front has reached it, whether or not there is a room beyond, until the power is cut or used up. */
    private void gates(float delta) {
        Arrays.fill(openX, 0f);
        Arrays.fill(openY, 0f);
        for (Room r : rooms.getRooms()) {
            if (!hub.containsKey(r) || used) continue;
            for (int d = 0; d < 4; d++) {
                Room.Connector c = r.getConnector(d);
                if (c == null) continue;
                Room owner = d == 0 || d == 3 ? r : rooms.get(r.getGridX() + DX[d], r.getGridY() + DY[d]); // each room owns its north and west walls
                float at = hub.get(r, 0f) + (c.isInward() ? -length(d) : length(d)); // where the cable crosses the wall
                if (owner == null || front < at) continue;
                (d % 2 == 0 ? openX : openY)[rooms.getRooms().indexOf(owner, true)] = 1f;
            }
        }
        float hw = player.getHalfW(), hh = player.getHalfH();
        for (int i = 0; i < openX.length; i++) {
            Room r = rooms.getRooms().get(i);
            int touched = r.wallsTouched(player.getGridX(), player.getGridY(), hw, hh); // never shut a gate on the player
            if (r.getWallX() == Room.WallState.GATE) {
                float was = r.getWallXOpenAmount();
                r.setWallXOpenAmount(step(was, (touched & Room.WALL_X) != 0 ? 1f : openX[i], delta));
                gateSound(was, r.getWallXOpenAmount(), r);
            }
            if (r.getWallY() == Room.WallState.GATE) {
                float was = r.getWallYOpenAmount();
                r.setWallYOpenAmount(step(was, (touched & Room.WALL_Y) != 0 ? 1f : openY[i], delta));
                gateSound(was, r.getWallYOpenAmount(), r);
            }
        }
    }

    /** A gate starts to open (it was shut) or finishes shutting. */
    private static void gateSound(float was, float now, Room r) {
        if (was == 0f && now > 0f) Audio.playAt(Audio.GATE_OPEN, r.getGridX(), r.getGridY(), 1f, 0.15f);
        else if (was > 0f && now == 0f) Audio.playAt(Audio.GATE_CLOSE, r.getGridX(), r.getGridY(), 1f, 0.15f);
    }

    private static float step(float open, float target, float delta) {
        if (target > open) return Math.min(target, open + delta / GATE_OPEN_SECONDS);
        return Math.max(target, open - delta * (0.6f + 2.4f * (1f - open)));
    }

    /** 1 down to 1 - PULSE_DEPTH: how much of its light the start lectern's halo and runes keep. The pulse eases in once the power flows, and out as it ends. */
    private float dip() {
        return 1f - PULSE_DEPTH * humVolume * (0.5f - 0.5f * MathUtils.cos(MathUtils.PI2 * time / PULSE_SECONDS));
    }

    /** The halos round the lecterns: blue round the start lectern while the tablet is on it, turning to the colour of the flow once it is taken, and fading out with the glow at the end; purple round the end one when the power arrives, turning blue once the tablet is placed. */
    private void halos(float delta) {
        startLectern.halo.set(FLOW).lerp(BLUE, startBlue).mul(DIM).a = (used ? glow.get(startRoom, 0f) : 1f) * dip(); // blue while the tablet is on it, then the colour of the flow

        Lectern.LecternState s = endLectern.getCurrentState();
        boolean charged = s == Lectern.LecternState.POWERED || s == Lectern.LecternState.ACTIVATED; // the power has arrived
        purple = MathUtils.clamp(purple + (charged ? 1 : -1) * delta / FADE_SECONDS, 0f, 1f);
        float toBlue = used ? smooth(blue / 0.6f) : 0f;
        endLectern.halo.set(PURPLE).lerp(BLUE, toBlue).mul(MathUtils.lerp(1f, DIM, toBlue)).a = purple; // only the colour changes from purple to blue, so the light never dips
    }

    /**
     * The start lectern's runes are blue while its tablet is on it, turn white when it is taken, and go dark at the end.
     * The end lectern's are a plain dark until the power arrives, then take a purple tint and swell to magenta in turn, top row first; once its tablet is placed they fade out and the blue climbs up from the bottom.
     */
    private void runes() {
        float k = MathUtils.clamp(blue / 0.6f, 0f, 1f);
        float climb = MathUtils.clamp((blue - 0.6f) / 0.4f, 0f, 1f) * 1.05f, live = purple * (1f - Interpolation.smooth2.apply(k)), cycle = (time / 2.2f) % 1f;
        float spent = used ? 1f - glow.get(startRoom, 0f) : 0f, dip = dip();
        for (int i = 0; i < Lectern.RUNES; i++) {
            float t = i / (Lectern.RUNES - 1f);
            float on = 0.04f + 0.42f * t, off = 0.98f - 0.12f * t;
            float p = MathUtils.clamp((cycle - on) / (off - on), 0f, 1f);
            float swell = Interpolation.sineOut.apply(1f - Math.abs(2f * p - 1f)); // up to the middle of the window and back down
            startLectern.runes[i].set(RUNE_PALE).lerp(BLUE, startBlue).lerp(RUNE_GREY, spent).mul(dip); // dims with the halo
            endLectern.runes[i].set(RUNE_OFF).lerp(RUNE_DARK, live).lerp(MAGENTA, live * swell); // no tint until the power has arrived
            if (1f - t < climb) {
                endLectern.runes[i].set(BLUE);
                if (!runeLit[i]) { // this row of runes has just turned blue
                    runeLit[i] = true;
                    int piece = endLectern.pieceStartingAt(i); // the bottom row of a piece: that piece has started to light up, and it gets its own sound
                    if (piece >= 0) Audio.playAt(Audio.runePieceSound(piece), endLectern.getGridX(), endLectern.getGridY(), Audio.runePieceVolume(piece), 0.6f);
                }
            }
        }
    }

    private static float smooth(float x) {
        x = MathUtils.clamp(x, 0f, 1f);
        return x * x * (3f - 2f * x);
    }
}
