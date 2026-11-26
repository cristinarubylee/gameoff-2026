package com.badlogic.cristinarubylee.models.props;

import com.badlogic.cristinarubylee.controllers.SpeechController;
import com.badlogic.cristinarubylee.models.Inventory;
import com.badlogic.cristinarubylee.util.Assets;
import com.badlogic.cristinarubylee.util.Config;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.math.MathUtils;

import java.util.List;
import java.util.function.Consumer;

public class StoryProp extends Interactable {

    public record StoryType(int offset, float width, float height, boolean solid, boolean flat, int wall, Inventory.Item gives, Phase before, Phase after) {

        /** What the next press of E reads, once every reading of a phase has been read. */
        public enum Cycle { LOOP, STAY_LAST, RANDOM }

        /** art: the picture's file. readings: what one press of E says, one speech box per entry (same marks as the speech scripts). */
        public record Phase(String art, Cycle cycle, List<List<String>> readings) {}
    }

    protected final StoryType type;
    private final SpeechController speech;
    private final Inventory inventory;
    private final Consumer<Runnable> grab; // plays the grab animation, then runs what it is given
    private final Texture afterTex; // null if nothing can be taken
    private int beforeRead = -1, afterRead = -1; // the reading each phase said last, -1 if none yet
    private boolean grabbing; // the player said Yes and the animation has not finished

    public StoryProp(float localX, float localY, StoryType type, SpeechController speech, Inventory inventory, Consumer<Runnable> grab) {
        this(localX, localY, type, type.width(), type.height(), speech, inventory, grab);
    }

    /** width, height: the box the player uses it from, in tiles, for a prop that doesn't use the footprint as it is written (see WallStoryProp). */
    protected StoryProp(float localX, float localY, StoryType type, float width, float height, SpeechController speech, Inventory inventory, Consumer<Runnable> grab) {
        super(localX, localY, Assets.texture(type.before().art()), width, height, type.offset());
        this.type = type;
        this.speech = speech;
        this.inventory = inventory;
        this.grab = grab;
        this.afterTex = type.after() == null ? null : Assets.texture(type.after().art());
        setSolid(type.solid());
        addTrigger(() -> {
            List<String> reading = nextReading();
            if (type.gives() == null || isTaken()) speech.say(reading);
            else speech.ask(reading, "Take it?", this::take);
        });
    }

    private boolean isTaken() { return type.gives() != null && inventory.has(type.gives()); }

    /** The player said Yes: the item is theirs once the animation has finished. */
    private void take() {
        grabbing = true;
        grab.accept(() -> {
            inventory.add(type.gives());
            grabbing = false;
        });
    }

    /** The reading to say now, by the phase's cycle. */
    private List<String> nextReading() {
        boolean taken = isTaken();
        StoryType.Phase phase = taken ? type.after() : type.before();
        int last = taken ? afterRead : beforeRead, count = phase.readings().size();
        int i = switch (phase.cycle()) {
            case LOOP -> (last + 1) % count;
            case STAY_LAST -> Math.min(last + 1, count - 1);
            case RANDOM -> count == 1 ? 0 : last < 0 ? MathUtils.random(count - 1) : (last + 1 + MathUtils.random(count - 2)) % count; // never the last one twice
        };
        if (taken) afterRead = i;
        else beforeRead = i;
        return phase.readings().get(i);
    }

    @Override protected Texture texture() { return isTaken() ? afterTex : super.texture(); }

    @Override public float getHeight() { return texture().getHeight() / Config.PIXELS_PER_UNIT; }

    /** True if this is drawn flat on the floor, before the player and the other props. */
    public boolean isFlat() { return type.flat(); }

    // Just in front of the walls and their gates (up to +0.02, see WallStoryProp) and behind everything that stands on the floor (from about +0.3)
    @Override public float getDepth() { return type.flat() ? room.getGridX() + room.getGridY() + 0.03f : super.getDepth(); }

    @Override public boolean animatesOnInteract() { return false; }

    @Override public String getPrompt() { return ""; }

    @Override public boolean canInteract() { return !grabbing && !speech.isBusy(); }
}
