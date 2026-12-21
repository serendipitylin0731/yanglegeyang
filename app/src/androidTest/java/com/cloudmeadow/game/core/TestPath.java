package com.cloudmeadow.game.core;

import java.util.ArrayList;
import java.util.List;

/** Replay the construction order in the test APK, without a production hint API. */
public final class TestPath {
    private TestPath() {}
    public static List<Integer> route(Round round, int[] types, int previousPattern) {
        List<Integer> ids = new ArrayList<>();
        Round rebuilt = Deal.create(round.seed, types, previousPattern, ids);
        if (round.pattern != rebuilt.pattern) throw new AssertionError("Unexpected layout");
        return ids;
    }
}
