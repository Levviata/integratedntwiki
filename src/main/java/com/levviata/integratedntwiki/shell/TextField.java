package com.levviata.integratedntwiki.shell;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Single-line text editing model for the URL bar: text, caret, selection and horizontal scroll. Pure (no Minecraft
 * types) so it can be tested; widths come from a {@link Metrics} supplied by the caller (Minecraft's font).
 */
public final class TextField {
    public interface Metrics {
        int width(String text);
    }

    public static final int MAX_LENGTH = 2048;

    private String text = "";
    private int caret, anchor, first;
    private final Deque<State> undo = new ArrayDeque<>();
    private final Deque<State> redo = new ArrayDeque<>();

    private record State(String text, int caret, int anchor) {}

    public String text() { return text; }
    public int caret() { return caret; }
    public int first() { return first; }
    public boolean hasSelection() { return caret != anchor; }
    public int selectionStart() { return Math.min(caret, anchor); }
    public int selectionEnd() { return Math.max(caret, anchor); }
    public String selectedText() { return text.substring(selectionStart(), selectionEnd()); }

    public void setText(String value) {
        text = clean(value);
        if (text.length() > MAX_LENGTH) text = text.substring(0, MAX_LENGTH);
        caret = anchor = text.length();
        first = 0;
        undo.clear();
        redo.clear();
    }

    public void selectAll() {
        anchor = 0;
        caret = text.length();
    }

    /** Replaces the selection (if any) with {@code value}; control characters and line breaks are dropped. */
    public void insert(String value) {
        String add = clean(value);
        if (add.isEmpty() && !hasSelection()) return;
        pushUndo();
        deleteSelectionInternal();
        int room = MAX_LENGTH - text.length();
        if (add.length() > room) add = add.substring(0, room);
        text = text.substring(0, caret) + add + text.substring(caret);
        caret += add.length();
        anchor = caret;
        redo.clear();
    }

    public boolean deleteSelection() {
        if (!hasSelection()) return false;
        pushUndo();
        deleteSelectionInternal();
        redo.clear();
        return true;
    }

    private boolean deleteSelectionInternal() {
        if (!hasSelection()) return false;
        int start = selectionStart(), end = selectionEnd();
        text = text.substring(0, start) + text.substring(end);
        caret = anchor = start;
        return true;
    }

    public void backspace(boolean word) {
        if (hasSelection()) {
            deleteSelection();
            return;
        }
        if (caret == 0) return;
        pushUndo();
        int to = word ? wordLeft(caret) : caret - 1;
        text = text.substring(0, to) + text.substring(caret);
        caret = anchor = to;
        redo.clear();
    }

    public void delete(boolean word) {
        if (hasSelection()) {
            deleteSelection();
            return;
        }
        if (caret == text.length()) return;
        pushUndo();
        int to = word ? wordRight(caret) : caret + 1;
        text = text.substring(0, caret) + text.substring(to);
        anchor = caret;
        redo.clear();
    }

    public void undo() {
        if (undo.isEmpty()) return;
        redo.push(state());
        restore(undo.pop());
    }

    public void redo() {
        if (redo.isEmpty()) return;
        undo.push(state());
        restore(redo.pop());
    }

    private State state() {
        return new State(text, caret, anchor);
    }

    private void restore(State state) {
        text = state.text();
        caret = state.caret();
        anchor = state.anchor();
        first = Math.min(first, text.length());
    }

    private void pushUndo() {
        undo.push(state());
        while (undo.size() > 100) undo.removeLast();
    }

    public void left(boolean select, boolean word) {
        if (!select && hasSelection()) {
            caret = anchor = selectionStart();
            return;
        }
        moveTo(word ? wordLeft(caret) : Math.max(0, caret - 1), select);
    }

    public void right(boolean select, boolean word) {
        if (!select && hasSelection()) {
            caret = anchor = selectionEnd();
            return;
        }
        moveTo(word ? wordRight(caret) : Math.min(text.length(), caret + 1), select);
    }

    public void home(boolean select) { moveTo(0, select); }
    public void end(boolean select) { moveTo(text.length(), select); }

    /** Puts the caret at the character boundary nearest to {@code x} (pixels from the left of the visible text). */
    public void setCaretFromX(int x, boolean extendSelection, Metrics metrics) {
        int best = first, bestDistance = Math.abs(x), width = 0;
        for (int i = first; i < text.length(); i++) {
            width += metrics.width(String.valueOf(text.charAt(i)));
            int distance = Math.abs(x - width);
            if (distance < bestDistance) {
                best = i + 1;
                bestDistance = distance;
            }
            if (width >= x) break;
        }
        moveTo(best, extendSelection);
    }

    /** Scrolls so the caret is visible in {@code width} pixels, and returns the part of the text that fits from there. */
    public String view(Metrics metrics, int width) {
        int[] prefix = new int[text.length() + 1];
        for (int i = 0; i < text.length(); i++) prefix[i + 1] = prefix[i] + metrics.width(String.valueOf(text.charAt(i)));
        first = Math.min(first, text.length());
        if (caret < first) first = caret;
        while (first < caret && prefix[caret] - prefix[first] > width) first++;
        // text got shorter or the field wider: use the free space instead of leaving a gap on the right
        while (first > 0 && prefix[text.length()] - prefix[first - 1] <= width) first--;
        int end = first;
        while (end < text.length() && prefix[end + 1] - prefix[first] <= width) end++;
        return text.substring(first, end);
    }

    private void moveTo(int to, boolean select) {
        caret = to;
        if (!select) anchor = to;
    }

    private int wordLeft(int from) {
        int i = from;
        while (i > 0 && !Character.isLetterOrDigit(text.charAt(i - 1))) i--;
        while (i > 0 && Character.isLetterOrDigit(text.charAt(i - 1))) i--;
        return i;
    }

    private int wordRight(int from) {
        int i = from;
        while (i < text.length() && !Character.isLetterOrDigit(text.charAt(i))) i++;
        while (i < text.length() && Character.isLetterOrDigit(text.charAt(i))) i++;
        return i;
    }

    private static String clean(String value) {
        if (value == null) return "";
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= 32 && c != 127) out.append(c);
        }
        return out.toString();
    }
}
