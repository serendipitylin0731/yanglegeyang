package com.cloudmeadow.game.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static com.cloudmeadow.game.core.Round.UNIT;

/** The motif is the playable surface, not a score field sampled on every floor.
 * Rows are centred independently. @ marks a deep column, # a normal column, and
 * + a shallow ledge. A dot is empty. A slash moves down one tile. */
final class Layouts {
    private static final class Motif {
        final String name;
        final String[] rows;
        final boolean upright;
        Motif(String name, String plan) {
            this.name = name;
            upright = plan.startsWith("!");
            rows = (upright ? plan.substring(1) : plan).split("/");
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

    private static final class Column {
        final int x, y, weight;
        int height = 1;
        Column(int x, int y, int weight) {
            this.x = x; this.y = y; this.weight = weight;
        }
    }

    private Layouts() {}

    static Round.Place[] build(Random rng, int pattern) {
        Motif motif = MOTIFS[pattern];
        int piles = 2 + rng.nextInt(3);
        int sideCount = 38 + rng.nextInt(16);
        List<Column> surface = new ArrayList<>();
        int slopeX = rng.nextInt(5) - 2, slopeY = rng.nextInt(5) - 2;
        for (int r = 0; r < motif.rows.length; r++) {
            String row = motif.rows[r];
            for (int c = 0; c < row.length(); c++) {
                char cell = row.charAt(c);
                if (cell == '.') continue;
                int x = (2 * c + 1 - row.length()) * UNIT / 2;
                int y = (2 * r + 1 - motif.rows.length) * UNIT / 2;
                int weight = cell == '+' ? 18 + rng.nextInt(18)
                        : (cell == '@' ? 192 : 63) + (x * slopeX + y * slopeY) / 12 + rng.nextInt(32);
                surface.add(new Column(x, y, weight));
            }
        }

        List<Column> steps = terrace(surface, rng);
        List<Column> columns = new ArrayList<>(surface);
        columns.addAll(steps);
        // Divide the exact budget among the towers, stepped regions and shallow edges.
        int mainCount = Deal.TOTAL - sideCount;
        for (int i = columns.size(); i < mainCount; i++) {
            Column best = columns.get(0);
            for (Column c : columns)
                if (c.weight * best.height > best.weight * c.height) best = c;
            best.height++;
        }

        // The two footprints interleave. Aligned runs hide their own successors,
        // while a landing can bridge several different columns on the next floor.
        List<List<Column>> floors = new ArrayList<>();
        int left = mainCount - stack(floors, surface, 1);
        while (left > 0) {
            left -= stack(floors, steps, 3 + rng.nextInt(3));
            left -= stack(floors, surface, 4 + rng.nextInt(3));
        }
        boolean transpose = !motif.upright && rng.nextBoolean();
        int mirrorX = rng.nextBoolean() ? 1 : -1;
        int mirrorY = motif.upright || rng.nextBoolean() ? 1 : -1;
        List<Round.Place> result = new ArrayList<>(Deal.TOTAL);
        for (int level = floors.size() - 1; level >= 0; level--) {
            for (Column c : floors.get(level))
                result.add(new Round.Place((transpose ? c.y : c.x) * mirrorX, (transpose ? c.x : c.y) * mirrorY,
                        floors.size() - 1 - level, 0));
        }
        fans(result, rng, piles, sideCount);
        return centred(result);
    }

    // A narrow step shows the rim. A wider step fits only under a complete seam.
    private static final int RIM = UNIT / 12;

    private static List<Column> terrace(List<Column> surface, Random rng) {
        int half = UNIT / 2, reach = 3 * UNIT;
        List<Column> seams = new ArrayList<>();
        for (int y = -reach; y <= reach; y += half) {
            for (int x = -reach; x <= reach; x += half) {
                int area = 0, count = 0, weight = 0;
                for (Column top : surface) {
                    int w = UNIT - Math.abs(x - top.x), h = UNIT - Math.abs(y - top.y);
                    if (w <= 0 || h <= 0) continue;
                    area += w * h;
                    weight += w * h * top.weight;
                    count++;
                }
                // The surface cards are disjoint. Their intersections exactly
                // partition the lower face at a two-, three- or four-way seam.
                if (count > 1 && area == UNIT * UNIT)
                    seams.add(new Column(x, y, weight / area));
            }
        }

        List<Column> steps = new ArrayList<>();
        Collections.shuffle(seams, rng);
        int limit = 2 + rng.nextInt(surface.size() / 2);
        for (Column seam : seams) {
            if (fits(steps, seam.x, seam.y)) steps.add(seam);
            if (steps.size() == limit) break;
        }

        // Outside a seam, follow the contour of the top layer rather than
        // extending it by half a tile. Neighbouring rows can step independently.
        int direction = rng.nextInt(4), mode = rng.nextInt(4);
        List<Column> anchors = new ArrayList<>(surface);
        Collections.shuffle(anchors, rng);
        for (Column top : anchors) {
            int start = direction;
            if (mode == 1 && top.y < 0) start += 2;
            if (mode == 2 && top.x < 0) start += 2;
            if (mode == 3) start += rng.nextInt(4);
            for (int i = 0; i < 4; i++) {
                int side = (start + i) % 4;
                int x = top.x + (side == 0 ? RIM : side == 2 ? -RIM : 0);
                int y = top.y + (side == 1 ? RIM : side == 3 ? -RIM : 0);
                if (!fits(steps, x, y)) continue;
                steps.add(new Column(x, y, top.weight * 2 / 3));
                break;
            }
        }
        return steps;
    }

    private static boolean fits(List<Column> placed, int x, int y) {
        for (Column p : placed)
            if (Math.abs(p.x - x) < UNIT && Math.abs(p.y - y) < UNIT) return false;
        return true;
    }

    private static int stack(List<List<Column>> floors, List<Column> columns, int run) {
        int used = 0;
        for (int i = 0; i < run; i++) {
            List<Column> floor = new ArrayList<>();
            for (Column c : columns) if (c.height > 0) {
                floor.add(c);
                c.height--;
            }
            if (floor.isEmpty()) break;
            used += floor.size();
            floors.add(floor);
        }
        return used;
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

    private static void fans(List<Round.Place> places, Random rng, int count, int cards) {
        Bounds b = new Bounds(places);
        List<Fan> fans = new ArrayList<>();
        // Use vacant corners only if the entire moving fan will fit.
        int mx = (b.left + b.right) / 2, my = (b.top + b.bottom) / 2;
        for (int x = mx - 72; x <= mx + 72; x += 144) {
            for (int y = my - 72; y <= my + 72; y += 144) {
                boolean clear = true;
                for (Round.Place p : places) if (Math.abs(p.x - x) < 32 && Math.abs(p.y - y) < 32) {
                    clear = false; break;
                }
                if (clear) fans.add(new Fan(x, y, rng.nextBoolean(), 4 + rng.nextInt(3)));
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
            int n = cards / (count - i);
            if (i + 1 < count) n += rng.nextInt(5) - 2;
            cards -= n;
            int direction = rng.nextBoolean() ? 1 : -1;
            // Cap each step even in a short fan. Neighbouring cards always
            // overlap by at least 11/12, whatever the space left around the board.
            int ticks = Math.min(2 * f.spread / RIM, n - 1);
            for (int layer = 0; layer < n; layer++) {
                int d = direction * (RIM * (ticks * layer / (n - 1)) - RIM * ticks / 2);
                places.add(new Round.Place(f.x + (f.vertical ? 0 : d), f.y + (f.vertical ? d : 0), layer, i + 1));
            }
        }
    }

    private static void bank(List<Fan> fans, Bounds b, boolean vertical, int side, int n, Random rng) {
        int edge = vertical ? (side < 0 ? b.left : b.right) : (side < 0 ? b.top : b.bottom);
        edge += side * (UNIT + 6);
        int middle = vertical ? (b.top + b.bottom) / 2 : (b.left + b.right) / 2;
        int spacing = n == 4 ? 40 : n == 3 ? 48 + rng.nextInt(13) : 60 + rng.nextInt(61);
        if (n == 1) middle += (rng.nextInt(3) - 1) * 45;
        // Longer fans use the spare space of a one- or two-pile bank.
        int room = Math.min(16, (spacing - UNIT - 2) / 2);
        int spread = room - rng.nextInt(3);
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
