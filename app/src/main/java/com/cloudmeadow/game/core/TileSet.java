package com.cloudmeadow.game.core;

import java.util.ArrayDeque;
import java.util.Arrays;

/** Ordered editor for one complete set. A duplicate drag swaps two slots. */
public final class TileSet {
    public interface Available { boolean has(int id); }
    private final ArrayDeque<int[]> history = new ArrayDeque<>();
    private int[] slots;

    public TileSet(int[] selected) {
        validate(selected);
        slots = selected.clone();
    }

    public static void validate(int[] selected) {
        if (selected.length != Deal.KINDS) throw new IllegalArgumentException("Incomplete tile set");
        for (int i = 0; i < selected.length; i++) {
            if (selected[i] < 0) throw new IllegalArgumentException("Invalid tile");
            for (int j = 0; j < i; j++)
                if (selected[j] == selected[i]) throw new IllegalArgumentException("Duplicate tile");
        }
    }

    /** Earlier saves used a pool of arbitrary size. Keep the saved choices in order,
     * filling missing slots from the original theme without changing the current board. */
    static int[] complete(int[] old) {
        int[] result = Arrays.copyOf(old, Deal.KINDS);
        int size = Math.min(Deal.KINDS, old.length);
        for (int id = 0; size < result.length; id++) {
            int i = 0;
            while (i < size && result[i] != id) i++;
            if (i == size) result[size++] = id;
        }
        validate(result);
        return result;
    }

    public int at(int slot) { return slots[slot]; }
    public int[] tiles() { return slots.clone(); }
    public int indexOf(int tile) {
        for (int i = 0; i < slots.length; i++) if (slots[i] == tile) return i;
        return -1;
    }

    public boolean replace(int slot, int tile) {
        if (slot < 0 || slot >= slots.length || tile < 0 || slots[slot] == tile) return false;
        if (history.size() == 80) history.removeFirst();
        history.addLast(slots.clone());
        int old = indexOf(tile);
        if (old >= 0) slots[old] = slots[slot];
        slots[slot] = tile;
        return true;
    }

    public boolean canUndo() { return !history.isEmpty(); }
    public void undo() {
        if (canUndo()) slots = history.removeLast();
    }

    /** Replace only missing slots, in place, using the first unused built-in faces.
     * Undoing an earlier drag must never bring a deleted tile back. */
    public void repair(Available available) {
        repair(slots, available);
        int[] next = slots;
        java.util.Iterator<int[]> it = history.descendingIterator();
        while (it.hasNext()) {
            int[] previous = it.next();
            repair(previous, available);
            if (Arrays.equals(previous, next)) it.remove();
            else next = previous;
        }
    }

    static void repair(int[] set, Available available) {
        int fallback = 0;
        for (int i = 0; i < set.length; i++) if (!available.has(set[i])) {
            while (contains(set, fallback)) fallback++;
            set[i] = fallback++;
        }
    }

    private static boolean contains(int[] set, int value) {
        for (int id : set) if (id == value) return true;
        return false;
    }
}
