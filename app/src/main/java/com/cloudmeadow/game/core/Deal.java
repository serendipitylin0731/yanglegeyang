package com.cloudmeadow.game.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.cloudmeadow.game.core.Round.UNIT;

/** Procedural layouts, plus construction of one legal route through every fresh board. */
public final class Deal {
    public static final String[] PATTERNS = {"三叶丘", "蝴蝶谷", "花环", "风筝", "星芒", "溪流", "云团", "风车"};
    public static final String[] MODES = {"轻松", "渐进", "挑战"};

    private Deal() {}

    public static int tiles(int mode, int level) {
        if (mode == 0) return 54;
        if (mode == 2) return 240;
        if (level == 1) return 72;
        if (level == 2) return 108;
        if (level == 3) return 144;
        return 162 + ((level - 4) % 3) * 18;
    }

    public static int kinds(int mode, int level) {
        if (mode == 0) return 7;
        if (mode == 2) return 18;
        return level >= 5 ? 16 : 7 + level * 2;
    }

    public static Round create(long seed, int level, int mode, int[] pool, int previousPattern) {
        return create(seed, level, mode, pool, previousPattern, null);
    }

    // The optional witness is only used by the JVM test suite.
    static Round create(long seed, int level, int mode, int[] pool, int previousPattern, List<Integer> witness) {
        if (level < 1 || mode < 0 || mode >= MODES.length || pool.length == 0)
            throw new IllegalArgumentException("Invalid new round");
        Random random = new Random(seed);
        int pattern = random.nextInt(PATTERNS.length - (previousPattern < 0 ? 0 : 1));
        if (previousPattern >= 0 && pattern >= previousPattern) pattern++;
        int n = tiles(mode, level);
        Round board = new Round(arrange(random, pattern, n), mode, pattern, seed, level);
        int[] order = removalOrder(board, random);
        int[] icons = pool.clone();
        int types = Math.min(kinds(mode, level), icons.length);
        // Sample without replacement. Every selected type occurs if it fits this difficulty.
        for (int i = 0; i < types; i++) {
            int j = i + random.nextInt(icons.length - i);
            int tmp = icons[i];
            icons[i] = icons[j];
            icons[j] = tmp;
        }
        List<Integer> groups = new ArrayList<>();
        for (int i = 0; i < n / 3; i++) groups.add(icons[i % types]);
        List<Integer> sequence = weave(groups, mode == 0 ? 4 : mode == 1 && level <= 2 ? 5 : 6, random);
        for (int i = 0; i < n; i++) {
            board.faces[order[i]] = sequence.get(i);
            if (witness != null) witness.add(order[i]);
        }
        return board;
    }

    /** Rank the staggered grid at each level by distance to a varying silhouette. */
    private static final class Cell {
        final int x, y;
        final double rank;
        Cell(int x, int y, double rank) { this.x = x; this.y = y; this.rank = rank; }
    }

    private static double sq(double x) { return x * x; }
    private static double field(int pattern, double x, double y) {
        double a = Math.abs(x), b = Math.abs(y);
        switch (pattern) {
            case 0:
                return Math.min(sq(a - 1.45) + sq(y + 1.25), sq(x) + sq(y - 1.3));
            case 1:
                return sq(a - 1.55) + sq(b * .82 - .72) + .17 * b;
            case 2:
                return sq(Math.sqrt(x * x + .85 * y * y) - 1.92);
            case 3:
                return .97 * a + b;
            case 4:
                return Math.min(a, b) + .40 * Math.max(a, b);
            case 5:
                return Math.abs(x - Math.sin(y * 1.27) * 1.28) + .21 * y * y;
            case 6:
                return Math.min(sq(a - 1.68) + sq(y + .22), sq(x) + sq(b - 1.65));
            default:
                return Math.min(sq(a - .78) + sq(b - 1.65), sq(a - 2.1) + sq(b - .5))
                        + .28 * Math.sin(4 * Math.atan2(y, x));
        }
    }

    private static Round.Place[] arrange(Random rnd, int pattern, int count) {
        // A fan is an independent face-down pile. Its true footprint never crosses the centre.
        List<Integer> corners = new ArrayList<>(Arrays.asList(0, 1, 2, 3));
        Collections.shuffle(corners, rnd);
        int piles = count <= 72 ? 2 + rnd.nextInt(2) : 2 + rnd.nextInt(3);
        int fanSize = Math.max(3, count / (6 * piles)) + rnd.nextInt(2);
        int centre = count - piles * fanSize;
        int layers = Math.max(3, (centre + 13) / (18 + rnd.nextInt(4)));
        List<Round.Place> result = new ArrayList<>(count);
        boolean transpose = rnd.nextBoolean();
        int flip = rnd.nextBoolean() ? 1 : -1;
        int phase = rnd.nextInt(2);
        double stretch = .88 + .23 * rnd.nextDouble();
        double driftX = rnd.nextDouble() - .5, driftY = rnd.nextDouble() - .5;
        int used = 0;
        for (int z = 0; z < layers; z++) {
            int left = layers - z;
            int amount = (centre - used) / left;
            if (left > 1) amount += Math.min(4, left + 1) + rnd.nextInt(3) - 1;
            amount = Math.min(amount, centre - used - 9 * (left - 1));
            int offset = (phase + z) % 2 * 12;
            double drift = (double) z / (layers - 1) - .5;
            List<Cell> cells = new ArrayList<>();
            for (int y = -72 + offset; y <= 72; y += UNIT) {
                for (int x = -72 + offset; x <= 72; x += UNIT) {
                    int corner = (x > 0 ? 1 : 0) + (y > 0 ? 2 : 0);
                    if (Math.abs(x) > 36 && Math.abs(y) > 48
                            && corners.indexOf(corner) < piles) continue;
                    double u = (transpose ? y : x) * stretch / UNIT + drift * driftX;
                    double v = (transpose ? x : y) * flip / (double) UNIT + drift * driftY;
                    double score = field(pattern, u, v);
                    double noise = (pattern == 2 ? .24 : .49) * rnd.nextDouble();
                    // Prefer support from the previous layer but keep acyclic order even at an edge.
                    if (z > 0) {
                        boolean supported = false;
                        for (int i = result.size() - 1; i >= 0; i--) {
                            Round.Place p = result.get(i);
                            if (p.layer < z - 1) break;
                            if (Math.abs(x - p.x) < UNIT && Math.abs(y - p.y) < UNIT) {
                                supported = true; break;
                            }
                        }
                        if (!supported) score += 30;
                    }
                    cells.add(new Cell(x, y, score + noise));
                }
            }
            Collections.sort(cells, new Comparator<Cell>() {
                @Override public int compare(Cell a, Cell b) { return Double.compare(a.rank, b.rank); }
            });
            for (int i = 0; i < amount; i++) {
                Cell c = cells.get(i);
                result.add(new Round.Place(c.x, c.y, z, 0));
            }
            used += amount;
        }
        for (int i = 0; i < piles; i++) {
            int corner = corners.get(i);
            int sx = (corner & 1) == 0 ? -1 : 1, sy = corner < 2 ? -1 : 1;
            int slide = rnd.nextBoolean() ? 1 : -1;
            int span = 7 + rnd.nextInt(6);
            for (int j = 0; j < fanSize; j++) {
                int dx = j * span / (fanSize - 1);
                if (slide < 0) dx = span - dx;
                // Leave one full tile of clearance around the exposed faces.
                result.add(new Round.Place(sx * (72 - dx), sy * (74 + j * 3 / (fanSize - 1)), j, i + 1));
            }
        }
        return result.toArray(new Round.Place[0]);
    }

    /** Random topological traversal. Newly revealed faces get a chance to continue a run. */
    private static int[] removalOrder(Round b, Random rnd) {
        int[] cover = b.blockers.clone();
        ArrayList<Integer> open = new ArrayList<>();
        for (int i = 0; i < b.total(); i++) if (b.exposed(i)) open.add(i);
        int[] order = new int[b.remaining()];
        int recent = 0;
        for (int k = 0; k < order.length; k++) {
            int depthBias = b.mode == 0 ? 16 : b.mode == 2 ? 66 : 36;
            boolean follow = recent > 0 && rnd.nextInt(100) < depthBias;
            int chosen = follow ? open.size() - 1 - rnd.nextInt(recent) : rnd.nextInt(open.size());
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

    /** Keep every visible/parked tile. Prefer an early way to finish existing pairs. */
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
        sequence.addAll(weave(groups, 5, rnd));
        boolean different = false;
        for (int i = 0; i < order.length; i++) {
            if (b.faces[order[i]] != sequence.get(i)) different = true;
            b.faces[order[i]] = sequence.get(i);
        }
        if (!different) {
            int j = order.length - 1;
            while (b.faces[order[j]] == b.faces[order[0]]) j--;
            int tmp = b.faces[order[0]];
            b.faces[order[0]] = b.faces[order[j]];
            b.faces[order[j]] = tmp;
        }
    }
}
