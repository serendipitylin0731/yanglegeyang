package com.cloudmeadow.game.core;

import java.util.ArrayList;
import java.util.List;

/** Replay the construction order in the test APK, without a production hint API. */
public final class TestPath {
    private TestPath() {}
    public static List<Integer> route(Round round, int[] types, int previousPattern) {
        List<Integer> ids = new ArrayList<>();
        Round rebuilt = Deal.build(round.seed, types, round.pattern, ids, Deal.Piles.ROW, round.difficulty);
        if (round.pattern == previousPattern || !java.util.Arrays.equals(round.faces, rebuilt.faces)) throw new AssertionError("Unexpected layout");
        return ids;
    }

    /** A tile and the two to four playable tiles that together cover its whole face. */
    public static int[] seam(Round round) {
        int[] best = null;
        for (int i = 0; i < round.total(); i++) {
            Round.Place lower = round.place(i);
            int n = round.covers(i);
            if (lower.pile != 0 || n < 2 || n > 4) continue;
            int[] ids = new int[n + 1];
            ids[0] = i;
            int area = 0, count = 0;
            for (int j = i + 1; j < round.total(); j++) {
                Round.Place upper = round.place(j);
                if (!round.exposed(j) || !upper.overlaps(lower)) continue;
                ids[++count] = j;
                area += (Round.UNIT - Math.abs(upper.x - lower.x))
                        * (Round.UNIT - Math.abs(upper.y - lower.y));
            }
            if (count == n && area == Round.UNIT * Round.UNIT) {
                best = ids;
                if (n == 2) break;
            }
        }
        if (best == null) throw new AssertionError("No seam");
        return best;
    }

    public static void withAlternateFace(Round round, int id, Runnable render) {
        int original = round.faces[id];
        try {
            round.faces[id] = original == 0 ? 12 : 0;
            render.run();
        } finally {
            round.faces[id] = original;
        }
    }

    /** Show a cross-section without consuming a pick, a prop or any outside
     * pile. Restore the exact board before the next frame or the next save. */
    public static void belowLayers(Round round, int layers, Runnable render) {
        boolean[] previous = round.onBoard.clone();
        int top = 0;
        for (int id = 0; id < round.total(); id++) {
            Round.Place pt = round.place(id);
            if (pt.pile == 0) top = Math.max(top, pt.layer);
        }
        try {
            for (int id = 0; id < round.total(); id++) {
                Round.Place pt = round.place(id);
                if (pt.pile == 0 && top - pt.layer < layers) round.onBoard[id] = false;
            }
            round.rebuild();
            render.run();
        } finally {
            System.arraycopy(previous, 0, round.onBoard, 0, previous.length);
            round.rebuild();
        }
    }
}
