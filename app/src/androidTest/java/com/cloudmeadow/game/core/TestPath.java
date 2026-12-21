package com.cloudmeadow.game.core;

import java.util.ArrayList;
import java.util.List;

/** Obtain the constructed route by replaying a test seed, without a production hint API. */
public final class TestPath {
    private TestPath() {}
    public static List<Integer> first(Round round, int[] types) {
        List<Integer> ids = new ArrayList<>();
        Round rebuilt = Deal.create(round.seed, round.level, round.mode, types, -1, ids);
        if (round.pattern != rebuilt.pattern) throw new AssertionError("Expected a fresh profile");
        return ids;
    }
}
