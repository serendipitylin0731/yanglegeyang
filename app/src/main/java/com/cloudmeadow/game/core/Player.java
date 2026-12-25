package com.cloudmeadow.game.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.CRC32;

/** The entire player state, including an unclaimed reward, is committed as one record. */
public final class Player {
    private static final int LEGACY = 0x4d570002;
    private static final int SINGLE_OFFER = 0x4d570003;
    private static final int PATTERN_HISTORY = 0x4d570005;
    private static final int REVIVAL = 0x4d570006;
    private static final int DIFFICULTY = 0x4d570007;
    private static final int VERSION = DIFFICULTY;
    private final Random random;
    private int priorPattern = -1;
    private long unusedPatterns = Deal.ALL;
    private final List<Integer> members = new ArrayList<>();
    private int[] flock;
    private int[] pool;
    private final ArrayDeque<int[]> rewards = new ArrayDeque<>();
    private Round active;
    private int[] appearance;
    private int faceCount;
    public int buddy;
    public Deal.Difficulty difficulty = Deal.Difficulty.NORMAL;
    public boolean music = true, sound = true, haptics = true, reducedMotion;
    public boolean followNewest = true;

    public Player(int skins, int faces) {
        this(skins, faces, new Random());
    }

    Player(int skins, int faces, Random random) {
        if (skins < 3 || faces < Deal.KINDS) throw new IllegalArgumentException("Incomplete catalogue");
        this.random = random;
        flock = new int[skins];
        faceCount = faces;
        pool = TileSet.complete(new int[0]);
    }

    public void expand(int skinCount, int tileCount) {
        faceCount = Math.max(faceCount, tileCount);
        if (skinCount > flock.length) flock = Arrays.copyOf(flock, skinCount);
    }

    public int wins() { return members.size(); }
    public int member(int index) { return members.get(index); }
    public int owned(int skin) { return flock[skin]; }
    public int[] pool() { return pool.clone(); }
    public Round active() { return active; }
    public boolean pending() { return !rewards.isEmpty(); }
    public int unclaimed() { return rewards.size(); }
    public int candidate(int slot) { return rewards.getFirst()[slot]; }

    public boolean justWon() { return active != null && active.won(); }

    public boolean canContinue() {
        return active != null && !active.lost() && !active.won();
    }

    /** Keep unanswered revival prompts and unclaimed rewards across restarts. */
    public void leaveResult() {
        if (!canContinue()) active = null;
    }

    public void select(int[] types) {
        TileSet.validate(types);
        for (int id : types) if (id >= faceCount) throw new IllegalArgumentException("Unknown tile");
        pool = types.clone();
    }

    public void repairTiles(TileSet.Available selectable, TileSet.Available readable) {
        TileSet.repair(pool, selectable);
        if (active != null) active.repairFaces(readable);
    }

    /** A fresh round is distinct from resuming the existing one, even after a loss. */
    public boolean start() { return start(Deal.Piles.ROW); }

    public boolean start(Deal.Piles layout) {
        if (justWon()) return false;
        if (unusedPatterns == 0) unusedPatterns = Deal.ALL;
        int next = Deal.choose(random, unusedPatterns, priorPattern);
        active = Deal.build(random.nextLong(), pool, next, null, layout, difficulty);
        unusedPatterns &= ~(1L << next);
        priorPattern = active.pattern;
        return true;
    }

    public boolean pick(int tile) {
        if (!canContinue() || !active.pick(tile)) return false;
        if (active.won()) drawOffer();
        return true;
    }

    /** Different catalogue records can refer to identical artwork. Keep both collectible. */
    public void appearances(int[] groups) {
        if (groups.length != flock.length) throw new IllegalArgumentException("Skin count");
        int distinct = 0;
        for (int i = 0; i < groups.length; i++) {
            if (groups[i] < 0 || groups[i] > i || groups[groups[i]] != groups[i])
                throw new IllegalArgumentException("Invalid appearance");
            if (groups[i] == i) distinct++;
        }
        if (distinct < 3) throw new IllegalArgumentException("Three different skins needed");
        appearance = groups.clone();
    }

    private boolean sameImage(int a, int b) {
        return a == b || (appearance != null && a < appearance.length && b < appearance.length
                && appearance[a] == appearance[b]);
    }

    private void drawOffer() {
        int[] offer = new int[3];
        for (int i = 0; i < 3; i++) {
            int choice;
            boolean used;
            do {
                choice = random.nextInt(flock.length);
                used = false;
                for (int j = 0; j < i; j++) if (sameImage(choice, offer[j])) used = true;
            } while (used);
            offer[i] = choice;
        }
        rewards.addFirst(offer);
    }

    /** Claim exactly one of the three candidates shown for this win. */
    public int adopt(int slot) {
        if (!pending() || slot < 0 || slot >= 3) return -1;
        int id = rewards.removeFirst()[slot];
        flock[id]++;
        members.add(id);
        if (followNewest) buddy = id;
        if (justWon()) active = null;
        return id;
    }

    public byte[] encode() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(VERSION);
            out.writeBoolean(music);
            out.writeInt(buddy);
            out.writeByte(priorPattern);
            out.writeBoolean(sound);
            out.writeBoolean(haptics);
            out.writeBoolean(reducedMotion);
            out.writeBoolean(followNewest);
            out.writeInt(members.size());
            for (int id : members) out.writeInt(id);
            out.writeInt(pool.length);
            for (int type : pool) out.writeInt(type);
            out.writeInt(rewards.size());
            for (int[] offer : rewards) for (int id : offer) out.writeInt(id);
            out.writeByte(difficulty.ordinal());
            out.writeBoolean(active != null);
            if (active != null) {
                out.writeByte(active.difficulty.ordinal());
                active.write(out);
            }
            out.writeLong(unusedPatterns);
            CRC32 crc = new CRC32();
            crc.update(bytes.toByteArray());
            out.writeInt((int) crc.getValue());
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static Deal.Difficulty readDifficulty(DataInputStream in) throws IOException {
        int index = in.readUnsignedByte();
        Deal.Difficulty[] choices = Deal.Difficulty.values();
        if (index >= choices.length) throw new IOException("Invalid difficulty");
        return choices[index];
    }

    public static Player decode(byte[] bytes, int skinCount, int faceCount) throws IOException {
        if (bytes.length < 12) throw new IOException("Empty profile");
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, bytes.length - 4);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        int version = in.readInt();
        boolean legacy = version == LEGACY;
        boolean singleOffer = legacy || version == SINGLE_OFFER;
        if (version < LEGACY || version > VERSION)
            throw new IOException("Profile version");
        Player p = new Player(skinCount, faceCount);
        if (legacy) {
            if (in.readUnsignedByte() > 2) throw new IOException("Invalid legacy setting");
        } else p.music = in.readBoolean();
        p.buddy = in.readInt();
        p.priorPattern = in.readByte();
        if (p.buddy < 0 || p.buddy >= skinCount
                || p.priorPattern < -1 || p.priorPattern >= Deal.PATTERNS.length)
            throw new IOException("Profile values");
        p.sound = in.readBoolean();
        p.haptics = in.readBoolean();
        p.reducedMotion = in.readBoolean();
        p.followNewest = in.readBoolean();
        int n = in.readInt();
        if (n < 0 || n > in.available() / 4) throw new IOException("Flock size");
        for (int i = 0; i < n; i++) {
            int id = in.readInt();
            if (id < 0 || id >= skinCount) throw new IOException("Unknown skin");
            p.members.add(id);
            p.flock[id]++;
        }
        int m = in.readInt();
        if (m < 1 || m > faceCount || (!legacy && m != Deal.KINDS)) throw new IOException("Tile count");
        int[] selected = new int[m];
        for (int i = 0; i < m; i++) {
            int value = in.readInt();
            if (value < 0 || value >= faceCount || (legacy && i > 0 && value <= selected[i - 1]))
                throw new IOException("Tile list");
            selected[i] = value;
        }
        try { p.select(legacy ? TileSet.complete(selected) : selected); }
        catch (IllegalArgumentException invalid) { throw new IOException("Invalid tiles", invalid); }
        int count = singleOffer ? (in.readBoolean() ? 1 : 0) : in.readInt();
        if (count < 0 || count > in.available() / 12) throw new IOException("Reward count");
        for (int k = 0; k < count; k++) {
            int[] offer = new int[3];
            for (int i = 0; i < 3; i++) {
                int id = in.readInt();
                if (id < 0 || id >= skinCount) throw new IOException("Invalid reward");
                for (int j = 0; j < i; j++) if (offer[j] == id) throw new IOException("Duplicate reward");
                offer[i] = id;
            }
            p.rewards.addLast(offer);
        }
        if (version >= DIFFICULTY) p.difficulty = readDifficulty(in);
        if (in.readBoolean()) {
            // Version 1.0 put two obsolete progression fields before the board payload.
            if (legacy && (in.readInt() != p.wins() + 1 || in.readUnsignedByte() > 2))
                throw new IOException("Invalid legacy board");
            Deal.Difficulty current = version >= DIFFICULTY ? readDifficulty(in) : Deal.Difficulty.HARD;
            p.active = Round.read(in, faceCount, version < REVIVAL, current);
        }
        if (version >= PATTERN_HISTORY) {
            p.unusedPatterns = in.readLong();
            if ((p.unusedPatterns & ~Deal.ALL) != 0 || (p.priorPattern >= 0
                    && p.unusedPatterns != Deal.ALL && (p.unusedPatterns & (1L << p.priorPattern)) != 0))
                throw new IOException("Invalid pattern history");
        }
        if ((p.justWon() && !p.pending()) || (singleOffer && p.pending() != p.justWon())
                || in.readInt() != (int) crc.getValue() || in.available() != 0)
            throw new IOException("Incomplete profile");
        return p;
    }
}
