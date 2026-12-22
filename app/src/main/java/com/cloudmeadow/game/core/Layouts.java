package com.cloudmeadow.game.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import static com.cloudmeadow.game.core.Round.UNIT;

/** The motif defines the outline below the broad opening and the depth of each region.
 * Rows are centred independently. @ marks a deep region, # a normal region, and
 * + a shallow ledge. A dot is empty. A slash moves down one tile. */
final class Layouts {
    private static final class Motif {
        final String name;
        final String[] rows;
        final boolean upright, aligned;
        Motif(String name, String plan) {
            this.name = name;
            upright = plan.startsWith("!");
            rows = (upright ? plan.substring(1) : plan).split("/");
            // Centred rows of odd and even lengths are half a tile apart.
            // Only when all align can we also lay the opening in columns.
            int parities = 0;
            for (String row : rows) if (!row.equals(".")) parities |= 1 << (row.length() & 1);
            aligned = parities != 3;
        }
    }

    // IDs are persisted in profiles. Keep the first eight names in their original order.
    private static final Motif[] MOTIFS = {
        new Motif("三叶丘", "!@@/##.##/#@#/+"),
        new Motif("蝴蝶谷", "!#...#/@#.#@/###/@..@/+..+"),
        new Motif("花环", "###/#...#/@...@/#...#/###"),
        new Motif("风筝", "!+/###/#@@@#/###/@"),
        new Motif("星芒", "!@/#.#.#/.#@#./##.##/+...+"),
        new Motif("溪流", ".###./@..../.@@@./....@/.###."),
        new Motif("云团", "!@#/##@#/#@@##/++"),
        new Motif("风车", "##.../.@..#/##@##/#..@./...##"),

        new Motif("双塔", "!@...@/##.##/@...@/##.##"),
        new Motif("月牙", "!..##./.##../@@.../.#..+/..##."),
        new Motif("石拱桥", "!###/#...#/@...@/##.##"),
        new Motif("麦穗", "!#..@/#.@./.#@#/@@/+"),
        new Motif("窗花", "+#/.@@./#.##/.@@./#+"),
        new Motif("四叶草", "@@.##/##.@@/+/++.++"),
        new Motif("小帆船", "!@../@#./###/+#@#+/##"),
        new Motif("沙漏", "##@##/##/@/##/#@#"),

        new Motif("山脊", "!..@../.#.#./.@..@/#...#/++..+"),
        new Motif("回廊", "####/@..#/#.@@/++.."),
        new Motif("蜂巢", "##.##/@.@.@/##.##"),
        new Motif("王冠", "!+.@.+/@.#.@/#####/+"),
        new Motif("心愿", "!##.##/#@@@#/###/+"),
        new Motif("竹节", "#.##./@..../##@##/....@/.##.+"),
        new Motif("棋盘", "@.#.@/.#.#./#.@.#/.#.#."),
        new Motif("瀑布", "!#####/.@.@./.#.#./@/++"),

        new Motif("鱼尾", "!+...#/##.#./@@@/##.#./+...#"),
        new Motif("莲花", "!@/#.#.#/##@##/.#.#./+"),
        new Motif("折扇", "!#.#.#/#@@@#/###/+"),
        new Motif("天平", "!@/##@##/#.@.#/++.++"),
        new Motif("齿轮", "..#../+#@#+/#...#/+#@#+/..#.."),
        new Motif("纸飞机", "!..@../.#@#./#@@@#/#.#.#/+"),
        new Motif("双月", ".#.#./@...@/@...@/@...@/.#.#."),
        new Motif("长阶", "##.../@##../..##./..@@#"),

        new Motif("灯笼", "!++/####/@..@/####/+"),
        new Motif("迷宫", "###.#/@...#/#.###/#...@"),
        new Motif("星轨", "#..##/@..#./..@../.#..@/##..#"),
        new Motif("山门", "!+#.#+/#@@@#/@...@/+...+"),
        new Motif("飞燕", "!+...+/.#.#./.@@@./.#.#./++"),
        new Motif("小树", "!@/##@##/###/@/+++"),
        new Motif("双桨", ".@.@./##.##/.#.#./##.##"),
        new Motif("秋千", "!####/@..@/#..#/@@/++"),

        new Motif("雪花", "!.#.#./.@@@./#.@.#/.###./.+.+."),
        new Motif("小鹿", "!#...#/@@.@@/###/#.#/+"),
        new Motif("小岛", "##.../#@..+/..@../+..@#/...##"),
        new Motif("书卷", "##.##/@...@/#..#/##.##"),
        new Motif("弯弓", "!.@../@.../#.##/@..+/.#++"),
        new Motif("手风琴", "#.#.#/@@@@@/#.#.#/++"),
        new Motif("彩虹", "!###/#...#/@.#.@/+###+"),
        new Motif("路标", "!.##../@@@@./.##../..###/..+..")
    };

    static String[] names() {
        String[] names = new String[MOTIFS.length];
        for (int i = 0; i < names.length; i++) names[i] = MOTIFS[i].name;
        return names;
    }

    // Half-tile grid for the opening and motif. Deeper rows can move another
    // quarter tile between two visits to the same grid position.
    private static final int HALF = UNIT / 2;
    private static final int REACH = 6;
    private static final Comparator<Cell> PRIORITY = (a, b) -> Integer.compare(b.priority, a.priority);

    private static final class Cell {
        final int x, y, weight;
        int priority;

        Cell(int x, int y, int weight) {
            this.x = x;
            this.y = y;
            this.weight = weight;
        }
    }

    private Layouts() {}

    static Round.Place[] build(Random rng, int pattern, Deal.Piles layout) {
        return build(rng, pattern, layout, Deal.TOTAL);
    }

    private static Round.Place[] build(Random rng, int pattern, Deal.Piles layout, int count) {
        Motif motif = MOTIFS[pattern];
        int piles = 2 + rng.nextInt(3);
        int sideCount = 38 + rng.nextInt(13);
        boolean columns = motif.aligned && rng.nextBoolean();
        List<Cell> core = new ArrayList<>();
        int parity = (1 - (columns ? motif.rows[0].length() : motif.rows.length)) & 1;
        int bias = parity == 0 ? 0 : rng.nextBoolean() ? 1 : -1;
        for (int r = 0; r < motif.rows.length; r++) {
            String row = motif.rows[r];
            for (int c = 0; c < row.length(); c++) {
                char cell = row.charAt(c);
                if (cell == '.') continue;
                int x = 2 * c + 1 - row.length(), y = 2 * r + 1 - motif.rows.length;
                int weight = (cell == '@' ? 130 : cell == '#' ? 55 : 0) + rng.nextInt(54);
                core.add(columns ? new Cell(y, x + bias, weight) : new Cell(x, y + bias, weight));
            }
        }

        // Work outwards from the fourth layer. Each of its cards lands on a
        // seam of the third. The second connects those seams to the wide field.
        List<Cell> third = bridges(core);
        List<Cell> second = bridges(third);
        List<Cell> surface = opening(second, core, rng);
        crossSeams(surface, second, rng);
        List<List<Cell>> floors = new ArrayList<>();
        floors.add(surface);
        floors.add(second);
        floors.add(third);
        floors.add(core);
        int left = count - sideCount - surface.size() - second.size() - third.size() - core.size();
        deepen(floors, core, left, rng);

        boolean transpose = columns ^ (!motif.upright && rng.nextBoolean());
        int mirrorX = rng.nextBoolean() ? 1 : -1;
        int mirrorY = motif.upright || rng.nextBoolean() ? 1 : -1;
        List<Round.Place> result = new ArrayList<>(count);
        for (int level = floors.size() - 1; level >= 0; level--) {
            // Adjacent cards in a row shift together, without gaps or collisions.
            boolean offset = level > 3 && (level & 1) == 0;
            int[] shifts = new int[REACH + 1];
            if (offset) for (int i = 0; i < shifts.length; i++)
                shifts[i] = rng.nextBoolean() ? UNIT / 4 : -UNIT / 4;
            List<Cell> floor = floors.get(level);
            for (Cell c : floor) {
                int dx = shifts[(c.y + REACH) / 2];
                // A lone column has no neighbour to cover its outside edge.
                if (offset && !contains(floor, c.x - 2, c.y) && !contains(floor, c.x + 2, c.y)) dx /= 2;
                int x = c.x * HALF + dx, y = c.y * HALF;
                result.add(new Round.Place((transpose ? y : x) * mirrorX,
                        (transpose ? x : y) * mirrorY, floors.size() - 1 - level, 0));
            }
        }
        fans(result, rng, piles, sideCount, layout);
        return centred(result);
    }

    /** Cut a continuous slice through a new arrangement of this motif. Keeping consecutive
     * courses prevents losing the offset layer between two aligned cards. */
    static Round.Place[] shuffle(Round b, Random rng, Deal.Piles layout) {
        Round.Place[] field = build(rng, b.pattern, layout, Math.max(b.total(), Deal.TOTAL));
        int main = 0;
        while (main < field.length && field[main].pile == 0) main++;
        int fans = b.remaining() < 36 ? 0
                : Math.round(b.remaining() * (field.length - main) / (float) field.length);
        int count = b.remaining() - fans;
        // At midgame start below the wide opening, and at endgame retain the
        // named core itself. Never punch random holes in the middle of a stack.
        int end = main;
        int drop = 3;
        while (drop-- > 0) {
            int next = end - 1;
            while (next > 0 && field[next - 1].layer == field[end - 1].layer) next--;
            if (next < count) break;
            end = next;
        }
        // A few remaining cards should not always come from the last row
        // of a symmetric shape. Vary where the slice ends within the core.
        if (fans == 0) {
            int first = end - 1;
            while (first > 0 && field[first - 1].layer == field[end - 1].layer) first--;
            end -= rng.nextInt(end - first);
        }
        boolean[] use = new boolean[field.length];
        for (int i = end - count; i < end; i++) use[i] = true;
        int piles = field[field.length - 1].pile;
        for (int i = main; i < field.length; ) {
            int start = i, pile = field[i].pile;
            while (i < field.length && field[i].pile == pile) i++;
            int size = Math.max(fans - (field.length - i),
                    Math.min(i - start, fans / (piles - pile + 1)));
            for (int j = 0; j < size; j++) use[start + j] = true;
            fans -= size;
        }
        if (sameFootprint(b, field, use)) {
            // No retry loop: even a symmetric two-card ending must move.
            if (end < main) {
                // Slide the slice one position. If that revisits the same
                // coordinate, take its neighbour at the top instead.
                int next = end;
                Round.Place removed = field[end - count];
                if (field[next].x == removed.x && field[next].y == removed.y) next++;
                use[end - count] = false;
                use[next] = true;
            } else {
                // A full field always has independent perimeter piles. Slide
                // them into the margin, retaining at least two units of clearance.
                for (int i = main; i < field.length; i++) {
                    Round.Place p = field[i];
                    boolean side = layout == Deal.Piles.SIDES;
                    field[i] = new Round.Place(p.x - (side ? 2 * Integer.signum(p.x) : 0),
                            p.y - (side ? 0 : 2 * Integer.signum(p.y)), p.layer, p.pile);
                }
            }
        }
        // Preserve every id, including cards in the tray and reserve. Unused
        // positions keep the footprint stable after a subsequent save/resume.
        Round.Place[] result = new Round.Place[b.total()];
        int live = 0, unused = 0;
        for (int id = 0; id < result.length; id++) {
            if (b.present(id)) {
                while (!use[live]) live++;
                result[id] = field[live++];
            } else {
                while (use[unused]) unused++;
                result[id] = field[unused++];
            }
        }
        return result;
    }

    private static boolean sameFootprint(Round b, Round.Place[] field, boolean[] use) {
        int[] before = new int[b.remaining()], after = new int[b.remaining()];
        int n = 0;
        for (int id = 0; id < b.total(); id++) if (b.present(id))
            before[n++] = b.place(id).x * 65536 + b.place(id).y;
        n = 0;
        for (int i = 0; i < field.length; i++) if (use[i])
            after[n++] = field[i].x * 65536 + field[i].y;
        Arrays.sort(before);
        Arrays.sort(after);
        return Arrays.equals(before, after);
    }

    // The first layer has seven bands. Give each band the opposite parity to
    // the row underneath. Add to the second layer near the outline, keeping its
    // short rows instead of filling the whole rectangle a second time.
    private static List<Cell> opening(List<Cell> second, List<Cell> core, Random rng) {
        List<Cell> surface = new ArrayList<>(), fringe = new ArrayList<>();
        for (int y = -REACH; y <= REACH; y += 2) {
            int parity = rng.nextInt(4) == 0 ? 0 : 1;
            for (Cell c : second) if (c.y == y) {
                parity = c.x & 1;
                break;
            }
            for (int x = -REACH; x <= REACH; x++) {
                if ((x & 1) != parity) {
                    surface.add(new Cell(x, y, 0));
                } else if (!contains(second, x, y)) {
                    int distance = Integer.MAX_VALUE;
                    for (Cell c : core)
                        distance = Math.min(distance, Math.abs(c.x - x) + Math.abs(c.y - y));
                    Cell extra = new Cell(x, y, 0);
                    extra.priority = rng.nextInt(20) - distance * 8 - (Math.abs(x) == REACH ? 9 : 0);
                    fringe.add(extra);
                }
            }
        }
        Collections.sort(fringe, PRIORITY);
        int add = Math.max(0, 29 + rng.nextInt(4) - second.size());
        second.addAll(fringe.subList(0, add));

        // A small opening must show two actual halves, with both neighbours
        // remaining in place to keep the supporting cards blocked.
        List<Cell> gaps = new ArrayList<>();
        for (Cell c : surface) {
            int x = c.x, y = c.y;
            if (contains(second, x - 1, y) && contains(second, x + 1, y)
                    && contains(surface, x - 2, y) && contains(surface, x + 2, y)) gaps.add(c);
        }
        Collections.shuffle(gaps, rng);
        int leave = Math.max(40, surface.size() - 2 - rng.nextInt(4));
        for (Cell c : gaps) {
            if (surface.size() <= leave) break;
            if (contains(surface, c.x - 2, c.y) && contains(surface, c.x + 2, c.y)) surface.remove(c);
        }
        return surface;
    }

    // A bridge sits half a tile to the left or right. Neighbours share the
    // same bridge, and an isolated single-tile gap is filled from both sides.
    private static List<Cell> bridges(List<Cell> row) {
        List<Cell> result = new ArrayList<>();
        for (Cell c : row) for (int x = c.x - 1; x <= c.x + 1; x += 2) {
            if (Math.abs(x) <= REACH && !contains(result, x, c.y))
                result.add(new Cell(x, c.y, c.weight));
        }
        return result;
    }

    // Two hidden parallel bridges under a filled 2x2 patch can instead form
    // a single four-way junction. Keep the outer bridges to support the rim.
    private static void crossSeams(List<Cell> surface, List<Cell> second, Random rng) {
        List<Cell> joins = new ArrayList<>();
        for (Cell tile : surface) {
            int x = tile.x, y = tile.y;
            if (Math.abs(x + 1) >= REACH - 1 || !contains(surface, x + 2, y)) continue;
            if (contains(surface, x, y + 2) && contains(surface, x + 2, y + 2))
                joins.add(new Cell(x + 1, y + 1, 1));
        }
        Collections.shuffle(joins, rng);
        int left = 1 + rng.nextInt(4);
        for (Cell join : joins) {
            Cell a = find(second, join.x, join.y - 1), b = find(second, join.x, join.y + 1);
            if (a == null || b == null) continue;
            second.remove(a);
            second.remove(b);
            second.add(join);
            if (--left == 0) break;
        }
    }

    // Give the marked parts of the motif the most depth. Each floor takes a
    // shrinking prefix, so a region that disappeared cannot come back later.
    private static void deepen(List<List<Cell>> floors, List<Cell> core, int budget, Random rng) {
        List<Cell> order = new ArrayList<>();
        List<Cell> pool = new ArrayList<>(core);
        while (!pool.isEmpty()) {
            Cell best = null;
            for (Cell c : pool) {
                c.priority = c.weight;
                for (Cell neighbour : order) {
                    int dx = Math.abs(neighbour.x - c.x), dy = Math.abs(neighbour.y - c.y);
                    if (dy == 0 && dx == 2) c.priority += 49;
                    if (dy == 2 && dx <= 1) c.priority += 16;
                }
                if (best == null || c.priority > best.priority) best = c;
            }
            pool.remove(best);
            order.add(best);
        }
        int wide = Math.min(core.size(), 10 + rng.nextInt(2));
        int narrow = 4 + rng.nextInt(2);
        for (int left = budget; left > 0; ) {
            int breadth = narrow + Math.round((wide - narrow) * left / (float) budget);
            int take = Math.min(left, breadth);
            floors.add(order.subList(0, take));
            left -= take;
        }
    }

    private static boolean contains(List<Cell> floor, int x, int y) {
        return find(floor, x, y) != null;
    }

    private static Cell find(List<Cell> floor, int x, int y) {
        for (Cell c : floor) if (c.x == x && c.y == y) return c;
        return null;
    }

    private static final class Bounds {
        int left = Integer.MAX_VALUE, right = Integer.MIN_VALUE;
        int top = Integer.MAX_VALUE, bottom = Integer.MIN_VALUE;
        Bounds(List<Round.Place> places) {
            for (Round.Place p : places) {
                left = Math.min(left, p.x);
                right = Math.max(right, p.x);
                top = Math.min(top, p.y);
                bottom = Math.max(bottom, p.y);
            }
        }
    }

    // A fan is a rigid row of offset cards. Rotating or translating the whole
    // row for a different screen leaves its cover graph and random draws intact.
    private static void fans(List<Round.Place> places, Random rng, int count, int cards, Deal.Piles layout) {
        int[] sizes = new int[count], spans = new int[count];
        int bankWidth = 0;
        for (int i = 0; i < count; i++) {
            int n = cards / (count - i) + (i + 1 < count ? rng.nextInt(5) - 2 : 0);
            cards -= n;
            sizes[i] = n;
            int room = count == 4 ? 14 : count == 3 ? 26 : 42;
            // Each step must advance by one or two units, even in the longest pile.
            spans[i] = Math.max(n - 1, Math.min(room, 2 * (n - 1)));
            bankWidth += UNIT + spans[i];
        }
        int across = (REACH + 1) * UNIT;
        int gap = Math.min(25, (across - bankWidth) / (count - 1));
        int cursor = -(bankWidth + (count - 1) * gap) / 2;
        int side = rng.nextBoolean() ? 1 : -1;
        for (int i = 0; i < count; i++) {
            int n = sizes[i], span = spans[i];
            int direction = rng.nextBoolean() ? 1 : -1;
            int axis = cursor + (UNIT + span) / 2;
            cursor += UNIT + span + gap;
            int bank = side;
            if (layout != Deal.Piles.ROW) {
                // One or two piles per side. Keep the numbering independent
                // of the choice of horizontal or vertical banks.
                if ((i & 1) != 0) bank *= -1;
                axis = i >= 2 ? 37 : i + 2 < count ? -37 : 0;
            }
            boolean vertical = layout == Deal.Piles.SIDES;
            int edge = bank * (REACH * HALF + UNIT + (vertical ? 4 : 5));
            for (int layer = 0; layer < n; layer++) {
                int offset = direction * (span * layer / (n - 1) - span / 2);
                int along = axis + offset;
                places.add(new Round.Place(vertical ? edge : along, vertical ? along : edge, layer, i + 1));
            }
        }
    }

    private static Round.Place[] centred(List<Round.Place> places) {
        Bounds b = new Bounds(places);
        int dx = (b.left + b.right) / 2, dy = (b.top + b.bottom) / 2;
        Round.Place[] result = new Round.Place[places.size()];
        for (int i = 0; i < result.length; i++) {
            Round.Place p = places.get(i);
            result[i] = new Round.Place(p.x - dx, p.y - dy, p.layer, p.pile);
        }
        return result;
    }
}
