package com.cloudmeadow.game.core;

import java.util.ArrayList;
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
        new Motif("三叶丘", "!##/@@/./#@...@#/##...##/+/+"),
        new Motif("蝴蝶谷", "!#...#/@@.@@/###/@@.@@/#...#"),
        new Motif("花环", "###/#...#/@...@/@...@/#...#/###"),
        new Motif("风筝", "!+/###/#@@@#/###/@/+/..+"),
        new Motif("星芒", "!@/#.#.#/.#@#./##@@@##/.#.#./#...#"),
        new Motif("溪流", ".###./@..../##.../.#@#./...##/....@/.###."),
        new Motif("云团", "!@@/##.##/#######/+#...#+"),
        new Motif("风车", "##..../.@.+../.+.@##/##@.+./..+.@./....##"),

        new Motif("双塔", "!@...@/###.###/#@...@#/#@...@#/++...++"),
        new Motif("月牙", "!..###./.#..../@@..../@@..../##..../.#...+/..###."),
        new Motif("石拱桥", "!####/#....#/@....@/@....@/##..##/++..++"),
        new Motif("麦穗", "!#..@/#.@./.#@#/###./.##./@@/++"),
        new Motif("窗花", "+..+/.@@./#..#/@.##.@/#..#/.@@./+..+"),
        new Motif("四叶草", "@@.@@/##.##/+/##.##/@@.@@"),
        new Motif("小帆船", "!@../@#./###/./+#####+/####/++"),
        new Motif("沙漏", "##@##/###/+/###/##@##"),

        new Motif("山脊", "!...@.../..@#.../.#..@../+#..##./#....##/++...++"),
        new Motif("回廊", "#####/@...#/@.###/#.#../#.++./#####"),
        new Motif("蜂巢", "##.##/@.@.@/##.##/@.@.@/##.##"),
        new Motif("王冠", "!+.@.+/#.#.#/##@##/@@.@@/+++++"),
        new Motif("心愿", "!##.##/######/##@##/@@@/+"),
        new Motif("竹节", "#..##../@...@../+.###.+/..@...@/..##..#"),
        new Motif("棋盘", "@.#.@/.#.#./##@##/.#.#./@.#.@"),
        new Motif("瀑布", "!#######/..@.@../..@.@../..#+#../..#..../..++..."),

        new Motif("鱼尾", "!.+...#/##..##/#@@@#/##..##/.+...#"),
        new Motif("莲花", "!@/###/#.@@.#/##..##/+++/+...+"),
        new Motif("折扇", "!#+.#.+#/.#@.@#./#####/@@/++"),
        new Motif("天平", "!@/##@@@##/#..#..#/@..#..@/#..#..#/###"),
        new Motif("齿轮", ".@@./+####+/#....#/#....#/+####+/.@@."),
        new Motif("纸飞机", "!..@../.#@#./##@##/#.#.#/.#.#./.+.+."),
        new Motif("双月", ".#...#./@#...#@/#.....#/@#...#@/.#...#."),
        new Motif("长阶", "##...../#@#..../..##.../...@#../...###./.....@@"),

        new Motif("灯笼", "!++/####/@.##.@/@.##.@/####/+/+"),
        new Motif("迷宫", "###.##/@...@./#.###./#...#./##.###"),
        new Motif("星轨", "#...##/@...#./..@@../.#...@/##...#"),
        new Motif("山门", "!##...##/@#####@/#.....#/@.....@/++...++"),
        new Motif("飞燕", "!+.....+/.#...#./.@@.@@./..###../#.#/++..++"),
        new Motif("小树", "!@/###/#@@@#/##.##/++...++/@/##"),
        new Motif("双桨", ".@..@./##..##/.#..#./.+##+./.#..#./##..##"),
        new Motif("秋千", "!#####/@...@/#...#/#...#/@@@/++"),

        new Motif("雪花", "!.#.#./#.@.#/.###./#@@@#/.###./+...+"),
        new Motif("小鹿", "!#...#/@.#.@/.###./@@.@@/#.#/+++"),
        new Motif("小岛", "###..+./#@#..#./.....@./.@...../.#..#@#/.+..###"),
        new Motif("书卷", "##..##/@.##.@/#....#/#.##.#/@@..@@"),
        new Motif("弯弓", "!..@../.@.#./@...#/#...#/.#.##/..@../++..."),
        new Motif("手风琴", "#.#.#/@@@@@/#.#.#/#####/+...+"),
        new Motif("彩虹", "!###/#...#/@.##.@/#.@.@.#/+.###.+"),
        new Motif("路标", "!.###.../@@@@#../.###.../@/..####./..#@@@#/..++...")
    };

    static String[] names() {
        String[] names = new String[MOTIFS.length];
        for (int i = 0; i < names.length; i++) names[i] = MOTIFS[i].name;
        return names;
    }

    // Coordinates in the main field are half-tile steps. A brick occupies a
    // two-by-two square. Convert to actual board units only when placing it.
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

    static Round.Place[] build(Random rng, int pattern, boolean sidePiles) {
        return build(rng, pattern, sidePiles, Deal.TOTAL);
    }

    private static Round.Place[] build(Random rng, int pattern, boolean sidePiles, int count) {
        Motif motif = MOTIFS[pattern];
        int piles = 2 + rng.nextInt(3);
        int sideCount = 38 + rng.nextInt(16);
        boolean columns = motif.aligned && rng.nextBoolean();
        List<Cell> core = new ArrayList<>();
        int slopeX = rng.nextInt(5) - 2, slopeY = rng.nextInt(5) - 2;
        for (int r = 0; r < motif.rows.length; r++) {
            String row = motif.rows[r];
            for (int c = 0; c < row.length(); c++) {
                char cell = row.charAt(c);
                if (cell == '.') continue;
                int x = 2 * c + 1 - row.length();
                int y = 2 * r + 1 - motif.rows.length;
                int weight = cell == '+' ? 18 + rng.nextInt(18)
                        : (cell == '@' ? 192 : 63) + x * slopeX + y * slopeY + rng.nextInt(32);
                core.add(columns ? new Cell(y, x, weight) : new Cell(x, y, weight));
            }
        }

        // The shape is the destination. Bridge outwards from it to a continuous
        // opening, keeping every other course on the same half-tile lattice.
        List<Cell> surface = fillSurface(core, rng);
        List<Cell> second = bridges(surface);
        crossSeams(surface, second, rng);
        List<Cell> shoulders = shoulders(surface, core, rng);
        List<Cell> inner = bridges(core);
        List<List<Cell>> floors = new ArrayList<>();
        floors.add(surface);
        floors.add(second);
        floors.add(shoulders);
        floors.add(inner);
        floors.add(core);

        // Deep layers cannot widen the shape again.
        List<Cell> footprint = footprint(core, inner);
        int budget = count - sideCount;
        for (List<Cell> floor : floors) budget -= floor.size();
        int breadth = (core.size() + inner.size()) / 2;
        for (int left = budget; left > 0; ) {
            int width = Math.max(5, (int) Math.round(breadth * Math.sqrt((double) left / budget)));
            List<Cell> floor = course(floors, footprint, Math.min(left, width), rng);
            floors.add(floor);
            left -= floor.size();
        }

        boolean transpose = columns ^ (!motif.upright && rng.nextBoolean());
        int mirrorX = rng.nextBoolean() ? 1 : -1;
        int mirrorY = motif.upright || rng.nextBoolean() ? 1 : -1;
        List<Round.Place> result = new ArrayList<>(count);
        for (int level = floors.size() - 1; level >= 0; level--) {
            for (Cell c : floors.get(level))
                result.add(new Round.Place((transpose ? c.y : c.x) * mirrorX * HALF,
                        (transpose ? c.x : c.y) * mirrorY * HALF, floors.size() - 1 - level, 0));
        }
        fans(result, rng, piles, sideCount, sidePiles);
        return centred(result);
    }

    /** Cut a continuous slice through a new arrangement of this motif. Keeping consecutive
     * courses prevents losing the offset layer between two aligned cards. */
    static Round.Place[] shuffle(Round b, Random rng, boolean sidePiles) {
        Round.Place[] field = build(rng, b.pattern, sidePiles, Math.max(b.total(), Deal.TOTAL));
        int main = 0;
        while (main < field.length && field[main].pile == 0) main++;
        int fans = b.remaining() < 36 ? 0
                : Math.round(b.remaining() * (field.length - main) / (float) field.length);
        int count = b.remaining() - fans;
        // At midgame start below the wide opening, and at endgame retain the
        // named core itself. Never punch random holes in the middle of a stack.
        int end = main;
        int drop = Math.min(4, (main - count) * 5 / main);
        while (drop-- > 0) {
            int next = end - 1;
            while (next > 0 && field[next - 1].layer == field[end - 1].layer) next--;
            if (next < count) break;
            end = next;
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

    // Extend each row around the core on its own grid. Isolated openings reveal
    // two halves of the next row, never empty ground between islands of tiles.
    private static List<Cell> fillSurface(List<Cell> core, Random rng) {
        int end = (core.get(0).y & 1) == 0 ? REACH : REACH - 1;
        List<Cell> surface = new ArrayList<>(core);
        List<Cell> extra = new ArrayList<>();
        for (int y = -end; y <= end; y += 2) {
            int right = REACH - rng.nextInt(2);
            for (Cell c : core) if (c.y == y) {
                right = REACH - (c.x & 1);
                break;
            }
            for (int x = -right; x <= right; x += 2) {
                if (contains(core, x, y)) continue;
                Cell c = new Cell(x, y, 1);
                c.priority = rng.nextInt(100);
                if (Math.abs(y) == end && Math.abs(x) == right) c.priority += 60;
                else if (Math.abs(x) == right) c.priority -= 20;
                extra.add(c);
            }
        }
        int missing = core.size() + extra.size() - (5 * (end + 1) + rng.nextInt(4));
        Collections.sort(extra, PRIORITY);
        List<Cell> gaps = new ArrayList<>();
        for (Cell c : extra) {
            boolean clear = gaps.size() < missing;
            for (Cell gap : gaps) if (Math.abs(c.x - gap.x) + Math.abs(c.y - gap.y) <= 3)
                clear = false;
            if (clear) gaps.add(c);
            else surface.add(c);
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

    private static List<Cell> shoulders(List<Cell> surface, List<Cell> core, Random rng) {
        List<Cell> extra = new ArrayList<>();
        for (Cell c : surface) {
            if (contains(core, c.x, c.y)) continue;
            int distance = Integer.MAX_VALUE;
            for (Cell near : core) distance = Math.min(distance, Math.abs(c.x - near.x) + Math.abs(c.y - near.y));
            c.priority = rng.nextInt(5) - 2 * distance;
            extra.add(c);
        }
        Collections.sort(extra, PRIORITY);
        List<Cell> middle = new ArrayList<>(core);
        middle.addAll(extra.subList(0, (extra.size() + 1) / 2));
        return middle;
    }

    // Each entry represents one quarter of a face, carrying the local depth
    // preference. A legal inner position has all four quarters inside the roof.
    private static List<Cell> footprint(List<Cell> surface, List<Cell> second) {
        int[][] roof = new int[2 * REACH + 2][2 * REACH + 2];
        for (Cell c : second) mark(roof, c);
        for (Cell c : surface) mark(roof, c);
        List<Cell> cells = new ArrayList<>();
        for (int y = 0; y <= 2 * REACH; y++) for (int x = 0; x <= 2 * REACH; x++) {
            int a = roof[y][x], b = roof[y][x + 1], c = roof[y + 1][x], d = roof[y + 1][x + 1];
            if (a > 0 && b > 0 && c > 0 && d > 0)
                cells.add(new Cell(x - REACH, y - REACH, (a + b + c + d) / 4));
        }
        return cells;
    }

    private static void mark(int[][] roof, Cell cell) {
        int x = cell.x + REACH, y = cell.y + REACH;
        roof[y][x] = roof[y][x + 1] = roof[y + 1][x] = roof[y + 1][x + 1] = cell.weight;
    }

    private static boolean contains(List<Cell> floor, int x, int y) {
        return find(floor, x, y) != null;
    }

    private static Cell find(List<Cell> floor, int x, int y) {
        for (Cell c : floor) if (c.x == x && c.y == y) return c;
        return null;
    }

    private static boolean fits(List<Cell> floor, Cell cell) {
        for (Cell c : floor)
            if (Math.abs(c.x - cell.x) < 2 && Math.abs(c.y - cell.y) < 2) return false;
        return true;
    }

    // Grow each course from real contacts with the one immediately above it.
    // A returning course can line up with the one two levels above.
    private static List<Cell> course(List<List<Cell>> floors, List<Cell> footprint, int limit, Random rng) {
        int level = floors.size();
        List<Cell> upper = floors.get(level - 1);
        int direction = rng.nextInt(4);
        int returnBias = rng.nextBoolean() ? 85 : -110;
        List<Cell> choices = new ArrayList<>();
        for (Cell site : footprint) {
            int x = site.x, y = site.y;
            int quarters = 0;
            boolean alongRow = false, alongColumn = false;
            for (Cell u : upper) {
                int dx = Math.abs(x - u.x), dy = Math.abs(y - u.y);
                if (dx >= 2 || dy >= 2) continue;
                if (dx == 0 && dy == 0) { quarters = 0; break; }
                quarters += (2 - dx) * (2 - dy);
                alongRow |= dy == 0;
                alongColumn |= dx == 0;
            }
            if (quarters < 2) continue;
            boolean along = direction == 0 ? alongRow : direction == 1 ? alongColumn
                    : direction == 2 ? !alongRow && !alongColumn : (y < 0 ? alongRow : alongColumn);
            int repeat = contains(floors.get(level - 2), x, y) ? returnBias : 0;
            site.priority = repeat + site.weight + 12 * quarters + (along ? 44 : 0) + rng.nextInt(45);
            choices.add(site);
        }
        Collections.sort(choices, PRIORITY);
        List<Cell> floor = new ArrayList<>();
        for (Cell c : choices) {
            if (floor.size() == limit) break;
            if (fits(floor, c)) floor.add(c);
        }
        if (floor.isEmpty()) throw new IllegalStateException("No supporting tile");
        return floor;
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

    private static final class Fan {
        final int x, y, spread;
        final boolean vertical;
        Fan(int x, int y, boolean vertical, int spread) {
            this.x = x; this.y = y; this.vertical = vertical; this.spread = spread;
        }
    }

    private static void fans(List<Round.Place> places, Random rng, int count, int cards, boolean sidePiles) {
        Bounds b = new Bounds(places);
        List<Fan> fans = new ArrayList<>();
        // Use vacant corners only if the entire moving fan will fit.
        int mx = (b.left + b.right) / 2, my = (b.top + b.bottom) / 2;
        for (int x = mx - 68; x <= mx + 68; x += 136) {
            for (int y = my - 72; y <= my + 72; y += 144) {
                boolean vertical = rng.nextBoolean();
                int spread = 14;
                boolean clear = true;
                for (Round.Place p : places) if (Math.abs(p.x - x) < UNIT + (vertical ? 0 : spread)
                        && Math.abs(p.y - y) < UNIT + (vertical ? spread : 0)) {
                    clear = false; break;
                }
                if (clear) fans.add(new Fan(x, y, vertical, spread));
            }
        }
        if (fans.size() >= count && rng.nextInt(3) == 0) {
            Collections.shuffle(fans, rng);
        } else {
            fans.clear();
            // Fit a single bank, opposite banks, or an asymmetric split around the
            // actual footprint. Wide motifs get banks above or below, narrow ones
            // can also put them along the left and right edges.
            boolean vertical = b.right - b.left <= 132 && rng.nextBoolean();
            int span = vertical ? b.right - b.left : b.bottom - b.top;
            boolean split = span <= (vertical ? 108 : 132) && rng.nextBoolean();
            int first = split ? 1 + rng.nextInt(count - 1) : count;
            int side = rng.nextBoolean() ? -1 : 1;
            bank(fans, b, vertical, side, first, rng);
            if (split) bank(fans, b, vertical, -side, count - first, rng);
        }
        for (int i = 0; i < count; i++) {
            Fan f = fans.get(i);
            if (sidePiles) {
                // Rotate and translate whole piles without spending another
                // random draw or changing the overlaps within each pile.
                boolean left = (i % 2 == 0) == (fans.get(0).y <= my);
                int x = left ? b.left - UNIT - 4 : b.right + UNIT + 4;
                int y = my + (i >= 2 ? 36 : i + 2 < count ? -36 : 0);
                f = new Fan(x, y, true, f.spread);
            }
            int n = cards / (count - i);
            if (i + 1 < count) n += rng.nextInt(5) - 2;
            cards -= n;
            int direction = rng.nextBoolean() ? 1 : -1;
            // Distribute the spread in one- or two-unit steps, including long fans.
            int span = Math.min(2 * f.spread, 2 * (n - 1));
            for (int layer = 0; layer < n; layer++) {
                int d = direction * (span * layer / (n - 1) - span / 2);
                places.add(new Round.Place(f.x + (f.vertical ? 0 : d), f.y + (f.vertical ? d : 0), layer, i + 1));
            }
        }
    }

    private static void bank(List<Fan> fans, Bounds b, boolean vertical, int side, int n, Random rng) {
        int edge = vertical ? (side < 0 ? b.left : b.right) : (side < 0 ? b.top : b.bottom);
        edge += side * (UNIT + 6);
        int middle = vertical ? (b.top + b.bottom) / 2 : (b.left + b.right) / 2;
        int spacing = n == 4 ? 44 : n == 3 ? 48 + rng.nextInt(13) : 60 + rng.nextInt(61);
        if (n == 1) middle += (rng.nextInt(3) - 1) * 45;
        // Longer fans use the spare space of a one- or two-pile bank.
        int room = Math.min(16, (spacing - UNIT - 4) / 2);
        int spread = n >= 3 ? room : room - rng.nextInt(3);
        for (int i = 0; i < n; i++) {
            int pos = middle + (2 * i - n + 1) * spacing / 2;
            fans.add(vertical ? new Fan(edge, pos, true, spread) : new Fan(pos, edge, false, spread));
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
