package com.cloudmeadow.game.core;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** A single round. The board index is the paint order, from the ground up. */
public final class Round {
    public static final int CAPACITY = 7;
    public static final int MOVE_OUT = 1, UNDO = 2, SHUFFLE = 4;
    public static final int UNIT = 24;
    public static final int MAX_CARDS = 300;
    public static final int COLUMNS = 3;
    private enum Revival { READY, USED, DECLINED }

    public static final class Place {
        public final int x, y, layer, pile;
        Place(int x, int y, int layer, int pile) {
            this.x = x;
            this.y = y;
            this.layer = layer;
            this.pile = pile;
        }
        boolean overlaps(Place other) {
            return Math.abs(x - other.x) < UNIT && Math.abs(y - other.y) < UNIT;
        }
    }

    public final int pattern;
    public final long seed;
    private final Place[] places;
    final int[] faces;
    final boolean[] onBoard;
    final int[] blockers;
    final int[][] below;
    private final List<Integer> tray = new ArrayList<>();
    private final List<Integer> reserve = new ArrayList<>();
    // Insertion order gives the depth. A pick never changes the column, so a
    // restored pick also returns to its old position, including across a save.
    private final int[] column;
    private Revival revival = Revival.READY;
    public final List<Integer> slots = Collections.unmodifiableList(tray);
    public final List<Integer> parked = Collections.unmodifiableList(reserve);
    private Move last;
    private int tools = MOVE_OUT | UNDO | SHUFFLE;
    private int remaining;

    /** Only a pick can be undone. A match can restore all three of its tiles. */
    private static final class Move {
        final int id;
        final List<Integer> tray, reserve;
        Move(int id, List<Integer> tray, List<Integer> reserve) {
            this.id = id;
            this.tray = new ArrayList<>(tray);
            this.reserve = new ArrayList<>(reserve);
        }
    }

    Round(Place[] places, int pattern, long seed) {
        this.pattern = pattern;
        this.seed = seed;
        this.places = places;
        int n = places.length;
        faces = new int[n];
        onBoard = new boolean[n];
        Arrays.fill(onBoard, true);
        blockers = new int[n];
        below = new int[n][];
        column = new int[n];
        Arrays.fill(column, -1);
        mapOverlaps();
    }

    private void mapOverlaps() {
        // The same index order is used by the renderer, including for old saves.
        int[] buffer = new int[total()];
        for (int i = 0; i < total(); i++) {
            int size = 0;
            for (int j = 0; j < i; j++) {
                if (places[i].overlaps(places[j])) buffer[size++] = j;
            }
            below[i] = Arrays.copyOf(buffer, size);
        }
        rebuild();
    }

    void rearrange(Place[] next) {
        System.arraycopy(next, 0, places, 0, total());
        mapOverlaps();
    }

    private void rebuild() {
        remaining = 0;
        Arrays.fill(blockers, 0);
        for (int i = 0; i < total(); i++) if (onBoard[i]) {
            remaining++;
            for (int lower : below[i]) blockers[lower]++;
        }
    }

    public int total() { return faces.length; }
    public int remaining() { return remaining; }
    public int cleared() { return total() - remaining - tray.size() - reserve.size(); }
    public boolean won() { return cleared() == total(); }
    public boolean full() { return tray.size() >= CAPACITY; }
    public boolean awaitingRevival() { return full() && revival == Revival.READY; }
    public boolean lost() { return full() && revival != Revival.READY; }
    public boolean revived() { return revival == Revival.USED; }
    public int face(int id) { return faces[id]; }
    public Place place(int id) { return places[id]; }
    public boolean present(int id) { return id >= 0 && id < total() && onBoard[id]; }
    public boolean exposed(int id) { return present(id) && blockers[id] == 0; }
    public int covers(int id) { return blockers[id]; }
    public boolean available(int tool) { return (tools & tool) != 0; }
    public int lastPick() { return last == null ? -1 : last.id; }
    public int column(int id) { return column[id]; }

    public boolean topOfReserve(int id) {
        if (id < 0 || id >= total() || column[id] < 0) return false;
        for (int i = reserve.size() - 1; i >= 0; i--) {
            int tile = reserve.get(i);
            if (column[tile] == column[id]) return tile == id;
        }
        return false;
    }

    public boolean uses(int type) {
        for (int face : faces) if (face == type) return true;
        return false;
    }

    /** Only needed if recovering a backup snapshot from before the removal of a
     * retired image. Remap a whole type together, including the tray and undo. */
    void repairFaces(TileSet.Available readable) {
        int fallback = 0;
        for (int face : faces) if (!readable.has(face)) {
            while (uses(fallback)) fallback++;
            for (int i = 0; i < faces.length; i++) if (faces[i] == face) faces[i] = fallback;
            fallback++;
        }
    }

    public boolean usable(int tool) {
        if (!available(tool) || won() || full()) return false;
        if (tool == MOVE_OUT) return !tray.isEmpty();
        if (tool == UNDO) return last != null;
        return tool == SHUFFLE && remaining >= 2;
    }

    /** Returns the index at which a new tile will be placed, before a possible match. */
    public int insertAt(int id) {
        for (int i = tray.size() - 1; i >= 0; i--) {
            if (faces[tray.get(i)] == faces[id]) return i + 1;
        }
        return tray.size();
    }

    public boolean pick(int id) {
        if (full() || (!exposed(id) && !topOfReserve(id))) return false;
        if (available(UNDO)) last = new Move(id, tray, reserve);
        if (onBoard[id]) {
            onBoard[id] = false;
            remaining--;
            for (int lower : below[id]) blockers[lower]--;
        } else {
            reserve.remove(Integer.valueOf(id));
        }
        int at = insertAt(id);
        tray.add(at, id);
        // Resolve matches before checking capacity: the seventh slot can save a round.
        if (at >= 2 && faces[tray.get(at - 2)] == faces[id]) {
            tray.subList(at - 2, at + 1).clear();
        }
        return true;
    }

    private void moveToReserve() {
        List<Integer> first = tray.subList(0, Math.min(COLUMNS, tray.size()));
        for (int i = 0; i < first.size(); i++) column[first.get(i)] = i;
        reserve.addAll(first);
        first.clear();
        last = null;
    }

    public boolean revive() {
        if (!awaitingRevival()) return false;
        revival = Revival.USED;
        moveToReserve();
        return true;
    }

    public boolean declineRevival() {
        if (!awaitingRevival()) return false;
        revival = Revival.DECLINED;
        last = null;
        return true;
    }

    public boolean use(int tool) { return use(tool, false); }

    public boolean use(int tool, boolean sidePiles) {
        if (!usable(tool)) return false;
        if (tool == UNDO) {
            tray.clear();
            tray.addAll(last.tray);
            reserve.clear();
            reserve.addAll(last.reserve);
            if (!reserve.contains(last.id)) {
                onBoard[last.id] = true;
                remaining++;
                for (int lower : below[last.id]) blockers[lower]++;
            }
        } else if (tool == MOVE_OUT) {
            moveToReserve();
        } else {
            Deal.shuffle(this, new Random(seed ^ (0x4f1bbcdcL * remaining) ^ tray.hashCode()), sidePiles);
        }
        last = null;
        tools &= ~tool;
        return true;
    }

    public void write(DataOutput out) throws IOException {
        out.writeByte(pattern);
        out.writeLong(seed);
        out.writeByte(tools);
        out.writeByte(revival.ordinal());
        out.writeShort(total());
        for (int id = 0; id < total(); id++) {
            Place p = places[id];
            out.writeShort(p.x);
            out.writeShort(p.y);
            out.writeByte(p.layer);
            out.writeByte(p.pile);
            out.writeInt(faces[id]);
            out.writeBoolean(onBoard[id]);
        }
        writeIds(out, tray);
        writeReserve(out, reserve);
        out.writeBoolean(last != null);
        if (last != null) {
            out.writeShort(last.id);
            writeIds(out, last.tray);
            writeReserve(out, last.reserve);
        }
    }

    private static void writeIds(DataOutput out, List<Integer> list) throws IOException {
        out.writeByte(list.size());
        for (int i : list) out.writeShort(i);
    }
    private void writeReserve(DataOutput out, List<Integer> list) throws IOException {
        writeIds(out, list);
        for (int id : list) out.writeByte(column[id]);
    }
    private List<Integer> readIds(DataInput in, int limit) throws IOException {
        int n = in.readUnsignedByte();
        if (n > limit) throw new IOException("Invalid slot count");
        List<Integer> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            int id = in.readUnsignedShort();
            if (id >= total() || onBoard[id] || list.contains(id)) throw new IOException("Invalid slot");
            list.add(id);
        }
        return list;
    }

    private List<Integer> readReserve(DataInput in, boolean legacy) throws IOException {
        int layers = (available(MOVE_OUT) ? 0 : 1) + (revived() ? 1 : 0);
        List<Integer> ids = readIds(in, COLUMNS * layers);
        int[] heights = new int[COLUMNS];
        for (int i = 0; i < ids.size(); i++) {
            int id = ids.get(i), col = legacy ? i : in.readUnsignedByte();
            if (col >= COLUMNS || ++heights[col] > layers
                    || (!legacy && column[id] >= 0 && column[id] != col))
                throw new IOException("Invalid reserve column");
            column[id] = col;
        }
        return ids;
    }

    static Round read(DataInput in, int faceCount, boolean legacy) throws IOException {
        int pattern = in.readUnsignedByte();
        long seed = in.readLong();
        int tools = in.readUnsignedByte(), state = legacy ? 0 : in.readUnsignedByte();
        int n = in.readUnsignedShort();
        if (n < 3 || n > MAX_CARDS || n % 3 != 0 || tools > 7
                || state >= Revival.values().length || pattern >= Deal.PATTERNS.length)
            throw new IOException("Invalid game");
        Place[] places = new Place[n];
        int[] kinds = new int[n];
        boolean[] active = new boolean[n];
        for (int i = 0; i < n; i++) {
            places[i] = new Place(in.readShort(), in.readShort(), in.readUnsignedByte(), in.readUnsignedByte());
            if (places[i].pile > 4) throw new IOException("Invalid pile");
            kinds[i] = in.readInt();
            if (kinds[i] < 0 || kinds[i] >= faceCount) throw new IOException("Missing tile");
            active[i] = in.readBoolean();
        }
        Round r = new Round(places, pattern, seed);
        r.tools = tools;
        r.revival = Revival.values()[state];
        System.arraycopy(kinds, 0, r.faces, 0, n);
        System.arraycopy(active, 0, r.onBoard, 0, n);
        r.rebuild();
        r.tray.addAll(r.readIds(in, CAPACITY));
        r.reserve.addAll(r.readReserve(in, legacy));
        if (in.readBoolean()) {
            int id = in.readUnsignedShort();
            if (id >= n || active[id] || !r.available(UNDO)) throw new IOException("Invalid move");
            r.last = new Move(id, r.readIds(in, CAPACITY - 1), r.readReserve(in, legacy));
            List<Integer> after = new ArrayList<>(r.last.reserve);
            after.remove(Integer.valueOf(id));
            if (!after.equals(r.reserve) || !Collections.disjoint(r.last.tray, r.last.reserve))
                throw new IOException("Invalid reserve history");
        }
        if (legacy && r.full()) r.revival = Revival.DECLINED;
        if (!Collections.disjoint(r.tray, r.reserve) || r.cleared() % 3 != 0
                || (r.revival == Revival.DECLINED && !r.full())) throw new IOException("Invalid hand");
        return r;
    }
}
