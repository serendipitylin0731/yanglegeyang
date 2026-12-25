package com.cloudmeadow.game;

import android.graphics.Path;

import com.cloudmeadow.game.core.Deal;
import com.cloudmeadow.game.core.Player;
import com.cloudmeadow.game.core.Round;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.cloudmeadow.game.Ink.*;
import static com.cloudmeadow.game.MeadowView.Page.*;
import static com.cloudmeadow.game.MeadowView.Popup.*;

final class BoardScene {
    private final MeadowView v;
    private final Ink u;
    private final Art art;
    private final Player p;
    private final Path path = new Path();
    private static final float SLOT = 49;
    private static final String[] TOOL_NAMES = {"移出", "撤回", "洗牌"};
    private float step, mid, trayY, reserveY;
    private Round.Place measured;
    private int[][] joins;
    private ShuffleMotion shuffle;
    private float pitch, fieldY;
    private float boardColumns, boardRows;
    private float flyX, flyY;
    private int flyAt;
    private long flyStart, start;
    private boolean match;
    private List<Integer> flying;

    BoardScene(MeadowView view) { v = view; u = v.u; art = v.art; p = v.p; }
    void newRound() {
        flying = null;
        start = android.os.SystemClock.uptimeMillis();
        shuffle = null;
    }

    private float x(Round.Place place) { return CX + place.x * pitch / Round.UNIT; }
    private float y(Round.Place place) { return fieldY + place.y * pitch / Round.UNIT; }
    private float slot(int i) { return CX + (i - 3) * SLOT; }
    float messageY() { return reserveY; }

    void draw() {
        Round b = p.active();
        if (b == null) return;
        float h = v.h;
        float toolsY = h - Math.min(64, h * .083f);
        trayY = toolsY - Math.min(100, h * .132f);
        reserveY = trayY - 70;
        float end = reserveY - 28;
        float top = 93;
        // Size the whole original footprint once. Removing an outside pile must
        // never move the remaining tap targets or change their size.
        if (measured != b.place(0)) {
            int halfWidth = 0, halfHeight = 0;
            for (int i = 0; i < b.total(); i++) {
                halfWidth = Math.max(halfWidth, Math.abs(b.place(i).x));
                halfHeight = Math.max(halfHeight, Math.abs(b.place(i).y));
            }
            boardColumns = 1 + 2f * halfWidth / Round.UNIT;
            boardRows = 1.16f + 2f * halfHeight / Round.UNIT;
            joins = bottomJoins(b);
            measured = b.place(0);
        }
        step = Math.min(54, Math.min((WIDTH - 16) / boardColumns, (end - top) / boardRows));
        mid = (top + end) / 2;
        header(b);
        if (shuffle != null && (p.reducedMotion || shuffle.finished(v.now))) shuffle = null;
        if (shuffle == null) layout(b);
        else {
            shuffle.draw(this, b, v.now, step, mid, Math.min(WIDTH, end - top) * .373f);
            v.animateFrame();
        }
        reserve(b);
        tray(b);
        tools(b, toolsY);
        if (b.full() || shuffle != null) v.targets.clear();
        if (b.full() && flying == null && v.modal != REDEAL) result(b);
    }

    private void header(Round b) {
        v.icon("home", "回到牧场，保留本局", 39, 36, "house", () -> v.show(HOME));
        v.icon("settings", "设置和新开一局", WIDTH - 39, 36, "gear", () -> v.popup(SETTINGS));
        u.outline(b.difficulty.label + " · " + Deal.PATTERNS[b.pattern], CX, 28, 27, BROWN, CREAM, 5);
        float y = 65;
        u.box(CX, y + 2, 185, 23, 12, SHADOW);
        u.box(CX, y, 185, 23, 12, CREAM);
        u.border(CX, y, 185, 23, 12, 0xff6a5838, 1.8f);
        u.box(CX, y, 177, 16, 9, 0xffdceab1);
        float w = Math.max(0, 177f * b.cleared() / b.total());
        if (w > 0) u.box(CX - 88.5f + w / 2, y, w, 16, 8, 0xff84d267);
        u.strong(b.cleared() + " / " + b.total(), CX, y, 13.5f, 0xff444828);
        u.image(art.skin(p.buddy), CX - 96, y - 4, 46);
        u.icon("gift", CX + 96, y - 2, 33);
        v.target("progress", "已消除 " + b.cleared() + " 张，共 " + b.total() + " 张。" + b.difficulty.label + "难度，查看玩法",
                CX, 48, 235, 79, () -> v.popup(HELP));
    }

    void card(int type, float x, float y, float width) {
        card(type, x, y, width, false);
    }

    private void card(int type, float x, float y, float width, boolean covered) {
        float center = y + width * .0625f;
        u.image(art.block, x, center, width, width * 1.125f, 255);
        artwork(type, x, y, width * .89f);
        if (covered) u.image(art.shade, x, center, width, width * 1.125f, 255);
    }

    // Neighbours depend only on position. Test presence at draw time so
    // picking and undoing immediately update the edge, in either paint order.
    private static int[][] bottomJoins(Round b) {
        int[][] result = new int[b.total()][];
        int[] ids = new int[b.total()];
        for (int i = 0; i < b.total(); i++) {
            Round.Place p = b.place(i);
            int n = 0;
            for (int j = 0; j < b.total(); j++) {
                Round.Place q = b.place(j);
                if (p.pile == q.pile && p.layer == q.layer && q.y == p.y + Round.UNIT
                        && Math.abs(q.x - p.x) < Round.UNIT) ids[n++] = j;
            }
            result[i] = Arrays.copyOf(ids, n);
        }
        return result;
    }

    private void placedTile(Round b, int id, float cx, float cy, boolean open) {
        // Equal-width neighbours can join only from the left or the right.
        // What remains between them is the visible part of this tile's lip.
        int left = 0, right = Round.UNIT;
        for (int j : joins[id]) if (b.present(j)) {
            int dx = b.place(j).x - b.place(id).x;
            if (dx <= 0) left = Math.max(left, dx + Round.UNIT);
            else right = Math.min(right, dx);
        }
        boardTile(b.face(id), cx, cy, pitch, open ? 0 : 255, left, right);
    }

    void boardTile(int type, float x, float y, float size, int shadeAlpha, int left, int right) {
        // Both surfaces fit the same square. A lip never projects into the
        // next hitbox, including when a different layer touches this one.
        boolean joined = left > 0 || right < Round.UNIT;
        u.square(joined ? art.boardFace : art.boardBlock, x, y, size, 255);
        if (joined && left < right) {
            float x0 = x - size / 2;
            u.c.save();
            u.c.clipRect(x0 + size * left / Round.UNIT, y - size / 2,
                    x0 + size * right / Round.UNIT, y + size / 2);
            u.square(art.boardBlock, x, y, size, 255);
            u.c.restore();
        }
        // Keep the icon anchored when a neighbour is removed or restored.
        artwork(type, x, y - size / 36f, size * .84f);
        if (shadeAlpha > 0) u.square(art.shade, x, y, size, shadeAlpha);
    }

    private void artwork(int type, float x, float y, float side) {
        if (type >= art.baseTiles()) u.image(art.tile(type), x, y, side * .80f);
        else {
            // Built-in files have an extra transparent strip below the square.
            u.image(art.tile(type), x, y + side * .0625f, side, side * 1.125f, 255);
        }
    }

    private void layout(Round b) {
        long dt = v.now - start;
        pitch = step;
        fieldY = mid;
        if (dt < 300 && !p.reducedMotion) {
            float t = 1 - Math.max(0, dt / 300f);
            pitch *= 1 - .10f * t * t;
            fieldY -= 25 * t * t;
            v.animateFrame();
        }
        int[] left = new int[5];
        for (int i = 0; i < b.total(); i++) if (b.present(i)) left[b.place(i).pile]++;
        // The same square determines occlusion, paint and the actual tap target.
        for (int i = 0; i < b.total(); i++) if (b.present(i)) {
            Round.Place pt = b.place(i);
            float cx = x(pt), cy = y(pt);
            boolean open = b.exposed(i);
            placedTile(b, i, cx, cy, open);
            if (!open) continue;
            if (pt.pile != 0 && left[pt.pile] > 1) {
                u.badge(Integer.toString(left[pt.pile]), cx + (cx < CX ? -1 : 1) * pitch * .37f,
                        cy - .42f * pitch, 9.1f, 0xff53754a);
            }
            final int id = i;
            v.target("tile-" + id, art.tileName(b.face(i)) + (pt.pile > 0 ? "，牌堆剩余 " + left[pt.pile] + " 张" : ""),
                    cx, cy, pitch, pitch, () -> pick(id, cx, cy));
        }
    }

    void blockedAt(float x, float y) {
        if (shuffle != null) return;
        Round b = p.active();
        for (int id = b.total() - 1; id >= 0; id--) if (b.present(id)) {
            Round.Place place = b.place(id);
            float dx = x - x(place), dy = y - y(place), half = pitch / 2;
            if (dx >= -half && dx < half && dy >= -half && dy < half) {
                if (!b.exposed(id)) v.note("先拿走压在上面的砖块");
                return;
            }
        }
    }

    private void reserve(Round b) {
        if (b.parked.isEmpty()) {
            String hint;
            int n = b.slots.size();
            if (n >= 6) hint = "只剩一格，留意能凑成三张的牌";
            else if (n == 5) hint = "还剩两格";
            else if (b.cleared() < 9) hint = "点亮色砖块，凑齐 3 张相同的就消除";
            else hint = "还差 " + (b.total() - b.cleared()) / 3 + " 组";
            int text = n >= 5 ? 0xff96402c : 0xff516238;
            u.box(CX, reserveY + 4, Math.min(337, hint.length() * 14 + 36), 31, 16,
                    n >= 5 ? 0xffffe3b0 : 0x94f8ffdb);
            u.strong(hint, CX, reserveY + 4, 14, text);
        } else {
            u.box(CX, reserveY - 2, 247, 54, 18, 0xb8f7ffdc);
            u.strong("暂存", CX - 82, reserveY - 3, 16, PINE);
            int[] height = new int[Round.COLUMNS];
            for (int id : b.parked) height[b.column(id)]++;
            for (int id : b.parked) {
                int col = b.column(id);
                boolean top = b.topOfReserve(id);
                float x = CX + 26 + (col - 1) * 53, y = reserveY - 5;
                card(b.face(id), x - (top ? 0 : 5), y + (top ? 0 : 3), 43, !top);
                if (!top) continue;
                boolean stacked = height[col] > 1;
                if (stacked) u.badge("2", x + 16, y - 15, 8.8f, PINE);
                v.target("park-" + id, "取回" + art.tileName(b.face(id)) + (stacked ? "，下方还有一张" : ""),
                        x, y + 2.5f, 43, 48, () -> pick(id, x, y));
            }
        }
    }

    private void pick(int id, float fromX, float fromY) {
        Round b = p.active();
        if (!p.canContinue() || shuffle != null) return;
        int insert = b.insertAt(id);
        ArrayList<Integer> copy = new ArrayList<>(b.slots);
        if (!p.pick(id)) return;
        v.changed();
        copy.add(insert, id);
        match = b.slots.size() < copy.size();
        flyStart = android.os.SystemClock.uptimeMillis();
        // Any previous flight has already been committed to the model, so quick taps are safe.
        flying = p.reducedMotion ? null : copy;
        flyX = fromX; flyY = fromY; flyAt = insert;
        v.sound(b.won() ? Sounds.WIN : b.full() ? Sounds.WARNING : match ? Sounds.MATCH : Sounds.PICK);
        if (b.full() || b.won()) v.checkpoint();
        else v.save();
        if (b.won()) {
            v.postDelayed(() -> {
                if (p.active() == b && v.page == GAME) v.rewards();
            }, p.reducedMotion ? 0 : 360);
        }
    }

    private void slotFrame(float cy, boolean danger) {
        u.box(CX, cy+6, 367, 73, 17, 0x44574024);
        u.face(CX, cy, 366, 70, 16, 0xfff2b664, 0xffb2763f, BROWN, 4.7f);
        u.border(CX, cy, 357, 62, 11, 0xffce8844, 1.4f);
        u.box(CX, cy, 349, 55, 9, 0xff91542e);
        for (int i = 0; i < Round.CAPACITY; i++) {
            float x = slot(i);
            u.box(x, cy+1, 47, 50, 7, danger && i == 6 ? 0xffdf7050 : 0xffae7046);
            u.border(x, cy+1, 47, 50, 7, 0xff7c482c, 1.1f);
            u.line(x-16, cy + 23.5f, x+16, cy + 23.5f, 1.5f, 0x5cffeaa9);
        }
        for (int s = -1; s <= 1; s += 2) {
            u.dot(CX + 178.5f*s, cy, 2, 0xff9a6234);
            u.dot(CX + 178.5f*s, cy-1, .8f, 0xffffe5ab);
        }
    }

    private void tray(Round b) {
        slotFrame(trayY, b.slots.size() >= 6);
        long dt = v.now - flyStart;
        if (dt >= (match ? 332 : 158) || p.reducedMotion) flying = null;
        if (flying == null) {
            for (int i = 0; i < b.slots.size(); i++) card(b.face(b.slots.get(i)), slot(i), trayY-2, 45.7f);
            return;
        }
        v.animateFrame();
        float t = Math.min(1, dt / 146f);
        float ease = 1 - (1 - t) * (1 - t);
        float remove = Math.min(1, Math.max(0, (dt - 165) / 148f));
        for (int i = 0; i < flying.size(); i++) {
            if (i == flyAt && t < 1) continue;
            boolean group = match && i >= flyAt - 2 && i <= flyAt;
            float x = slot(i);
            if (i > flyAt) x -= SLOT * (1 - ease + (match ? remove * 3 : 0));
            float s = group ? (1 - remove * remove) * (1 + .15f * (float) Math.sin(remove * Math.PI)) : 1;
            card(b.face(flying.get(i)), x, trayY-2 - (group ? remove * 8 : 0), s * 45.7f);
            if (group && remove > 0) {
                for (int k = 0; k < 4; k++) {
                    double angle = k * Math.PI / 2 + .63;
                    u.sparkle(x + (float)Math.cos(angle) * 36 * remove, trayY + (float)Math.sin(angle) * 45 * remove,
                            8 * (1 - remove) + 2, 0xffffed66);
                }
            }
        }
        if (t < 1) {
            float x = flyX + (slot(flyAt) - flyX) * ease;
            float y = flyY + (trayY-2 - flyY) * ease - 30 * (float)Math.sin(Math.PI * t);
            float w = step + (45.7f - step) * ease;
            card(b.face(flying.get(flyAt)), x, y, w);
            // A revealed card becomes tappable only when the departing card
            // has actually cleared it. Other cards still accept rapid taps.
            for (int i = v.targets.size() - 1; i >= 0; i--) {
                MeadowView.Target target = v.targets.get(i);
                if ((target.id.startsWith("tile-") || target.id.startsWith("park-"))
                        && target.area.intersects(x - w / 2, y - w / 2, x + w / 2, y + w * .625f))
                    v.targets.remove(i);
            }
        }
    }

    private void tools(Round b, float cy) {
        float height = Math.min(75, v.h * .097f);
        for (int i = 0; i < 3; i++) {
            int tool = 1 << i;
            float cx = CX + (i - 1) * 112;
            boolean left = b.available(tool);
            int surface = !left ? 0xffe4dfbe : i == 0 ? 0xffa5e69c : i == 1 ? 0xffffdb74 : 0xffa3def5;
            int shade = !left ? 0xffbdae8c : i == 0 ? 0xff53ad6a : i == 1 ? 0xffef9b3a : 0xff59acda;
            u.face(cx, cy, 89, height, 19, surface, shade, left ? BROWN : MUTED, 5);
            toolSymbol(i, cx, cy - height * .146f, height * .013f, left ? BROWN : 0xff998c76);
            u.heading(TOOL_NAMES[i], cx, cy + height * .268f, Math.min(18, height * .26f), left ? DARK : MUTED);
            u.badge(left ? "1" : "0", cx + 37, cy - height / 2 + 3, 11.6f, left ? RED : 0xff9f9885);
            v.target("tool-" + tool, TOOL_NAMES[i] + (left ? "，剩余一次" : "，已用完"), cx, cy, 95, height + 10,
                    () -> use(tool));
        }
    }

    private void toolSymbol(int icon, float x, float y, float scale, int edge) {
        u.c.save();
        u.c.translate(x, y);
        u.c.scale(scale, scale);
        if (icon == 0) {
            for (int i = -1; i <= 1; i++) {
                u.c.save();
                u.c.rotate(i * 12, 0, 14);
                u.box(i * 10, 3, 17, 22, 3.5f, CREAM);
                u.border(i * 10, 3, 17, 22, 3.5f, edge, 2.6f);
                u.c.restore();
            }
            for (int j = 0; j < 2; j++) {
                float size = j == 0 ? 8 : 3.7f;
                int color = j == 0 ? edge : 0xff5cca76;
                u.line(0, 6, 0, -14, size, color);
                u.line(-7, -7, 0, -14, size, color);
                u.line(7, -7, 0, -14, size, color);
            }
        } else if (icon == 1) {
            path.rewind();
            path.moveTo(-19, -6); path.lineTo(-4, -18); path.lineTo(-4, -11);
            path.cubicTo(10, -11, 21, -3, 17, 15);
            path.quadTo(10, 2, -4, 2);
            path.lineTo(-4, 8); path.close();
            u.paint.setStyle(android.graphics.Paint.Style.FILL);
            u.paint.setColor(CREAM);
            u.c.drawPath(path, u.paint);
            u.paint.setStyle(android.graphics.Paint.Style.STROKE);
            u.paint.setStrokeWidth(3.2f);
            u.paint.setColor(edge);
            u.c.drawPath(path, u.paint);
        } else {
            for (int j = 0; j < 2; j++) {
                path.rewind();
                int d = j == 0 ? -1 : 1;
                path.moveTo(-17, d * 10);
                path.cubicTo(0, d * 10, -3, -d * 10, 16, -d * 10);
                path.moveTo(10, -d * 16); path.lineTo(17, -d * 10); path.lineTo(10, -d * 4);
                u.paint.setStyle(android.graphics.Paint.Style.STROKE);
                u.paint.setColor(edge);
                u.paint.setStrokeWidth(9);
                u.c.drawPath(path, u.paint);
                u.paint.setColor(j == 0 ? 0xff71bafa : CREAM);
                u.paint.setStrokeWidth(4);
                u.c.drawPath(path, u.paint);
            }
        }
        u.c.restore();
    }

    private void use(int tool) {
        Round b = p.active();
        if (!b.available(tool)) { v.note("这个道具本局已用完"); return; }
        if (shuffle != null || b.full()) return;
        ShuffleMotion motion = tool == Round.SHUFFLE && !p.reducedMotion ? new ShuffleMotion(b, pitch, fieldY) : null;
        if (!b.use(tool)) {
            v.note(tool == Round.UNDO ? "刚拿过一张牌才能撤回" : tool == Round.MOVE_OUT ? "牌槽里还没有砖块" : "当前没有可交换的牌");
            return;
        }
        flying = null;
        shuffle = motion;
        if (shuffle != null) shuffle.deal(b, android.os.SystemClock.uptimeMillis());
        v.sound(Sounds.TOOL);
        v.checkpoint();
        v.changed();
    }

    private void decide(Round b, boolean accept) {
        if (p.active() != b || !(accept ? b.revive() : b.declineRevival())) return;
        if (accept) v.sound(Sounds.TOOL);
        v.checkpoint();
        v.changed();
    }

    private void result(Round b) {
        float cy = v.h * .5f;
        v.dim();
        u.panel(CX, cy, 343, 343);
        u.image(art.skin(p.buddy), CX, cy - 154, 108);
        if (b.awaitingRevival()) {
            u.heading("是否复活？", CX, cy - 76, 32, BROWN);
            u.strong("牌槽已满，复活可移出最左边的 3 张", CX, cy - 32, 16, PINE);
            u.text("每局仅 1 次，再次满槽将挑战失败", CX, cy - 2, 15, MUTED);
            v.button("revive", "复活", CX, cy + 56, 251, 52, () -> decide(b, true));
            v.chip("decline", "不复活", CX, cy + 120, 148, 41, 0, () -> decide(b, false));
        } else {
            u.heading("挑战失败", CX, cy - 76, 32, BROWN);
            u.text(b.revived() ? "复活后牌槽再次装满" : "本局已结束", CX, cy - 34, 16, MUTED);
            u.fit(Deal.PATTERNS[b.pattern] + "　已消除 " + b.cleared() + " / " + b.total(), CX, cy - 2, 17, PINE, 277);
            v.button("again", "新开一局", CX, cy + 56, 251, 52, v.menus::openRedeal);
            v.chip("home", "回到牧场", CX, cy + 120, 148, 41, 0, () -> v.show(HOME));
        }
    }
}
