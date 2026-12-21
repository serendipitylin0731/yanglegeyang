package com.cloudmeadow.game.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.zip.CRC32;

/** The entire player state, including an unclaimed reward, is committed as one record. */
public final class Player {
    private static final int VERSION = 0x4d570002;
    private final Random random;
    private int priorPattern = -1;
    private final List<Integer> members = new ArrayList<>();
    private int[] flock;
    private int[] pool;
    private int[] offer;
    private Round active;
    private int[] appearance;
    public int mode = 1;
    public int buddy;
    public boolean sound = true, haptics = true, reducedMotion;
    public boolean followNewest = true;

    public Player(int skins, int faces) {
        this(skins, faces, new Random());
    }

    Player(int skins, int faces, Random random) {
        if (skins < 3 || faces < 1) throw new IllegalArgumentException("Incomplete catalogue");
        this.random = random;
        flock = new int[skins];
        pool = new int[Math.min(16, faces)];
        for (int i = 0; i < pool.length; i++) pool[i] = i;
    }

    public void expand(int skinCount) {
        if (skinCount > flock.length) flock = Arrays.copyOf(flock, skinCount);
    }

    public int wins() { return members.size(); }
    public int member(int index) { return members.get(index); }
    public int level() { return wins() + 1; }
    public int owned(int skin) { return flock[skin]; }
    public int[] pool() { return pool.clone(); }
    public Round active() { return active; }
    public boolean pending() { return offer != null; }
    public int candidate(int slot) { return offer[slot]; }

    public void select(int[] types) {
        int[] copy = types.clone();
        if (copy.length == 0) throw new IllegalArgumentException("Choose at least one tile");
        Arrays.sort(copy);
        for (int i = 0; i < copy.length; i++)
            if (copy[i] < 0 || (i > 0 && copy[i] == copy[i - 1]))
                throw new IllegalArgumentException("Invalid tile list");
        pool = copy;
    }

    /** A fresh round is distinct from resuming the existing one, even after a loss. */
    public boolean start() {
        if (pending()) return false;
        active = Deal.create(random.nextLong(), level(), mode, pool, priorPattern);
        priorPattern = active.pattern;
        return true;
    }

    public boolean pick(int tile) {
        if (pending() || active == null || !active.pick(tile)) return false;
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
        offer = new int[3];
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
    }

    /** Idempotent across repeated taps. No game can be started until this is resolved. */
    public int adopt(int slot) {
        if (offer == null || slot < 0 || slot >= 3) return -1;
        int id = offer[slot];
        flock[id]++;
        members.add(id);
        if (followNewest) buddy = id;
        offer = null;
        active = null;
        return id;
    }

    public byte[] encode() {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(VERSION);
            out.writeByte(mode);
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
            out.writeBoolean(offer != null);
            if (offer != null) for (int id : offer) out.writeInt(id);
            out.writeBoolean(active != null);
            if (active != null) active.write(out);
            CRC32 crc = new CRC32();
            crc.update(bytes.toByteArray());
            out.writeInt((int) crc.getValue());
            return bytes.toByteArray();
        } catch (IOException impossible) {
            throw new AssertionError(impossible);
        }
    }

    public static Player decode(byte[] bytes, int skinCount, int faceCount) throws IOException {
        if (bytes.length < 12) throw new IOException("Empty profile");
        CRC32 crc = new CRC32();
        crc.update(bytes, 0, bytes.length - 4);
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(bytes));
        if (in.readInt() != VERSION) throw new IOException("Profile version");
        Player p = new Player(skinCount, faceCount);
        p.mode = in.readUnsignedByte();
        p.buddy = in.readInt();
        p.priorPattern = in.readByte();
        if (p.mode > 2 || p.buddy < 0 || p.buddy >= skinCount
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
        if (m < 1 || m > faceCount) throw new IOException("Tile count");
        p.pool = new int[m];
        for (int i = 0; i < m; i++) {
            int value = in.readInt();
            if (value < 0 || value >= faceCount || (i > 0 && value <= p.pool[i - 1]))
                throw new IOException("Tile list");
            p.pool[i] = value;
        }
        if (in.readBoolean()) {
            p.offer = new int[3];
            for (int i = 0; i < 3; i++) {
                int id = in.readInt();
                if (id < 0 || id >= skinCount) throw new IOException("Invalid reward");
                for (int j = 0; j < i; j++) if (p.offer[j] == id) throw new IOException("Duplicate reward");
                p.offer[i] = id;
            }
        }
        if (in.readBoolean()) p.active = Round.read(in, faceCount);
        if (p.pending() != (p.active != null && p.active.won())
                || (p.active != null && p.active.level != p.level())
                || in.readInt() != (int) crc.getValue() || in.available() != 0)
            throw new IOException("Incomplete profile");
        return p;
    }
}
