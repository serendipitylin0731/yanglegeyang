package com.cloudmeadow.game.core;

import java.util.ArrayList;
import java.util.List;

/** Replay the construction order in the test APK, without a production hint API. */
public final class TestPath {
    private TestPath() {}
    public static List<Integer> route(Round round, int[] types, int previousPattern) {
        List<Integer> ids = new ArrayList<>();
        Round rebuilt = Deal.build(round.seed, types, round.pattern, ids);
        if (round.pattern == previousPattern || !java.util.Arrays.equals(round.faces, rebuilt.faces)) throw new AssertionError("Unexpected layout");
        return ids;
    }

    public static void changeCoveredFaces(Round round, Runnable render) {
        int[] original = round.faces.clone();
        try {
            for (int i = 0; i < round.total(); i++) if (round.present(i) && !round.exposed(i))
                round.faces[i] = (original[i] + 1) % Deal.KINDS;
            render.run();
        } finally {
            System.arraycopy(original, 0, round.faces, 0, original.length);
        }
    }
}
