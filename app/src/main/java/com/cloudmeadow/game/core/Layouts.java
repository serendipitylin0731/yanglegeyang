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
        new Motif("棋盘", "@.#.@/.#.#./#.@.#/.#.#./@.#.@"),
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
        final int x, y, row, weight;
        int height = 1;
        Column(int x, int y, int row, int weight) {
            this.x = x; this.y = y; this.row = row; this.weight = weight;
        }
    }

    private Layouts() {}

    static Round.Place[] build(Random rng, int pattern) {
        Motif motif = MOTIFS[pattern];
        int piles = 2 + rng.nextInt(3);
        int sideCount = 38 + rng.nextInt(16);
        List<Column> columns = new ArrayList<>();
        int slopeX = rng.nextInt(5) - 2, slopeY = rng.nextInt(5) - 2;
        for (int r = 0; r < motif.rows.length; r++) {
            String row = motif.rows[r];
            for (int c = 0; c < row.length(); c++) {
                char cell = row.charAt(c);
                if (cell == '.') continue;
                int x = (2 * c + 1 - row.length()) * UNIT / 2;
                int y = (2 * r + 1 - motif.rows.length) * UNIT / 2;
                int weight = cell == '+' ? 18 + rng.nextInt(18)
                        : (cell == '@' ? 168 : 72) + (x * slopeX + y * slopeY) / 12 + rng.nextInt(32);
                columns.add(new Column(x, y, r, weight));
            }
        }
        // Divide the exact budget among the deep cores, stairs and short shelves.
        // Their different heights change the outline again during play.
        int mainCount = Deal.TOTAL - sideCount;
        int depth = 1;
        for (int i = columns.size(); i < mainCount; i++) {
            Column best = columns.get(0);
            for (Column c : columns)
                if (c.weight * best.height > best.weight * c.height) best = c;
            depth = Math.max(depth, ++best.height);
        }

        boolean transpose = !motif.upright && rng.nextBoolean();
        int mirrorX = rng.nextBoolean() ? 1 : -1;
        int mirrorY = motif.upright || rng.nextBoolean() ? 1 : -1;
        int run = 3 + rng.nextInt(3);
        // Neighbouring rows can be offset by half a tile. Quarter, three-eighth
        // and half-tile steps keep a crossing at least 3 units wide.
        int stepX = 6 + 3 * rng.nextInt(3), stepY = 5 + rng.nextInt(8);
        int phase = rng.nextInt(2), mode = rng.nextInt(6);
        List<Round.Place> result = new ArrayList<>(Deal.TOTAL);
        for (int level = depth - 1; level >= 0; level--) {
            // Repeat positions to form the towers. At each landing change the offset
            // of an entire row at once, never of one card within that row. Each card
            // underneath still overlaps its predecessor by at least half in each axis.
            int landing = (level + run - 1) / run;
            int odd = landing % 2;
            int dy = mode == 0 || mode == 3 ? 0 : mode == 5 ? landing / 2 % 2 : odd;
            for (Column c : columns) if (level < c.height) {
                int alternating = (c.row + phase) % 2;
                int dx;
                switch (mode) {
                    case 0: dx = odd * stepX; break;                 // horizontal stairs
                    case 1: dx = 0; break;                           // vertical stairs
                    case 2: dx = odd * stepX; break;                 // diagonal stairs
                    case 3: dx = odd * (alternating == 0 ? 4 : stepX); break;
                    case 4: dx = odd * alternating * stepX; break;   // interlocking rows
                    default: dx = (landing + 1) / 2 % 2 * stepX;    // four-way turn
                }
                int x = c.x + dx, y = c.y + dy * stepY;
                result.add(new Round.Place((transpose ? y : x) * mirrorX, (transpose ? x : y) * mirrorY,
                        depth - 1 - level, 0));
            }
        }
        fans(result, rng, piles, sideCount);
        return centred(result);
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
        final int x, y;
        final boolean vertical;
        Fan(int x, int y, boolean vertical) {
            this.x = x; this.y = y; this.vertical = vertical;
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
                if (clear) fans.add(new Fan(x, y, rng.nextBoolean()));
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
            int spread = 4 + rng.nextInt(3), direction = rng.nextBoolean() ? 1 : -1;
            for (int layer = 0; layer < n; layer++) {
                int d = direction * (2 * spread * layer / (n - 1) - spread);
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
        for (int i = 0; i < n; i++) {
            int pos = middle + (2 * i - n + 1) * spacing / 2;
            fans.add(vertical ? new Fan(edge, pos, true) : new Fan(pos, edge, false));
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
