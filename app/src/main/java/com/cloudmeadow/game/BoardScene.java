package com.cloudmeadow.game;

import android.graphics.Path;

import com.cloudmeadow.game.core.Deal;
import com.cloudmeadow.game.core.Player;
import com.cloudmeadow.game.core.Round;

import java.util.ArrayList;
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
    private Round measured;
    private float boardColumns, boardRows;
    private float flyX, flyY;
    private int flyAt, flashId = -1;
    private long flyStart, start, flashTime, mixTime;
    private boolean match;
    private List<Integer> flying;

    BoardScene(MeadowView view) { v = view; u = v.u; art = v.art; p = v.p; }
    void newRound() {
        flying = null;
        start = android.os.SystemClock.uptimeMillis();
        flashId = -1;
        mixTime = 0;
    }

    private float x(Round.Place place) { return CX + place.x * step / Round.UNIT; }
    private float y(Round.Place place) { return mid + place.y * step / Round.UNIT; }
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
        float top = Math.max(96, Math.min(167, h * .166f));
        // Size the whole original footprint once. Removing an outside pile must
        // never move the remaining tap targets or change their size.
        if (measured != b) {
            int halfWidth = 0, halfHeight = 0;
            for (int i = 0; i < b.total(); i++) {
                halfWidth = Math.max(halfWidth, Math.abs(b.place(i).x));
                halfHeight = Math.max(halfHeight, Math.abs(b.place(i).y));
            }
            boardColumns = 1 + 2f * halfWidth / Round.UNIT;
            boardRows = 1.28f + 2f * halfHeight / Round.UNIT;
            measured = b;
        }
        step = Math.min(54, Math.min((WIDTH - 20) / boardColumns, (end - top) / boardRows));
        mid = (top + end) / 2 - step * .0625f;
        header(b);
        layout(b);
        reserve(b);
        tray(b);
        tools(b, toolsY);
        if (b.full() && flying == null) {
            v.targets.clear();
            lose(b);
        }
    }

    private void header(Round b) {
        v.icon("home", "回到牧场，保留本局", 39, 36, "house", () -> v.show(HOME));
        v.icon("settings", "设置和新开一局", WIDTH - 39, 36, "gear", () -> v.popup(SETTINGS));
        u.outline(Deal.PATTERNS[b.pattern], CX, 28, 31, BROWN, CREAM, 5);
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
        v.target("progress", "已消除 " + b.cleared() + " 张，共 " + b.total() + " 张。查看玩法",
                CX, 48, 235, 79, () -> v.popup(HELP));
    }

    void card(int type, float x, float y, float width) {
        float height = width * 1.125f;
        float cy = y + width * .0625f;
        u.image(art.block, x, cy, width, height, 255);
        if (type >= art.baseTiles()) {
            u.image(art.tile(type), x, y, width * .80f);
        } else {
            u.image(art.tile(type), x, cy, width, height, 255);
        }
    }

    // No face ID is passed here. Even a single remaining blocker keeps the entire
    // image hidden, including during the deal, a shuffle or a blocked tap.
    private void back(float x, float y, float size) {
        u.image(art.block, x, y + size * .0625f, size, size * 1.125f, 255);
        u.box(x, y, size * .93f, size * .93f, size * .072f, 0xff91b56d);
        u.border(x, y, size * .81f, size * .81f, size * .052f, 0xffc4dd93, size * .026f);
    }

    private void layout(Round b) {
        long dt = v.now - start;
        boolean opening = dt < 365 && !p.reducedMotion;
        long mix = v.now - mixTime;
        boolean mixing = mix < 325 && !p.reducedMotion;
        int[] left = new int[5];
        for (int i = 0; i < b.total(); i++) if (b.present(i)) left[b.place(i).pile]++;
        // Skip faces hidden by a later tile at exactly the same point.
        for (int i = 0; i < b.total(); i++) {
            if (!b.present(i) || b.buried(i)) continue;
            Round.Place pt = b.place(i);
            float x = x(pt), y = y(pt), size = step - .45f;
            if (opening) {
                float k = Math.min(1, Math.max(0, (dt - i * 145f / b.total()) / 210f));
                if (k == 0) { v.animateFrame(); continue; }
                y -= 25 * (1 - k) * (1 - k);
                size *= .76f + .24f * k;
                v.animateFrame();
            }
            if (mixing) {
                float t = (float) Math.sin(mix * Math.PI / 325f);
                x = x * (1 - .45f * t) + CX * .45f * t;
                y = y * (1 - .45f * t) + mid * .45f * t;
                size *= 1 - .17f * t;
                v.animateFrame();
            }
            if (i == flashId && v.now - flashTime < 260 && !p.reducedMotion) {
                x += Math.sin((v.now - flashTime) * .09f) * 2.1f;
                v.animateFrame();
            }
            if (!b.exposed(i)) {
                back(x, y, size);
                continue;
            }
            card(b.face(i), x, y, size);
            if (pt.pile != 0 && left[pt.pile] > 1) {
                u.badge(Integer.toString(left[pt.pile]), x + (x < CX ? -1 : 1) * size * .37f,
                        y - .42f * size, 9.1f, 0xff53754a);
            }
            final int id = i;
            final float fromX = x, fromY = y;
            v.target("tile-" + id, art.tileName(b.face(i)) + (pt.pile > 0 ? "，牌堆剩余 " + left[pt.pile] + " 张" : ""),
                    x, y + step * .025f, step, step, () -> pick(id, fromX, fromY));
        }
    }

    void blockedAt(float x, float y) {
        Round b = p.active();
        for (int id = b.total() - 1; id >= 0; id--) if (b.present(id) && !b.exposed(id)) {
            Round.Place place = b.place(id);
            if (Math.abs(x - x(place)) < step / 2 && Math.abs(y - y(place)) < step * .62f) {
                flashId = id;
                flashTime = android.os.SystemClock.uptimeMillis();
                v.note("先拿走压在上面的砖块");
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
            for (int i = 0; i < b.parked.size(); i++) {
                final int id = b.parked.get(i);
                float x = CX + 26 + (i - (b.parked.size() - 1) * .5f) * 53;
                card(b.face(id), x, reserveY - 4, 43);
                v.target("park-" + id, "取回" + art.tileName(b.face(id)), x, reserveY, 51, 52,
                        () -> pick(id, x, reserveY - 4));
            }
        }
    }

    private void pick(int id, float fromX, float fromY) {
        Round b = p.active();
        if (!p.canContinue()) return;
        int insert = b.insertAt(id);
        ArrayList<Integer> copy = new ArrayList<>(b.slots);
        if (!p.pick(id)) return;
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
            card(b.face(flying.get(flyAt)), x, y, step + (45.7f - step) * ease);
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
        if (!b.use(tool)) {
            v.note(tool == Round.UNDO ? "刚拿过一张牌才能撤回" : tool == Round.MOVE_OUT ? "牌槽里还没有砖块" : "当前没有可交换的牌");
            return;
        }
        flying = null;
        if (tool == Round.SHUFFLE) mixTime = android.os.SystemClock.uptimeMillis();
        v.sound(Sounds.TOOL);
        v.checkpoint();
        v.changed();
    }

    private void lose(Round b) {
        float cy = v.h * .5f;
        boolean undo = b.usable(Round.UNDO), park = b.usable(Round.MOVE_OUT);
        v.dim();
        u.panel(CX, cy, 343, 383);
        u.image(art.skin(p.buddy), CX, cy - 167, 112);
        u.heading("牌槽满了", CX, cy - 90, 31, BROWN);
        u.text(undo || park ? "用一个道具继续这局" : "换个牌阵，再试一次吧", CX, cy - 52, 16, MUTED);
        if (undo || park) {
            if (undo) v.chip("save-undo", "撤回一步", CX - (park ? 72 : 0), cy - 5, 134, 45, 2, () -> use(Round.UNDO));
            if (park) v.chip("save-park", "移出三张", CX + (undo ? 72 : 0), cy - 5, 134, 45, 2, () -> use(Round.MOVE_OUT));
        } else {
            u.fit(Deal.PATTERNS[b.pattern] + "　已消除 " + b.cleared() + " / " + b.total(), CX, cy, 16, PINE, 277);
        }
        v.button("again", "新开一局", CX, cy + 65, 255, 54, v::start);
        v.chip("home", "回到牧场", CX, cy + 132, 157, 40, 0, () -> v.show(HOME));
    }
}
