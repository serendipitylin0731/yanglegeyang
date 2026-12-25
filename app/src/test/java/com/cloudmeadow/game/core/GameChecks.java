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
    private static final int[] FIRST = ids(Deal.KINDS);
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
                int overlapX = Round.UNIT - Math.abs(p.x - q.x);
                int overlapY = Round.UNIT - Math.abs(p.y - q.y);
                if (overlapX > 0 && overlapY > 0) {
                    check(p.pile == q.pile, "independent piles overlap");
                    check(p.layer != q.layer, "same layer overlap");
                    if (Math.abs(p.layer - q.layer) == 1)
                        check(p.x != q.x || p.y != q.y, "adjacent layers coincide");
                    if (p.pile == 0) {
                        int tick = Round.UNIT / 8;
                        check(overlapX % tick == 0 && overlapY % tick == 0, "not on grid");
                    }
                    if (q.layer > p.layer) {
                        check(j > i, "bad paint order");
                        // A coincident upper card must itself pin an offset card in
                        // between. It cannot become the direct cover in later play.
                        if (higher == 0) check(p.x != q.x || p.y != q.y, "direct stack through a gap");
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

    private static int overlap(Round.Place a, Round.Place b) {
        int w = Math.max(0, Round.UNIT - Math.abs(a.x - b.x));
        int h = Math.max(0, Round.UNIT - Math.abs(a.y - b.y));
        return w * h;
    }

    // One bit per depth band on an eighth-tile lattice. Count each point
    // occupied by the remaining main field just once, even under a tall stack.
    private static int[] checkOutline(Round board, int size, int depth) {
        final int step = Round.UNIT / 8;
        int left = Integer.MAX_VALUE, top = left, right = Integer.MIN_VALUE, bottom = right;
        for (int id = 0; id < size; id++) {
            Round.Place p = board.place(id);
            left = Math.min(left, p.x);
            right = Math.max(right, p.x);
            top = Math.min(top, p.y);
            bottom = Math.max(bottom, p.y);
        }
        int width = (right - left) / step + 8, height = (bottom - top) / step + 8;
        check(width >= 48 && height >= 48, "narrow opening");
        int[] field = new int[width * height];
        for (int id = 0; id < size; id++) {
            Round.Place p = board.place(id);
            int level = depth - 1 - p.layer;
            int grid = level < 4 ? Round.UNIT / 2 : step;
            check((p.x - left) % grid == 0 && (p.y - top) % grid == 0, "off-grid position");
            int start = (p.y - top) / step * width + (p.x - left) / step;
            int band = 1 << Math.min(4, level);
            for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++)
                field[start + y * width + x] |= band;
        }
        int[] area = new int[4];
        for (int i = 0; i < field.length; i++) {
            int bands = field[i];
            int x = i % width, y = i / width;
            if (x >= 8 && x < width - 8 && y >= 8 && y < height - 8)
                check((bands & 3) != 0, "empty space inside opening");
            check(bands == 0 || (bands & 3) != 0, "lower layers extend past opening");
            check((bands & 16) == 0 || (bands & 4) != 0, "deep stack outgrows third layer");
            for (int d = 0; d < area.length; d++) if ((bands >> d) != 0) area[d]++;
        }
        check(area[0] * 100 >= 87 * field.length, "sparse opening");
        check(area[0] > area[1] && area[1] > area[2] && area[2] > area[3], "no taper");
        check(area[1] * 100 <= area[0] * 76, "second layer too broad");
        check(area[2] * 100 <= area[0] * 53, "third layer too broad");
        check(area[3] * 100 <= area[0] * 40, "core too broad");
        return area;
    }

    private static void proveDeals(int trials) {
        int prev = -1, moves = 0;
        long unused = Deal.ALL;
        int openSum = 0, peak = 0;
        long returns = 0, deep = 0, secondArea = 0, secondCapacity = 0;
        int exposedEdges = 0, fourWay = 0;
        double[] proportions = new double[4];
        long depthSum = 0, contact = 0, contactCapacity = 0;
        int faceSize = Round.UNIT * Round.UNIT;
        int[] countByFans = new int[5];
        int minDepth = 1000, maxDepth = 0;
        for (int i = 0; i < trials; i++) {
            int[] pool = ids(Deal.KINDS);
            // Cross-theme choices, including the last tile in the library.
            for (int j = 0; j < pool.length; j++) pool[j] = (i + 49 * j) % 736;
            List<Integer> path = new ArrayList<>();
            if (unused == 0) unused = Deal.ALL;
            int pattern = Deal.choose(RANDOM, unused, prev);
            unused &= ~(1L << pattern);
            Deal.Piles layout = Deal.Piles.values()[i % 3];
            Round b = Deal.build(RANDOM.nextLong(), pool, pattern, path, layout);
            check(prev != b.pattern, "repeated pattern");
            prev = b.pattern;
            check(b.total() == 270 && path.size() == 270, "size");
            int[] totals = new int[736], piles = new int[5];
            int kinds = 0, depth = 0, coreOpen = 0, piledOpen = 0;
            for (int id = 0; id < b.total(); id++) {
                totals[b.face(id)]++;
                Round.Place place = b.place(id);
                piles[place.pile]++;
                check(Math.abs(place.x) <= (layout == Deal.Piles.SIDES ? 100 : 72)
                        && Math.abs(place.y) <= (layout == Deal.Piles.SIDES ? 72 : 101), "outside board bounds");
                if (place.pile == 0) {
                    if (b.exposed(id)) coreOpen++;
                    depth = Math.max(depth, place.layer + 1);
                } else if (b.exposed(id)) piledOpen++;
                else check(overlap(place, b.place(id + 1)) * 12 >= faceSize * 11, "fan too spread out");
                if (b.exposed(id)) openSum++;
            }
            for (int n : totals) {
                check(n % 3 == 0, "unbalanced card counts");
                if (n > 0) kinds++;
            }
            check(kinds == 15, "wrong number of faces");
            for (int face : pool) check(totals[face] == 18, "wrong copy count");
            check(coreOpen >= 40 && coreOpen <= 47, "surface size");
            check(depth >= 18 && depth <= 30, "depth");
            depthSum += depth;
            int[] occupied = checkOutline(b, piles[0], depth);
            proportions[0] += occupied[0] / 64.0;
            for (int d = 1; d < 4; d++) proportions[d] += (double) occupied[d] / occupied[0];
            int seams = 0, edges = 0, back = 0;
            long overlapSum = 0;
            int firstTop = piles[0] - coreOpen;
            int firstSecond = firstTop;
            while (firstSecond > 0 && b.place(firstSecond - 1).layer == depth - 2) firstSecond--;
            for (int id = 0; id < firstTop; id++) {
                Round.Place place = b.place(id);
                int covered = 0;
                // Tiles within a layer are disjoint. Sum only the intersections
                // from the next layer up, even when higher layers also overlap.
                for (int j = id + 1; j < piles[0]; j++) {
                    Round.Place q = b.place(j);
                    int gap = q.layer - place.layer;
                    if (gap > 2) break;
                    if (gap == 1) covered += overlap(place, q);
                    if (gap == 2 && q.x == place.x && q.y == place.y) back++;
                }
                check(covered * 2 >= faceSize && covered <= faceSize, "too little overlap with adjacent layer");
                if (place.layer < depth - 4)
                    check(covered * 4 >= 3 * faceSize, "loose deep stack");
                overlapSum += covered;
                if (id < firstSecond) {
                    deep++;
                    continue;
                }
                int covers = b.covers(id);
                check(covers >= 1 && covers <= 4, "uncovered or overloaded second layer");
                if (covers > 1 && covered == faceSize) seams++;
                if (covered < faceSize) edges++;
                if (covers == 4) fourWay++;
                secondArea += covered;
                secondCapacity += faceSize;
            }
            check(overlapSum * 100 >= 84L * firstTop * faceSize, "loose main field");
            contact += overlapSum;
            contactCapacity += (long) firstTop * faceSize;
            check(seams > 0, "no fully supported seam");
            check(edges >= 4, "no visible steps at opening");
            check(back > 0, "no return to a position after an intervening layer");
            exposedEdges += edges;
            returns += back;
            check(piledOpen >= 2 && piledOpen <= 4, "fan count");
            for (int f = 1; f < piles.length; f++)
                check(f <= piledOpen ? piles[f] >= 6 : piles[f] == 0, "missing fan");
            countByFans[piledOpen]++;
            minDepth = Math.min(depth, minDepth);
            maxDepth = Math.max(depth, maxDepth);
            geometry(b);
            for (int id : path) {
                int before = b.slots.size();
                check(b.exposed(id) && b.pick(id), "inaccessible witness move");
                check(!b.pick(id), "duplicate pick");
                check(!b.full(), "witness overflows tray");
                if (before == 6 && b.slots.size() == 4) matchedInLastSlot++;
                peak = Math.max(peak, b.slots.size());
                moves++;
            }
            check(b.won() && b.slots.isEmpty() && b.parked.isEmpty() && b.remaining() == 0, "not solved");
        }
        check(matchedInLastSlot > 0, "did not exercise 7th-slot resolution");
        check(countByFans[2] > 0 && countByFans[3] > 0 && countByFans[4] > 0, "missing fan arrangement");
        System.out.println("Solved " + trials + " dealt games without props, " + moves + " moves. "
                + matchedInLastSlot + " last-slot clears. Peak tray " + peak);
        check(fourWay > 0, "missing four-way crossing");
        System.out.printf(java.util.Locale.ROOT,
                "Average open cards %.1f, opening %.2f square tiles, left after removing 1/2/3 layers %.1f%% / %.1f%% / %.1f%%.%n",
                (double) openSum / trials, proportions[0] / trials, 100 * proportions[1] / trials,
                100 * proportions[2] / trials, 100 * proportions[3] / trials);
        System.out.printf(java.util.Locale.ROOT, "Mean depth %.2f, adjacent coverage %.2f%%, four-way crossings %d.%n",
                (double) depthSum / trials, 100.0 * contact / contactCapacity, fourWay);
        System.out.println("Main depth " + minDepth + ".." + maxDepth + ", second layer covered "
                + (1000L * secondArea / secondCapacity / 10.0) + "%, average partial faces "
                + (exposedEdges * 10 / trials) / 10.0 + ", return after one intervening layer "
                + (1000L * returns / deep / 10.0) + "%, by fan count " + Arrays.toString(countByFans));
    }

    private static Player restore(Player p, int skins) throws IOException {
        byte[] bytes = p.encode();
        Player copy = Player.decode(bytes, skins, 128);
        check(Arrays.equals(bytes, copy.encode()), "save not lossless");
        return copy;
    }

    private static void checkDifficulties() throws IOException {
        Player p = new Player(5, 128, new Random(1702));
        check(p.difficulty == Deal.Difficulty.NORMAL, "new games should default to normal");
        int[] sizes = {135, 180, 270};
        int[] limits = {2, 4, 6};
        for (Deal.Difficulty d : Deal.Difficulty.values()) {
            for (int pattern = 0; pattern < Deal.PATTERNS.length; pattern++) {
                List<Integer> route = new ArrayList<>();
                Deal.Piles piles = Deal.Piles.values()[pattern % 3];
                Round b = Deal.build(927L * pattern, FIRST, pattern, route, piles, d);
                check(b.total() == sizes[d.ordinal()] && route.size() == b.total(), "difficulty size");
                geometry(b);
                TreeMap<Integer,Integer> stock = boardCounts(b);
                for (int type : FIRST) check(stock.get(type) == b.total() / 15, "missing selected face");
                for (int id : route) {
                    check(b.pick(id) && b.slots.size() <= limits[d.ordinal()], "route overflow");
                }
                check(b.won(), "unwinnable deal");
            }
            p.difficulty = d;
            check(p.start() && p.pick(pickOpen(p.active(), false)), "difficulty start");
            p = restore(p, 5);
            check(p.difficulty == d && p.active().difficulty == d, "difficulty was not saved");
            Round b = p.active();
            ShuffleSnapshot before = new ShuffleSnapshot(b);
            TreeMap<Integer,Integer> stock = boardCounts(b);
            check(b.use(Round.SHUFFLE) && stock.equals(boardCounts(b)), "shuffle lost tiles");
            before.verify(b);
            p.difficulty = d == Deal.Difficulty.HARD ? Deal.Difficulty.EASY : Deal.Difficulty.HARD;
            p = restore(p, 5);
            check(p.active().difficulty == d && p.difficulty != d, "preference changed saved round");
        }
        System.out.println("All difficulties retain 15 faces, a legal route, shuffle positions and independent save state.");
    }

    private static void checkSidePiles() throws IOException {
        Player player = new Player(5, 128, new Random(113));
        player.difficulty = Deal.Difficulty.HARD;
        for (int i = 0; i < Deal.PATTERNS.length; i++) {
            check(player.start(Deal.Piles.SIDES), "short-screen deal");
            Round wide = restore(player, 5).active();
            Round normal = Deal.build(wide.seed, player.pool(), wide.pattern, null);
            Round tall = Deal.build(wide.seed, player.pool(), wide.pattern, null, Deal.Piles.SPLIT);
            check(Arrays.equals(wide.faces, normal.faces) && Arrays.equals(tall.faces, normal.faces),
                    "screen size changed faces");
            geometry(tall);
            geometry(normal);
            geometry(wide);
            boolean left = false, right = false, top = false, bottom = false;
            for (int id = 0; id < wide.total(); id++) {
                Round.Place q = wide.place(id);
                check(Arrays.equals(wide.below[id], normal.below[id])
                        && Arrays.equals(tall.below[id], normal.below[id]), "screen changed support graph");
                if (q.pile == 0) continue;
                top |= tall.place(id).y < 0;
                bottom |= tall.place(id).y > 0;
                left |= q.x < 0;
                right |= q.x > 0;
                check(Math.abs(q.x) >= 88, "pile inside main field");
            }
            check(left && right && top && bottom, "outside piles must use both sides");
        }
        System.out.println("Short and tall screens retain all faces and dependencies across save and resume.");
    }

    // The named outline lies under three upper layers. Ignore depth, fan position and translation.
    private static String outline(Round b, int symmetry) {
        int[] points = new int[b.total()];
        int count = 0, top = 0;
        for (int i = 0; i < b.total(); i++) if (b.place(i).pile == 0) top = Math.max(top, b.place(i).layer);
        for (int i = 0; i < b.total(); i++) if (b.place(i).layer == top - 3 && b.place(i).pile == 0) {
            Round.Place p = b.place(i);
            int x = (symmetry & 1) == 0 ? p.x : -p.x, y = (symmetry & 2) == 0 ? p.y : -p.y;
            points[count++] = (symmetry & 4) == 0 ? x * 512 + y : y * 512 + x;
        }
        Arrays.sort(points, 0, count);
        for (int i = count - 1; i >= 0; i--) points[i] -= points[0];
        return Arrays.toString(Arrays.copyOf(points, count));
    }

    private static void checkPatternHistory() throws IOException {
        Player p = new Player(5, 128, RANDOM);
        int previous = -1;
        check(Deal.PATTERNS.length == 48, "missing motifs");
        Set<String> outlines = new HashSet<>();
        for (int cycle = 0; cycle < 4; cycle++) {
            Set<Integer> seen = new HashSet<>();
            for (int i = 0; i < Deal.PATTERNS.length; i++) {
                check(p.start(), "draw a motif");
                Round b = p.active();
                check(b.pattern != previous && seen.add(b.pattern), "motif repeated across restart");
                if (cycle == 0) {
                    check(!outlines.contains(outline(b, 0)), "rotated or mirrored copy " + b.pattern);
                    for (int s = 0; s < 8; s++) outlines.add(outline(b, s));
                }
                previous = b.pattern;
                p = restore(p, 5);
                check(p.active().pattern == previous && p.active().seed == b.seed, "wrong resumed layout");
                // Work on the original so that the restored player keeps an untouched deal.
                checkSharedReveal(b);
            }
        }
        System.out.println("Four complete 48-layout cycles, restoring the save after every draw.");
    }

    private static void checkSharedReveal(Round b) {
        int top = 0;
        for (int id = 0; id < b.total(); id++)
            if (b.place(id).pile == 0) top = Math.max(top, b.place(id).layer);
        for (int id = 0; id < b.total(); id++) {
            Round.Place lower = b.place(id);
            if (lower.pile != 0 || lower.layer != top - 1 || b.covers(id) < 2) continue;
            for (int j = id + 1; j < b.total(); j++) if (b.place(j).overlaps(lower)) {
                check(!b.exposed(id) && !b.pick(id), "partially covered tile opened too soon");
                check(b.pick(j), "unable to remove a surface tile");
            }
            check(b.exposed(id), "removing last blocker did not reveal card");
            check(b.use(Round.UNDO) && !b.exposed(id) && b.covers(id) == 1, "undo did not hide card");
            return;
        }
        throw new AssertionError("no shared landing");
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
        int undos = 0, shelfUndos = 0, swaps = 0;
        for (int i = 0; i < 400; i++) {
            Player p = new Player(18, 128, RANDOM);
            p.select(FIRST);
            p.start();
            Round b = p.active();
            check(!b.use(Round.UNDO) && !b.use(Round.MOVE_OUT), "wasted prop");
            while (!b.full() && b.remaining() > 0 && b.slots.size() < (i % 3 == 0 ? 4 : 6)) {
                check(p.pick(pickOpen(b, true)), "random pick");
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
                ShuffleSnapshot state = new ShuffleSnapshot(b);
                check(b.use(Round.SHUFFLE) && !b.use(Round.SHUFFLE), "shuffle once");
                state.verify(b);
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
        System.out.println("Undo " + undos + ", reserve undo " + shelfUndos + ", shuffle " + swaps);
    }

    private static void frozen(Round b) {
        for (int tool = 1; tool <= Round.SHUFFLE; tool *= 2)
            check(!b.usable(tool) && !b.use(tool), "prop bypassed full tray");
        check(!b.pick(pickOpen(b, false)), "full tray accepted a pick");
        for (int id : b.parked) check(!b.pick(id), "full tray accepted a parked card");
    }

    private static void checkRevival() throws IOException {
        for (int i = 0; i < 120; i++) {
            Player p = new Player(5, 128, RANDOM);
            check(p.start(), "round start");
            Round b = p.active();
            boolean propFirst = i % 2 == 0;
            int hole = i / 2 % 4;
            if (propFirst) {
                for (int j = 0; j < 3; j++) check(p.pick(pickOpen(b, true)), "first transfer");
                check(b.use(Round.MOVE_OUT), "prop before revival");
                if (hole < 3) check(p.pick(b.parked.get(hole)), "leave gap");
            }
            while (!b.full()) check(p.pick(pickOpen(b, true)), "fill before revival");
            frozen(b);
            List<Integer> old = new ArrayList<>(b.parked);
            List<Integer> hand = new ArrayList<>(b.slots);
            p = restore(p, 5);
            b = p.active();
            check(b.awaitingRevival() && b.revive() && b.revived() && !b.revive(), "revival lifecycle");
            check(b.slots.equals(hand.subList(3, 7)) && b.parked.subList(old.size(), old.size()+3)
                    .equals(hand.subList(0, 3)), "wrong revived cards");
            if (!propFirst) {
                old = new ArrayList<>(b.parked);
                check(b.use(Round.MOVE_OUT), "prop after revival");
                hole = 3;
            }
            check(b.parked.size() == old.size() + 3, "stack height");
            for (int j = 0; j < old.size(); j++) {
                int lower = old.get(j);
                check(b.column(lower) == (j >= hole ? j + 1 : j), "park gap closed");
                check(!b.topOfReserve(lower) && !b.pick(lower), "buried reserve selected");
            }
            int lower = old.get(0), col = b.column(lower), upper = b.parked.get(old.size()+col);
            check(b.column(upper) == col && b.topOfReserve(upper), "wrong overlap");
            check(p.pick(upper) && b.topOfReserve(lower), "parked cover not removed");
            p = restore(p, 5);
            b = p.active();
            check(b.use(Round.UNDO) && !b.topOfReserve(lower) && b.topOfReserve(upper)
                    && b.column(upper) == col, "undo failed to restack");
            check(b.use(Round.SHUFFLE) && !b.pick(lower) && b.topOfReserve(upper), "shuffled reserve");
            p = restore(p, 5);
            b = p.active();
            check(b.revived() && !b.topOfReserve(lower) && b.column(lower) == col, "stack save");
            while (!b.full()) check(p.pick(pickOpen(b, true)), "second overflow");
            check(b.lost() && !p.canContinue() && !b.revive(), "second overflow not final");
            check(p.start() && !p.active().revived(), "revival did not reset");
            b = p.active();
            while (!b.full()) check(p.pick(pickOpen(b, true)), "fill before decline");
            check(b.declineRevival() && b.lost() && !b.revive() && !p.canContinue(), "decline not final");
            frozen(b);
            check(restore(p,5).active().lost(), "decline did not persist");
        }
        System.out.println("Revival, refusal, both transfer orders, fixed gaps, undo and restored stacks.");
    }

    private static final class ShuffleSnapshot {
        final Round.Place[] positions;
        final boolean[] present;
        final int[] covers;

        ShuffleSnapshot(Round b) {
            positions = new Round.Place[b.total()];
            present = new boolean[b.total()];
            covers = new int[b.total()];
            for (int id = 0; id < b.total(); id++) {
                positions[id] = b.place(id);
                present[id] = b.present(id);
                covers[id] = b.covers(id);
            }
        }

        void verify(Round b) {
            check(positions.length == b.total(), "shuffle changed board size");
            for (int id = 0; id < b.total(); id++) {
                Round.Place a = positions[id], z = b.place(id);
                check(a.pile == z.pile && a.layer == z.layer && a.x == z.x && a.y == z.y,
                        "shuffle moved slot " + id);
                check(present[id] == b.present(id) && covers[id] == b.covers(id),
                        "shuffle changed occupancy or coverage at " + id);
            }
        }
    }

    private static void checkShuffle() throws IOException {
        int[] sizes = {270, 269, 253, 216, 175, 135, 96, 55, 36, 35, 33, 29, 21, 20, 10, 4, 3, 2};
        for (int n : sizes) {
            Player p = new Player(5, 128, RANDOM);
            p.difficulty = Deal.Difficulty.HARD;
            for (int i = 0; i < Deal.PATTERNS.length; i++) {
                Deal.Piles side = Deal.Piles.values()[i % 3];
                check(p.start(side), "shuffle deal");
                Round b = p.active();
                List<Integer> path = new ArrayList<>();
                Deal.build(b.seed, p.pool(), b.pattern, path, side);
                for (int j = 0; j < b.total() - n; j++) check(p.pick(path.get(j)), "pre-shuffle path");
                int[] before = b.faces.clone();
                ShuffleSnapshot state = new ShuffleSnapshot(b);
                int pattern = b.pattern;
                TreeMap<Integer,Integer> stock = boardCounts(b);
                check(b.use(Round.SHUFFLE) && !b.use(Round.SHUFFLE), "shuffle count");
                state.verify(b);
                check(pattern == b.pattern, "shuffle changed template");
                if (stock.size() > 1) check(!Arrays.equals(before, b.faces), "shuffle did nothing");
                check(stock.equals(boardCounts(b)), "lost a face");
                geometry(b);
                Round copy = restore(p, 5).active();
                check(Arrays.equals(b.faces, copy.faces)
                        && copy.pattern == pattern, "layout lost on save");
                state.verify(copy);
                geometry(copy);
            }
        }
        // Empty one pile, leave one tile on another, and also cover the
        // case where only the numbered piles are left. Keep all picks legal.
        for (int i = 0; i < Deal.PATTERNS.length; i++) {
            Round b = Deal.build(353L * i, FIRST, i, null, Deal.Piles.values()[i % 3]);
            for (int id = b.total() - 1; id >= 0; id--) {
                Round.Place place = b.place(id);
                if (i % 2 == 0 ? place.pile == 0 : place.pile == 1 || place.pile == 2 && place.layer > 0) {
                    check(b.exposed(id), "invalid simulated removal");
                    b.faces[id] = 0;
                    check(b.pick(id), "simulated removal");
                }
            }
            ShuffleSnapshot state = new ShuffleSnapshot(b);
            check(b.use(Round.SHUFFLE), "shuffle with empty field or depleted pile");
            state.verify(b);
            geometry(b);
        }
        System.out.println("Artwork shuffle of all 48 layouts at " + sizes.length
                + " remaining counts, every slot and cover count preserved.");
    }

    private static void checkRewards() throws IOException {
        Player p = new Player(3, 128, RANDOM);
        int[] faces = FIRST.clone();
        faces[7] = 119;
        p.select(faces);
        int previous = -1;
        int[] expected = new int[37];
        List<Integer> order = new ArrayList<>();
        for (int win = 1; win <= 150; win++) {
            if (win == 4) p.expand(expected.length, 128);
            int all = win < 4 ? 3 : expected.length;
            int[] groups = ids(all);
            if (all > 3) for (int i = 3; i < all; i++) groups[i] = i % 3;
            p.appearances(groups);
            p.difficulty = Deal.Difficulty.values()[win % 3];
            p.start();
            Round b = p.active();
            check(b.total() == p.difficulty.total && b.pattern != previous && p.canContinue(), "difficulty rules");
            List<Integer> path = new ArrayList<>();
            Deal.build(b.seed, p.pool(), b.pattern, path, Deal.Piles.ROW, b.difficulty);
            previous = b.pattern;
            boolean checkedUndo = false;
            for (int card : path) {
                int old = b.cleared();
                check(p.pick(card), "reward route");
                if (!checkedUndo && b.cleared() > old) {
                    check(b.use(Round.UNDO) && b.cleared() == old && b.exposed(card), "undo match");
                    check(p.pick(card) && b.cleared() == old + 3, "redo match");
                    checkedUndo = true;
                }
            }
            check(!p.canContinue() && checkedUndo, "reward state");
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

    private static void checkSetsAndSaves() throws IOException {
        Player p = new Player(5, 128, RANDOM);
        check(!p.canContinue() && p.music && p.sound, "fresh profile");
        check(Arrays.equals(p.pool(), FIRST), "starter tiles");
        for (int[] invalid : new int[][]{ids(14), ids(16), new int[15], ids(0)}) {
            try {
                p.select(invalid);
                throw new AssertionError("invalid set allowed");
            } catch (IllegalArgumentException expected) { /* expected */ }
        }
        TileSet editor = new TileSet(FIRST);
        check(editor.replace(2, 119) && editor.replace(0, 55), "cross-theme selection");
        check(editor.replace(0, 119) && editor.at(2) == 55, "duplicate must swap");
        editor.undo();
        check(editor.at(0) == 55 && editor.at(2) == 119, "edit undo");
        check(!editor.replace(-1, 47) && !editor.replace(0, 55), "invalid or redundant edit");
        check(Arrays.equals(TileSet.complete(ids(48)), FIRST), "large legacy set");
        check(Arrays.equals(TileSet.complete(new int[]{1, 96}), new int[]{1,96,0,2,3,4,5,6,7,8,9,10,11,12,13}),
                "small legacy set");
        p.select(editor.tiles());
        p.music = false;
        p = restore(p, 5);
        check(Arrays.equals(p.pool(), editor.tiles()) && !p.music && p.sound, "saved order and music");
        check(p.start(), "new challenge");
        Round b = p.active();
        check(p.pick(pickOpen(b, false)), "before editing");
        check(b.use(Round.MOVE_OUT), "save a reserve");
        check(p.pick(pickOpen(b, false)), "before pause");
        p.select(FIRST);
        p = restore(p, 5);
        check(p.canContinue() && p.active().seed == b.seed && p.active().total() == b.total(), "resume old deal");
        check(Arrays.equals(b.faces, p.active().faces) && b.slots.equals(p.active().slots)
                && b.parked.equals(p.active().parked) && p.active().lastPick() == b.lastPick(), "partial game changed");
        check(!p.active().available(Round.MOVE_OUT) && p.active().use(Round.UNDO), "restored props");
        while (!p.active().full()) check(p.pick(pickOpen(p.active(), true)), "fill hand");
        check(p.active().declineRevival() && !p.canContinue(), "lost game without rescue");
        check(p.start() && boardCounts(p.active()).keySet().equals(new java.util.TreeSet<>(Arrays.asList(
                0,1,2,3,4,5,6,7,8,9,10,11,12,13,14))), "new set not applied");
        System.out.println("Saved selection order, independent music, unchanged current board and tool history.");
    }

    private static void checkResults() throws IOException {
        Player p = new Player(20, 128, RANDOM);
        int[][] saved = new int[4][3];
        for (int i = 0; i < saved.length; i++) {
            check(p.start(), "start with unclaimed rewards");
            List<Integer> route = new ArrayList<>();
            Round b = p.active();
            Deal.build(b.seed, p.pool(), b.pattern, route, Deal.Piles.ROW, b.difficulty);
            for (int id : route) check(p.pick(id), "finish game with previous rewards");
            check(!p.canContinue() && p.justWon() && p.unclaimed() == i + 1, "won is not resumable");
            for (int j = 0; j < 3; j++) saved[i][j] = p.candidate(j);
            p.leaveResult();
            p = restore(p, 20);
            check(!p.justWon() && !p.canContinue() && p.active() == null && p.pending(), "deferred prize");
        }
        check(p.start(), "new game");
        while (!p.active().full()) check(p.pick(pickOpen(p.active(), true)), "fill hand with tools");
        check(p.canContinue() && p.active().awaitingRevival(), "missing revival");
        frozen(p.active());
        p = restore(p, 20);
        check(p.active().revive() && p.canContinue() && !p.active().revive(), "revival not once");
        check(p.active().available(Round.MOVE_OUT) && !p.active().usable(Round.UNDO), "revival tool state");
        p = restore(p, 20);
        while (!p.active().full()) check(p.pick(pickOpen(p.active(), true)), "second loss");
        check(!p.canContinue() && p.active().lost() && !p.active().revive(), "revival renewed on save");
        frozen(p.active());
        p.leaveResult();
        p = restore(p, 20);
        check(!p.canContinue() && p.active() == null && p.unclaimed() == 4, "lost board closed on exit");
        check(p.start() && p.pick(pickOpen(p.active(), false)), "begin during rewards");
        Round playing = p.active();
        p.leaveResult();
        check(p.active() == playing, "unfinished game lost");
        for (int i = saved.length - 1; i >= 0; i--) {
            p = restore(p, 20);
            for (int j = 0; j < 3; j++) check(p.candidate(j) == saved[i][j], "candidate changed");
            check(p.adopt(1) == saved[i][1] && p.unclaimed() == i && p.canContinue()
                    && p.active().seed == playing.seed && p.active().slots.equals(playing.slots),
                    "claim overwrote live game");
        }
        check(p.adopt(0) == -1 && p.wins() == saved.length, "unexpected extra reward");
        System.out.println("Closed victories and defeats, rescued losses, deferred rewards and independent resume.");
    }

    private static void checkDeletions() throws IOException {
        int[] custom = FIRST.clone();
        custom[4] = 95;
        custom[7] = 99;
        custom[8] = 121;
        Player p = new Player(4, 128, RANDOM);
        p.select(custom);
        check(p.start(), "custom round");
        Round b = p.active();
        check(p.pick(pickOpen(b, false)) && b.use(Round.MOVE_OUT)
                && p.pick(pickOpen(b, false)), "custom move");
        byte[] backup = p.encode();
        int[] oldFaces = b.faces.clone();
        TileSet draft = new TileSet(custom);
        draft.replace(5, 99);
        draft.replace(10, 90);
        draft.replace(10, 121);
        TileSet.Available visible = id -> id != 95 && id != 99 && id != 121;
        draft.repair(visible);
        do {
            TileSet.validate(draft.tiles());
            for (int id : draft.tiles()) check(visible.has(id), "deleted tile in draft history");
            if (!draft.canUndo()) break;
            draft.undo();
        } while (true);
        p.repairTiles(visible, id -> true);
        check(Arrays.equals(p.pool(), FIRST) && Arrays.equals(oldFaces, b.faces), "changed in-progress faces");
        check(Arrays.equals(draft.tiles(), p.pool()), "unrelated draft changes");
        p = restore(p, 4);
        check(Arrays.equals(p.active().faces, oldFaces), "hidden tile lost after restart");
        check(p.start() && !p.active().uses(99) && p.active().uses(7), "removed tiles used in a new game");
        // Simulate recovering a previous snapshot after the former image was released.
        p = Player.decode(backup, 4, 128);
        p.repairTiles(visible, visible);
        Round repaired = p.active();
        for (int i = 0; i < repaired.total(); i++) {
            check(visible.has(repaired.face(i)), "unreadable tile after recovery");
            for (int j = 0; j < i; j++)
                check((oldFaces[i] == oldFaces[j]) == (repaired.face(i) == repaired.face(j)), "merged types");
        }
        check(repaired.parked.equals(b.parked) && repaired.slots.equals(b.slots) && repaired.use(Round.UNDO),
                "saved tray or undo lost");
        System.out.println("Deleted tiles, draft history, parked tiles and fallback snapshot recovery.");
    }

    public static void main(String[] args) throws Exception {
        proveDeals(args.length == 0 ? 3000 : Integer.parseInt(args[0]));
        checkDifficulties();
        checkSidePiles();
        checkPatternHistory();
        LegacyChecks.run();
        checkSetsAndSaves();
        checkTools();
        checkRevival();
        checkShuffle();
        checkRewards();
        checkResults();
        checkDeletions();
        System.out.println("OK");
    }
}
