package com.cloudmeadow.game.core;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;

/** Run with tools/test.sh. No Android runtime or network dependency. */
public final class GameChecks {
    private static final int[] ALL = ids(128);
    private static final Random RANDOM = new Random(20261221);
    private static int matchedInLastSlot;

    private static int[] ids(int n) {
        int[] result = new int[n];
        for (int i = 0; i < n; i++) result[i] = i;
        return result;
    }
    private static void check(boolean value, String detail) {
        if (!value) throw new AssertionError(detail);
    }

    private static void geometry(Round r) {
        int open = 0;
        for (int i = 0; i < r.total(); i++) if (r.present(i)) {
            Round.Place p = r.place(i);
            int higher = 0;
            for (int j = 0; j < r.total(); j++) if (r.present(j) && j != i) {
                Round.Place q = r.place(j);
                if (Math.abs(p.x - q.x) < 23 && Math.abs(p.y - q.y) < 23) {
                    check(p.pile == q.pile, "independent piles overlap");
                    check(p.layer != q.layer, "same layer overlap");
                    if (q.layer > p.layer) {
                        check(j > i, "bad paint order");
                        higher++;
                    }
                }
            }
            check(higher == r.covers(i), "cover count");
            if (higher == 0) open++;
            else check(!r.pick(i), "tap passed through an upper tile");
        }
        check(r.remaining() == 0 || open > 0, "no available card");
    }

    private static void proveDeals(int trials) {
        int prev = -1, moves = 0;
        Set<Integer> silhouettes = new HashSet<>();
        int[] openSum = new int[3], count = new int[3], peak = new int[3];
        for (int i = 0; i < trials; i++) {
            int mode = i % 3, level = 1 + i / 3 % 7;
            int[] pool = i % 5 == 0 ? ids(1 + i % 22) : ALL;
            List<Integer> path = new ArrayList<>();
            Round b = Deal.create(RANDOM.nextLong(), level, mode, pool, prev, path);
            check(prev != b.pattern, "repeated pattern");
            prev = b.pattern;
            silhouettes.add(prev);
            check(b.total() == Deal.tiles(mode, level), "size");
            int[] totals = new int[pool.length];
            int kinds = 0;
            for (int id = 0; id < b.total(); id++) {
                totals[b.face(id)]++;
                if (b.exposed(id)) openSum[mode]++;
            }
            for (int n : totals) {
                check(n % 3 == 0, "unbalanced card counts");
                if (n > 0) kinds++;
            }
            check(kinds == Math.min(pool.length, Deal.kinds(mode, level)), "chosen pool");
            count[mode]++;
            geometry(b);
            for (int id : path) {
                int before = b.slots.size();
                check(b.exposed(id) && b.pick(id), "inaccessible witness move");
                check(!b.pick(id), "duplicate pick");
                check(!b.full(), "witness overflows tray");
                if (before == 6 && b.slots.size() == 4) matchedInLastSlot++;
                peak[mode] = Math.max(peak[mode], b.slots.size());
                moves++;
            }
            check(b.won() && b.slots.isEmpty() && b.parked.isEmpty() && b.remaining() == 0, "not solved");
        }
        check(matchedInLastSlot > 0, "did not exercise 7th-slot resolution");
        check(silhouettes.size() == Deal.PATTERNS.length, "pattern diversity");
        System.out.println("Solved " + trials + " dealt games without props, " + moves + " moves. "
                + matchedInLastSlot + " last-slot clears. Peak tray " + Arrays.toString(peak));
        for (int i = 0; i < 3; i++)
            System.out.println(Deal.MODES[i] + " average open cards " + (openSum[i] * 10 / count[i]) / 10.0);
    }

    private static Player restore(Player p, int skins) throws IOException {
        byte[] bytes = p.encode();
        Player copy = Player.decode(bytes, skins, 128);
        check(Arrays.equals(bytes, copy.encode()), "save not lossless");
        return copy;
    }

    private static int pickOpen(Round b, boolean preferUnique) {
        List<Integer> choices = new ArrayList<>();
        for (int i = 0; i < b.total(); i++) if (b.exposed(i)) {
            boolean present = false;
            for (int j : b.slots) if (b.face(i) == b.face(j)) present = true;
            if (!present || !preferUnique) choices.add(i);
        }
        if (choices.isEmpty()) return preferUnique ? pickOpen(b, false) : -1;
        return choices.get(RANDOM.nextInt(choices.size()));
    }

    private static TreeMap<Integer,Integer> boardCounts(Round b) {
        TreeMap<Integer,Integer> counts = new TreeMap<>();
        for (int i = 0; i < b.total(); i++) if (b.present(i)) {
            int key = b.face(i);
            counts.put(key, counts.getOrDefault(key, 0) + 1);
        }
        return counts;
    }

    private static void checkTools() throws IOException {
        int failures = 0, undos = 0, shelfUndos = 0, swaps = 0;
        for (int i = 0; i < 400; i++) {
            Player p = new Player(18, 128, RANDOM);
            p.select(ALL);
            p.mode = i % 3;
            p.start();
            Round b = p.active();
            check(!b.use(Round.UNDO) && !b.use(Round.MOVE_OUT), "wasted prop");
            while (!b.full() && b.remaining() > 0 && b.slots.size() < (i % 3 == 0 ? 4 : 7)) {
                check(p.pick(pickOpen(b, true)), "random pick");
            }
            if (b.full()) {
                failures++;
                check(!b.pick(pickOpen(b, false)), "full tray accepted another pick");
                check(!b.usable(Round.SHUFFLE), "shuffle cannot rescue full hand");
            }
            p = restore(p, 18);
            b = p.active();
            if (i % 2 == 0) {
                int id = b.lastPick();
                check(b.use(Round.UNDO) && b.exposed(id) && !b.full(), "undo pick");
                check(!b.use(Round.UNDO), "double undo");
                undos++;
            }
            List<Integer> tray = new ArrayList<>(b.slots);
            int out = Math.min(3, tray.size());
            check(b.use(Round.MOVE_OUT) && !b.use(Round.MOVE_OUT), "park once");
            check(b.parked.equals(tray.subList(0, out)), "park wrong slots");
            check(!b.usable(Round.UNDO), "stale undo");
            if (i % 2 != 0) {
                int item = b.parked.get(1);
                check(p.pick(item) && !b.parked.contains(item), "take from reserve");
                p = restore(p, 18);
                b = p.active();
                check(b.use(Round.UNDO) && b.parked.get(1) == item && !b.present(item), "undo reserve");
                shelfUndos++;
            }
            int[] original = b.faces.clone();
            List<Integer> held = new ArrayList<>(b.slots), parked = new ArrayList<>(b.parked);
            TreeMap<Integer,Integer> before = boardCounts(b);
            if (before.size() > 1) {
                check(b.use(Round.SHUFFLE) && !b.use(Round.SHUFFLE), "shuffle once");
                check(before.equals(boardCounts(b)), "shuffle changed counts");
                check(!Arrays.equals(original, b.faces), "shuffle did nothing");
                for (int j = 0; j < b.total(); j++) if (!b.present(j)) check(b.face(j) == original[j], "shuffled slot");
                check(held.equals(b.slots) && parked.equals(b.parked), "parked moved");
                swaps++;
            }
            geometry(b);
            p = restore(p, 18);
            check(p.start(), "restart");
            for (int t = 1; t < 8; t *= 2) check(p.active().available(t), "tool did not refill");
        }
        System.out.println("Full tray " + failures + ", undo " + undos + ", reserve undo " + shelfUndos + ", shuffle " + swaps);
    }

    private static void checkRewards() throws IOException {
        Player p = new Player(3, 128, RANDOM);
        p.select(new int[]{119});
        p.mode = 0;
        int[] expected = new int[37];
        List<Integer> order = new ArrayList<>();
        for (int win = 1; win <= 150; win++) {
            if (win == 4) p.expand(expected.length);
            int all = win < 4 ? 3 : expected.length;
            int[] groups = ids(all);
            if (all > 3) for (int i = 3; i < all; i++) groups[i] = i % 3;
            p.appearances(groups);
            p.start();
            Round b = p.active();
            check(b.level == win, "progress");
            int first = pickOpen(b, false);
            check(b.face(first) == 119, "ignored selected face");
            p.pick(first);
            p.pick(pickOpen(b, false));
            int third = pickOpen(b, false);
            check(p.pick(third) && b.slots.isEmpty(), "triple");
            check(b.use(Round.UNDO) && b.slots.size() == 2 && b.exposed(third), "undo match");
            if (win % 4 == 0) check(b.use(Round.MOVE_OUT), "small hand reserve");
            check(!b.use(Round.SHUFFLE), "one-kind shuffle");
            while (b.remaining() > 0) check(p.pick(pickOpen(b, false)), "win route");
            if (!b.parked.isEmpty()) check(!p.pending(), "premature win");
            while (!b.parked.isEmpty()) check(p.pick(b.parked.get(0)), "play parked cards");
            check(b.won() && p.pending() && !p.start(), "lost pending reward");
            int[] choices = {p.candidate(0),p.candidate(1),p.candidate(2)};
            check(choices[0] != choices[1] && choices[0] != choices[2] && choices[1] != choices[2], "duplicate option");
            Set<Integer> visible = new HashSet<>();
            for (int id : choices) visible.add(groups[id]);
            check(visible.size() == 3, "visually duplicate options");
            p = restore(p, all);
            for (int i = 0; i < 3; i++) check(p.candidate(i) == choices[i], "reward rerolled");
            int slot = win % 3;
            expected[choices[slot]]++;
            order.add(choices[slot]);
            check(p.adopt(slot) == choices[slot], "wrong sheep");
            check(p.adopt((slot + 1) % 3) == -1 && p.wins() == win && !p.pending(), "double reward");
            p = restore(p, all);
            for (int i = 0; i < all; i++) check(p.owned(i) == expected[i], "flock save");
            for (int i = 0; i < win; i++) check(p.member(i) == order.get(i), "flock order");
        }
        byte[] data = p.encode();
        data[data.length - 1] ^= 1;
        try {
            Player.decode(data, 37, 128);
            throw new AssertionError("accepted damaged save");
        } catch (IOException expectedException) { /* expected */ }
        System.out.println("150 consecutive adoptions with relaunches and an expanded skin library.");
    }

    public static void main(String[] args) throws Exception {
        proveDeals(args.length == 0 ? 3000 : Integer.parseInt(args[0]));
        checkTools();
        checkRewards();
        System.out.println("OK");
    }
}
