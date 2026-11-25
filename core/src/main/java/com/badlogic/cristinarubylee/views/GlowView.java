package com.badlogic.cristinarubylee.views;

import com.badlogic.cristinarubylee.controllers.PowerController;
import com.badlogic.cristinarubylee.models.Room;
import com.badlogic.cristinarubylee.models.props.Interactable;
import com.badlogic.cristinarubylee.models.props.Lectern;
import com.badlogic.cristinarubylee.traits.Drawable;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;

public class GlowView implements Drawable {
    private static final Color CABLE = PowerController.FLOW;
    private static final float STRENGTH = 0.78f;
    private static final float CABLE_WIDTH = 0.4f, PULSE_WIDTH = 0.15f, HALO_WIDTH = 2f, PULSE_SPACING = 0.1f; // grid units
    private static final int SEGMENTS = 8; // a connector's glow is drawn in this many pieces, each as bright as it should be there

    private final Texture halo, strip, cap;
    private final Array<Room> rooms;
    private final PowerController power;
    private final Vector2 point = new Vector2();
    private final Matrix4 iso = new Matrix4(), before = new Matrix4(); // grid space to world, and what the batch had
    private float time;

    public GlowView(Texture halo, Texture strip, Texture cap, Array<Room> rooms, PowerController power) {
        this.halo = halo;
        this.strip = strip;
        this.cap = cap;
        this.rooms = rooms;
        this.power = power;
        float sx = Room.worldX(0f, 1f) - Room.worldX(0f, 0f), sy = Room.worldY(0f, 1f) - Room.worldY(0f, 0f); // world step along grid y; along grid x it is (-sx, sy)
        iso.val[Matrix4.M00] = -sx;
        iso.val[Matrix4.M01] = sx;
        iso.val[Matrix4.M10] = sy;
        iso.val[Matrix4.M11] = sy;
        for (Texture t : new Texture[]{halo, strip, cap}) t.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear);
    }

    @Override public float getDepth() { return -500f; } // after every floor (about -1000), before walls and props
    @Override public float getOpacity() { return 1f; }

    @Override
    public void draw(SpriteBatch batch) {
        time += Gdx.graphics.getDeltaTime();
        batch.setBlendFunctionSeparate(GL20.GL_ONE, GL20.GL_ONE_MINUS_SRC_COLOR, GL20.GL_ZERO, GL20.GL_ONE); // screen: light never clips
        before.set(batch.getTransformMatrix());
        for (Room room : rooms) {
            iso.val[Matrix4.M03] = Room.worldX(0f, 0f) + room.getLiftX();
            iso.val[Matrix4.M13] = Room.worldY(0f, 0f) + room.getLiftY();
            batch.setTransformMatrix(iso);
            float fade = room.getFloorOpacity();
            float own = fade * power.getGlow(room); // fading in or out as the power comes and goes
            float shimmer = STRENGTH * (0.93f + 0.07f * MathUtils.sin(time * 2.6f));
            for (int d = 0; d < 4; d++) {
                Room.Connector c = room.getConnector(d);
                if (c == null || !c.isLit() || own < 0.001f) continue;
                Room next = c.isLinked() ? next(room, d) : null;
                float beyond = next == null ? 0f : next.getFloorOpacity() * power.getGlow(next);
                float edge = 2f * own * beyond / (own + beyond); // how bright it is at the room's edge: the same from either side, and nothing if the room beyond shows nothing
                float len = PowerController.length(d), from = c.getLitFrom(), to = c.getLitTo();
                float angle = MathUtils.atan2(PowerController.DY[d], PowerController.DX[d]) * MathUtils.radDeg; // along a grid axis: 0, 90, 180 or 270
                for (int s = 0; s < SEGMENTS; s++) {
                    float a = Math.max(from, s / (float) SEGMENTS), b = Math.min(to, (s + 1) / (float) SEGMENTS);
                    if (b <= a) continue;
                    tint(batch, CABLE, shimmer * level(own, edge, (a + b) / 2f));
                    line(batch, room, d, a, b, angle);
                }
                // round ends where the glow stops short: the cap image is bright along its top edge and fades downward
                if (from > 0f) {
                    tint(batch, CABLE, shimmer * level(own, edge, from));
                    cap(batch, at(room, d, from).x, point.y, angle + 180f);
                }
                if (to < 1f) {
                    tint(batch, CABLE, shimmer * level(own, edge, to));
                    cap(batch, at(room, d, to).x, point.y, angle);
                }
                // a bend or a dead end at the hub: round off the corner the strips leave (a straight run needs nothing, the other strip covers it)
                Room.Connector across = room.getConnector((d + 2) % 4);
                if (from <= 0f && !(across != null && across.isLit() && across.getLitFrom() <= 0f)) {
                    tint(batch, CABLE, shimmer * own);
                    cap(batch, at(room, d, 0f).x, point.y, angle + 180f);
                }
                // pulses run away from the source
                float step = PULSE_SPACING / len, phase = (c.isInward() ? -power.getFlow() : power.getFlow()) / len;
                for (float t = (phase % step + step) % step; t < to; t += step) {
                    if (t <= from) continue;
                    tint(batch, CABLE, shimmer * level(own, edge, t));
                    spot(batch, at(room, d, t).x, point.y, PULSE_WIDTH);
                }
            }

            for (Interactable p : room.getProps()) {
                if (!(p instanceof Lectern l) || l.halo.a < 0.001f) continue;
                tint(batch, l.halo, l.halo.a * fade * (0.93f + 0.07f * MathUtils.sin(time * 2f)));
                spot(batch, l.getGridX(), l.getGridY(), HALO_WIDTH);
            }
        }
        batch.setTransformMatrix(before);
        batch.setColor(Color.WHITE);
        batch.setBlendFunction(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);
    }

    /** The room beyond a room's edge in a direction, or null. Indexed on purpose: the draw loop is using the array's iterator. */
    private Room next(Room room, int d) {
        for (int i = 0; i < rooms.size; i++) {
            Room r = rooms.get(i);
            if (r.getGridX() == room.getGridX() + PowerController.DX[d] && r.getGridY() == room.getGridY() + PowerController.DY[d]) return r;
        }
        return null;
    }

    /** How bright the glow is a fraction t of the way along a connector: this room's at the hub, easing to the edge's at the room's edge. */
    private static float level(float own, float edge, float t) { return own + (edge - own) * t * t * (3f - 2f * t); }

    /** The glow strip along a connector between two fractions of its length. */
    private void line(SpriteBatch batch, Room room, int d, float a, float b, float angle) {
        float x0 = at(room, d, a).x, y0 = point.y, x1 = at(room, d, b).x, y1 = point.y;
        float length = Vector2.len(x1 - x0, y1 - y0);
        batch.draw(strip, (x0 + x1 - length) / 2f, (y0 + y1 - CABLE_WIDTH) / 2f, length / 2f, CABLE_WIDTH / 2f, length, CABLE_WIDTH, 1f, 1f, angle,
            0, 0, strip.getWidth(), strip.getHeight(), false, false);
    }

    /** Grid position a fraction t of the way along a room's connector from its hub (into `point`). */
    private Vector2 at(Room room, int d, float t) {
        float len = PowerController.length(d) * t;
        return point.set(room.getVisX() + Room.WALL_THICKNESS / 2f + PowerController.DX[d] * len,
            room.getVisY() +  Room.WALL_THICKNESS / 2f + PowerController.DY[d] * len);
    }

    /** With this blend the color is the light, so the strength goes into it. */
    private static void tint(SpriteBatch batch, Color c, float k) { batch.setColor(c.r * k, c.g * k, c.b * k, 1f); }

    private void spot(SpriteBatch batch, float x, float y, float w) { batch.draw(halo, x - w / 2f, y - w / 2f, w, w); }

    private void cap(SpriteBatch batch, float x, float y, float angle) {
        batch.draw(cap, x - CABLE_WIDTH / 2f, y - CABLE_WIDTH / 2f, CABLE_WIDTH / 2f, CABLE_WIDTH / 2f, CABLE_WIDTH, CABLE_WIDTH / 2f, 1f, 1f, angle + 90f,
            0, 0, cap.getWidth(), cap.getHeight(), false, false);
    }
}
