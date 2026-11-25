package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Typewriter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public class SpeechController {
    public static final int YES = 0; // the options of a question, in the order they are shown: Yes, No

    private record Line(String text, boolean[] emphasis, boolean[] quoted, float hold, float pause, boolean unlock, boolean question) {}
    private record Section(String event, String after, List<Line> lines) {}

    private static final Pattern OPTION = Pattern.compile("\\{(?:(unlock)|(hold|pause)=(\\d+(?:\\.\\d+)?))\\}\\s*$"); // at the end of a line

    private final List<Section> waiting = new ArrayList<>(); // sections that haven't started yet
    private final Set<String> happened = new HashSet<>();
    private final ArrayDeque<Line> queue = new ArrayDeque<>();
    private boolean locked; // the script has an {unlock} line that hasn't started yet

    private Line line, next; // being said / waiting out its pause (both null when quiet)
    private Runnable onYes; // what the question being asked does when the player picks Yes
    private int choice = YES; // the option the player is on
    private boolean fromProp; // a prop is talking: the player stands still until it is done
    private Typewriter typer;
    private float wait, hold;

    /** A missing file is fine: that level just has no speech. */
    public SpeechController(String path) {
        if (!Gdx.files.internal(path).exists()) return;
        Section section = null;
        for (String row : Gdx.files.internal(path).readString("UTF-8").split("\\r?\\n")) {
            row = row.replace("\uFEFF", "").trim();
            if (row.isEmpty() || row.startsWith("#")) continue;
            if (row.startsWith("[") && row.endsWith("]")) {
                String[] p = row.substring(1, row.length() - 1).trim().split("\\s+"); // event [after=other]
                waiting.add(section = new Section(p[0], p.length > 1 ? p[1].replace("after=", "") : null, new ArrayList<>()));
            } else if (section != null) {
                section.lines.add(parse(row));
            }
        }
    }

    private Line parse(String row) {
        float hold = -1f, pause = 0f;
        boolean unlock = false;
        for (Matcher m; (m = OPTION.matcher(row)).find(); row = row.substring(0, m.start()).trim()) {
            if (m.group(1) != null) unlock = true;
            else if (m.group(2).equals("hold")) hold = Float.parseFloat(m.group(3));
            else pause = Float.parseFloat(m.group(3));
        }
        locked |= unlock;
        // The line without its * and ^ marks. The two are independent switches, so they can overlap or cross.
        // Each ^ becomes a quotation mark (so ^hi^ becomes "hi")
        StringBuilder text = new StringBuilder();
        boolean[] emphasis = new boolean[row.length() + 1]; // for each letter of text: is it between * marks
        boolean[] quoted = new boolean[row.length() + 1]; // for each letter of text: is it between ^ marks (the quotation marks too)
        boolean em = false, quote = false;
        for (char c : row.replace("\\n", "\n").toCharArray()) {
            if (c == '*') {
                em = !em;
            } else if (c == '^') {
                quote = !quote;
                emphasis[text.length()] = em;
                quoted[text.length()] = true;
                text.append('"');
            } else {
                emphasis[text.length()] = em;
                quoted[text.length()] = quote;
                text.append(c);
            }
        }
        if (quote) {
            emphasis[text.length()] = em;
            quoted[text.length()] = true;
            text.append('"');
        }
        return new Line(text.toString(), emphasis, quoted, hold, pause, unlock, false);
    }

    /** Something happened in the game: start the sections named after it (once each). */
    public void trigger(String event) {
        happened.add(event);
        waiting.removeIf(s -> {
            boolean go = s.event.equals(event) && (s.after == null || happened.contains(s.after));
            if (go) queue.addAll(s.lines);
            return go;
        });
    }

    public void update(float delta) {
        if (line == null) {
            wait = Math.max(0f, wait - delta);
            if (next == null) {
                if ((next = queue.poll()) == null) {
                    fromProp = false; // everything a prop had to say has been said
                    return;
                }
                wait += next.pause;
            }
            if (wait > 0f) return;
            line = next;
            next = null;
            if (line.unlock) locked = false;
            typer = new Typewriter(line.text, 28f, Audio.SPEECH_TYPE, 0.6f, 2);
            hold = line.question ? Float.POSITIVE_INFINITY // a question stays until it is answered
                : line.hold >= 0f ? line.hold : 0.7f + 0.04f * line.text.length(); // after typing, unless {hold=}
        }
        typer.update(delta);
        if (typer.isDone() && (hold -= delta) <= 0f) {
            line = null;
            wait = 0.3f; // quiet between lines
        }
    }

    public void say(List<String> rows) {
        fromProp = true;
        for (String row : rows) queue.add(parse(row));
    }

    /** Says the rows, then asks a question. */
    public void ask(List<String> rows, String question, Runnable onYes) {
        say(rows);
        Line q = parse(question);
        queue.add(new Line(q.text, q.emphasis, q.quoted, q.hold, q.pause, false, true));
        this.onYes = onYes;
        choice = YES;
    }

    /**
     * Lets the player answer a question, like the main menu: arrows (or W/S) move, Enter or Space picks, or the mouse.
     * hovered: the option the mouse has just moved onto, or -1. clicked: the option the mouse clicked, or -1.
     */
    public void answer(int hovered, int clicked) {
        if (!isAsking()) return;
        int before = choice;
        if (hovered >= 0) choice = hovered;
        if (Gdx.input.isKeyJustPressed(Input.Keys.UP) || Gdx.input.isKeyJustPressed(Input.Keys.W)
            || Gdx.input.isKeyJustPressed(Input.Keys.DOWN) || Gdx.input.isKeyJustPressed(Input.Keys.S)) {
            choice = 1 - choice;
        }
        if (choice != before) Audio.play(Audio.UI_MOVE);
        if (clicked >= 0) choice = clicked;
        if (clicked >= 0 || Gdx.input.isKeyJustPressed(Input.Keys.ENTER) || Gdx.input.isKeyJustPressed(Input.Keys.SPACE) || Gdx.input.isKeyJustPressed(Input.Keys.E)) {
            Audio.play(Audio.UI_SELECT);
            hold = 0f; // the question goes away
            if (choice == YES) onYes.run();
        }
    }

    /** True while the question is the line being said, even before it has been typed. */
    public boolean isQuestion() { return line != null && line.question; }

    /** True while the question is up and waiting for an answer. */
    public boolean isAsking() { return isQuestion() && typer.isDone(); }

    public int getChoice() { return choice; }

    /** True while anything is being said or is waiting to be said. */
    public boolean isBusy() { return line != null || next != null || !queue.isEmpty(); }

    /** Finishes typing the line, or moves past it once it is typed. A question is only moved past by answering it. */
    public void skip() {
        if (line == null) return;
        if (!typer.isDone()) typer.skip();
        else if (!line.question) hold = 0f;
    }

    /** False until the line marked {unlock} starts (always true if the script has none), and while a prop is talking. */
    public boolean canMove() { return !locked && !(fromProp && isBusy()); }

    public boolean isSpeaking() { return line != null; }
    public String getText() { return line.text; }
    public boolean[] getEmphasis() { return line.emphasis; }
    public boolean[] getQuoted() { return line.quoted; }
    public int getShown() { return typer.getShown(); }
}
