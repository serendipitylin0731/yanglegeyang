package com.cloudmeadow.game.core;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.zip.CRC32;

/** Write the 1.0 through 1.2 wire formats independently of the current save implementation. */
final class LegacyChecks {
    private LegacyChecks() {}

    private static byte[] example(boolean completed, int version) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        boolean levels = version == 2;
        out.writeInt(0x4d570000 | version);
        if (levels) out.writeByte(1); // Former difficulty setting
        else out.writeBoolean(false); // Muted music in 1.1
        out.writeInt(3);
        out.writeByte(1);
        out.writeBoolean(false);
        out.writeBoolean(true);
        out.writeBoolean(true);
        out.writeBoolean(false);
        out.writeInt(1); // One companion
        out.writeInt(3);
        out.writeInt(levels ? 2 : 15);
        out.writeInt(17);
        out.writeInt(119);
        if (!levels) for (int i = 12; i >= 0; i--) out.writeInt(i);
        if (version == 4) out.writeInt(1); // A deferred offer can coexist with an unfinished game
        else out.writeBoolean(completed);
        if (version == 4 || completed) {
            out.writeInt(2);
            out.writeInt(1);
            out.writeInt(4);
        }
        out.writeBoolean(true);
        if (levels) {
            out.writeInt(2); // Former progression number
            out.writeByte(1);
        }
        out.writeByte(1);
        out.writeLong(9302L);
        out.writeByte(Round.UNDO);
        out.writeShort(108);
        for (int i = 0; i < 108; i++) {
            out.writeShort(24 * (i % 6 - 3));
            out.writeShort(24 * (i / 6 % 3 - 1));
            out.writeByte(i / 18);
            out.writeByte(0);
            out.writeInt(i % 2 == 0 ? 17 : 119);
            out.writeBoolean(!completed && i < 106);
        }
        if (completed) {
            out.writeByte(0);
            out.writeByte(0);
            out.writeBoolean(false);
        } else {
            out.writeByte(1); out.writeShort(107); // Tray
            out.writeByte(1); out.writeShort(106); // Reserve
            out.writeBoolean(true);
            out.writeShort(107); // Last pick and previous tray/reserve
            out.writeByte(0);
            out.writeByte(1); out.writeShort(106);
        }
        CRC32 sum = new CRC32();
        sum.update(bytes.toByteArray());
        out.writeInt((int) sum.getValue());
        return bytes.toByteArray();
    }

    static void run() throws IOException {
        Player p = Player.decode(example(false, 2), 5, 128);
        if (!p.canContinue() || p.sound || !p.music || !p.reducedMotion || p.member(0) != 3
                || !Arrays.equals(p.pool(), new int[]{17,119,0,1,2,3,4,5,6,7,8,9,10,11,12}))
            throw new AssertionError("Invalid migrated profile");
        p = Player.decode(p.encode(), 5, 128);
        Round b = p.active();
        if (b.total() != 108 || b.remaining() != 106 || b.face(106) != 17 || b.face(107) != 119
                || b.slots.get(0) != 107 || b.parked.get(0) != 106 || b.available(Round.SHUFFLE)
                || b.available(Round.MOVE_OUT) || !b.use(Round.UNDO) || !b.exposed(107))
            throw new AssertionError("Old board or props changed");
        if (p.difficulty != Deal.Difficulty.NORMAL || !p.start() || p.active().total() != 180
                || p.active().difficulty != Deal.Difficulty.NORMAL || p.wins() != 1)
            throw new AssertionError("New rules not applied after migration");
        p = Player.decode(example(true, 2), 5, 128);
        if (!p.pending() || p.canContinue() || p.start() || p.candidate(0) != 2 || p.candidate(1) != 1
                || p.candidate(2) != 4 || p.adopt(2) != 4 || p.adopt(2) != -1 || p.wins() != 2)
            throw new AssertionError("Invalid migrated reward");
        for (boolean completed : new boolean[]{true, false}) {
            p = Player.decode(example(completed, 3), 5, 128);
            if (p.music || p.pending() != completed || p.canContinue() == completed || p.wins() != 1
                    || !Arrays.equals(p.pool(), new int[]{17,119,12,11,10,9,8,7,6,5,4,3,2,1,0}))
                throw new AssertionError("Invalid migration from 1.1");
            p.leaveResult();
            p = Player.decode(p.encode(), 5, 128);
            if (completed && (p.active() != null || !p.start() || p.adopt(0) != 2 || !p.canContinue()))
                throw new AssertionError("Migrated deferred reward replaced a new game");
        }
        p = Player.decode(example(false, 4), 5, 128);
        p = Player.decode(p.encode(), 5, 128);
        if (!p.canContinue() || p.music || p.active().remaining() != 106 || p.unclaimed() != 1
                || p.adopt(0) != 2 || !p.active().use(Round.UNDO) || p.active().parked.get(0) != 106
                || !p.start() || p.active().pattern == 1 || p.wins() != 2)
            throw new AssertionError("1.2 active game, pattern history or deferred offer changed");
        System.out.println("1.0, 1.1 and 1.2 saved rounds, order, music, undo, flock and rewards migrated.");
    }
}
