package com.badlogic.cristinarubylee.controllers;

import com.badlogic.cristinarubylee.util.Audio;
import com.badlogic.cristinarubylee.util.Typewriter;
import com.badlogic.gdx.Gdx;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;


public class SpeechController {
    private record Line(String text, boolean[] emphasis, float hold, float pause, boolean unlock) {}
    private record Section(String event, String after, List<Line> lines) {}

    private static final Pattern OPTION = Pattern.compile("\\{(?:(unlock)|(hold|pause)=(\\d+(?:\\.\\d+)?))\\}\\s*$"); // at the end of a line

    private final List<Section> waiting = new ArrayList<>(); // sections that haven't started yet
    private final Set<String> happened = new HashSet<>();
    private final ArrayDeque<Line> queue = new ArrayDeque<>();
    private boolean locked; // the script has an {unlock} line that hasn't started yet

    private Line line, next; // being said / waiting out its pause (both null when quiet)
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
        StringBuilder text = new StringBuilder(); // the line without its * marks
        boolean[] emphasis = new boolean[row.length()]; // for each letter of text: is it between * marks
        boolean on = false;
        for (char c : row.replace("\\n", "\n").toCharArray()) {
            if (c == '*') on = !on;
            else emphasis[text.length()] = on;
            if (c != '*') text.append(c);
        }
        return new Line(text.toString(), emphasis, hold, pause, unlock);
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
                if ((next = queue.poll()) == null) return;
                wait += next.pause;
            }
            if (wait > 0f) return;
            line = next;
            next = null;
            if (line.unlock) locked = false;
            typer = new Typewriter(line.text, 28f, Audio.SPEECH_TYPE, 0.6f, 2);
            hold = line.hold >= 0f ? line.hold : 0.7f + 0.04f * line.text.length(); // after typing, unless {hold=}
        }
        typer.update(delta);
        if (typer.isDone() && (hold -= delta) <= 0f) {
            line = null;
            wait = 0.7f; // quiet between lines
        }
    }

    /** Finishes typing the line, or moves past it once it is typed. */
    public void skip() {
        if (line == null) return;
        if (typer.isDone()) hold = 0f;
        else typer.skip();
    }

    /** False until the line marked {unlock} starts (always true if the script has none). */
    public boolean canMove() { return !locked; }

    public boolean isSpeaking() { return line != null; }
    public String getText() { return line.text; }
    public boolean[] getEmphasis() { return line.emphasis; }
    public int getShown() { return typer.getShown(); }
}
