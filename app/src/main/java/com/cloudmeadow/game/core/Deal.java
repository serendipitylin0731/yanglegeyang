package com.cloudmeadow.game.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/** Procedural layouts, plus construction of one legal route through every fresh board. */
public final class Deal {
    public static final String[] PATTERNS = Layouts.names();
    static final long ALL = (1L << PATTERNS.length) - 1;
    public static final int KINDS = 15;
    public static final int COPIES = 18;
    public static final int TOTAL = KINDS * COPIES;

    public enum Piles { SIDES, ROW, SPLIT }

    // Ordinals are persisted. The hand limit only constrains the constructed
    // solution, never the seven slots available to the player.
    public enum Difficulty {
        EASY("简单", 9, 2), NORMAL("普通", 12, 4), HARD("困难", COPIES, Round.CAPACITY - 1);

        public final String label;
        public final int copies, total;
        final int handLimit;

        Difficulty(String label, int copies, int handLimit) {
            this.label = label;
            this.copies = copies;
            this.total = KINDS * copies;
            this.handLimit = handLimit;
        }
    }

    private Deal() {}

    public static Round create(long seed, int[] tiles, int previousPattern) {
        return create(seed, tiles, previousPattern, null);
    }

    /** Pick uniformly from the unused motifs. A new cycle also skips the last
     * motif of the previous cycle on its first draw. */
    static int choose(Random random, long unused, int previousPattern) {
        if (previousPattern < -1 || previousPattern >= PATTERNS.length)
            throw new IllegalArgumentException("Unknown previous pattern");
        long choices = unused;
        if (previousPattern >= 0) choices &= ~(1L << previousPattern);
        int skip = random.nextInt(Long.bitCount(choices));
        while (skip-- > 0) choices &= choices - 1;
        return Long.numberOfTrailingZeros(choices);
    }

    static Round create(long seed, int[] tiles, int previousPattern, List<Integer> witness) {
        return build(seed, tiles, choose(new Random(seed), ALL, previousPattern), witness);
    }

    // A seed and motif suffice to replay the construction in tests. The removal
    // order itself is never stored in a profile or consulted during play.
    static Round build(long seed, int[] tiles, int pattern, List<Integer> witness) {
        return build(seed, tiles, pattern, witness, Piles.ROW);
    }

    static Round build(long seed, int[] tiles, int pattern, List<Integer> witness, Piles layout) {
        return build(seed, tiles, pattern, witness, layout, Difficulty.HARD);
    }

    static Round build(long seed, int[] tiles, int pattern, List<Integer> witness, Piles layout,
                       Difficulty difficulty) {
        TileSet.validate(tiles);
        Random random = new Random(seed);
        Round board = new Round(Layouts.build(random, pattern, layout, difficulty), pattern, seed, difficulty);
        int[] order = removalOrder(board, random);
        // Easy uses all 15 chosen faces, five at a time along the route.
        // This keeps late matches close without changing tiles during play.
        List<Integer> types = new ArrayList<>(KINDS);
        for (int type : tiles) types.add(type);
        if (difficulty == Difficulty.EASY) Collections.shuffle(types, random);
        int width = difficulty == Difficulty.EASY ? 5 : KINDS;
        List<Integer> sequence = new ArrayList<>(difficulty.total);
        for (int from = 0; from < KINDS; from += width) {
            List<Integer> groups = new ArrayList<>();
            for (int i = from; i < from + width; i++)
                for (int n = 0; n < difficulty.copies / 3; n++) groups.add(types.get(i));
            sequence.addAll(weave(groups, difficulty.handLimit, random));
        }
        for (int i = 0; i < difficulty.total; i++) {
            board.faces[order[i]] = sequence.get(i);
            if (witness != null) witness.add(order[i]);
        }
        return board;
    }

    /** Traverse in legal pick order. Only hard prioritizes newly revealed tiles. */
    private static int[] removalOrder(Round b, Random rnd) {
        int[] cover = b.blockers.clone();
        ArrayList<Integer> open = new ArrayList<>();
        for (int i = 0; i < b.total(); i++) if (b.exposed(i)) open.add(i);
        int[] order = new int[b.remaining()];
        int recent = 0, wave = 0;
        for (int k = 0; k < order.length; k++) {
            int chosen;
            if (b.difficulty == Difficulty.HARD) {
                // Keep the original draw sequence, including its random calls.
                boolean follow = recent > 0 && rnd.nextInt(100) < 70;
                chosen = follow ? open.size() - 1 - rnd.nextInt(recent) : rnd.nextInt(open.size());
            } else {
                // Finish an exposed set before dealing into the next one.
                if (wave == 0) wave = open.size();
                chosen = rnd.nextInt(wave--);
            }
            int id = open.remove(chosen);
            order[k] = id;
            recent = 0;
            for (int lower : b.below[id]) {
                if (--cover[lower] == 0 && b.present(lower)) {
                    open.add(lower);
                    recent++;
                }
            }
        }
        return order;
    }

    /** Interleave groups without ever using a losing seventh slot on this route. */
    private static List<Integer> weave(List<Integer> groups, int limit, Random rnd) {
        List<Integer> out = new ArrayList<>(groups.size() * 3);
        Collections.shuffle(groups, rnd);
        List<Integer> single = new ArrayList<>(), pair = new ArrayList<>();
        while (!groups.isEmpty() || !single.isEmpty() || !pair.isEmpty()) {
            int held = single.size() + 2 * pair.size();
            boolean needPair = held >= limit - 1 && pair.isEmpty();
            if (!pair.isEmpty() && (held >= limit || rnd.nextInt(100) < 30)) {
                out.add(pair.remove(rnd.nextInt(pair.size())));
            } else if (!single.isEmpty() && (needPair || groups.isEmpty() || rnd.nextInt(100) < 43)) {
                int type = single.remove(rnd.nextInt(single.size()));
                pair.add(type);
                out.add(type);
            } else if (!groups.isEmpty()) {
                int type = groups.remove(groups.size() - 1);
                single.add(type);
                out.add(type);
            } else {
                out.add(pair.remove(rnd.nextInt(pair.size())));
            }
        }
        // If two unfinished groups use the same type, the real hand only gets smaller.
        return out;
    }

    /** Reassign only the artwork on occupied board slots. Prefer an early
     * way to finish existing pairs in the tray. */
    static void shuffle(Round b, Random rnd) {
        int[] order = removalOrder(b, rnd);
        Map<Integer, Integer> stock = new LinkedHashMap<>();
        for (int id : order) {
            Integer n = stock.get(b.face(id));
            stock.put(b.face(id), n == null ? 1 : n + 1);
        }
        List<Integer> sequence = new ArrayList<>(), groups = new ArrayList<>();
        for (int held = 2; held >= 1; held--) {
            for (int id : b.slots) {
                int type = b.face(id), copies = 0;
                for (int j : b.slots) if (b.face(j) == type) copies++;
                if (copies != held || !stock.containsKey(type) || sequence.contains(type)) continue;
                int n = Math.min(3 - held, stock.get(type));
                for (int k = 0; k < n; k++) sequence.add(type);
                stock.put(type, stock.get(type) - n);
            }
        }
        // Non-multiples of three have partners in the reserve.
        for (Map.Entry<Integer, Integer> e : stock.entrySet()) {
            int n = e.getValue();
            for (int i = 0; i < n % 3; i++) sequence.add(e.getKey());
            for (int i = 0; i < n / 3; i++) groups.add(e.getKey());
        }
        sequence.addAll(weave(groups, Math.min(5, b.difficulty.handLimit), rnd));
        boolean different = false;
        for (int i = 0; i < order.length; i++) {
            if (b.faces[order[i]] != sequence.get(i)) different = true;
            b.faces[order[i]] = sequence.get(i);
        }
        if (!different && stock.size() > 1) {
            int j = order.length - 1;
            while (b.faces[order[j]] == b.faces[order[0]]) j--;
            int tmp = b.faces[order[0]];
            b.faces[order[0]] = b.faces[order[j]];
            b.faces[order[j]] = tmp;
        }
    }
}
