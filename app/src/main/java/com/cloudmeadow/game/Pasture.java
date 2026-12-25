package com.cloudmeadow.game;

import com.cloudmeadow.game.core.Player;

import static com.cloudmeadow.game.Ink.*;
import static com.cloudmeadow.game.MeadowView.Page.*;
import static com.cloudmeadow.game.MeadowView.Popup.*;

/** The main pasture and the two steps of adopting a new companion. */
final class Pasture {
    private final MeadowView v;
    private final Ink u;
    private final Player p;
    private final Art art;
    private long hopStart;

    Pasture(MeadowView view) { v = view; u = v.u; p = v.p; art = v.art; }

    void home() {
        float h = v.h;
        v.icon("help", "玩法说明", 39, 35, "help", () -> v.popup(HELP));
        v.icon("settings", "设置", WIDTH - 39, 35, "gear", () -> v.popup(SETTINGS));
        if (p.pending()) {
            u.face(CX, 34, 158, 36, 18, CREAM, TAN, BROWN, 3);
            u.icon("gift", CX - 57, 34, 29);
            String label = "领取小羊 · " + p.unclaimed() + " 只";
            u.fit(label, CX + 16, 34, 16, PINE, 108);
            v.target("rewards", label, CX, 34, 162, 46, v::rewards);
        }
        u.logo(v.host.getString(R.string.app_name), h * .158f);
        boolean continuing = p.canContinue();
        float centre = h * (continuing ? .441f : .405f);
        float size = Math.min(197, h * (continuing ? .247f : .234f));
        int left = -1, right = -1;
        if (p.wins() > 0) {
            for (int i = 0; i < art.skinCount(); i++) if (p.owned(i) > 0 && p.buddy != i) {
                if (left < 0) left = i;
                else { right = i; break; }
            }
        }
        if (left < 0) left = p.buddy == 2 ? 4 : 2;
        if (right < 0) right = p.buddy == 5 || left == 5 ? 9 : 5;
        float lift = v.wave(620, 2.8f);
        drawLamb(left, CX - 130, centre - h * .098f, size * .51f, -lift);
        u.c.save();
        // Keep lettering and asymmetric details on user-selected skins readable.
        if (right == 5 || right == 9) u.c.scale(-1, 1, CX + 130, centre);
        drawLamb(right, CX + 130, centre - h * .083f, size * .50f, lift);
        u.c.restore();
        float hop = 0;
        long elapsed = v.now - hopStart;
        if (!p.reducedMotion && elapsed < 400) {
            hop = (float) Math.sin(Math.PI * elapsed / 400) * 26;
            v.animateFrame();
        }
        drawLamb(p.buddy, CX, centre + 4, size, lift + hop);
        v.target("pet", art.skinName(p.buddy), CX, centre, size, size * .88f, () -> {
            hopStart = v.now;
            v.sound(Sounds.SHEEP);
        });
        u.sparkle(CX - 106, centre + 13, 13 + .6f * lift, WHITE);
        u.sparkle(CX + 89, centre - 59, 10 - lift, WHITE);
        u.sparkle(CX + 102, centre - 49, 5, 0xffffbe37);
        u.daisy(74, centre + 49, 9);
        u.daisy(86, centre + 58, 5);
        u.daisy(318, centre + 65, 8);

        if (continuing) {
            float y = h * .594f;
            String status = p.active().difficulty.label + " · 已消除 " + p.active().cleared() + " / " + p.active().total() + " 张";
            u.box(CX, y, 220, 31, 16, 0xdffffce9);
            u.strong(status, CX, y, 15, PINE);
        } else {
            v.menus.difficulties(h * .599f, false);
        }
        String title = v.playLabel();
        float playY = h * (continuing ? .689f : .735f);
        v.button("play", title, CX, playY, 258, Math.min(68, h * .091f), v::play);
        u.sparkle(CX - 102, playY, 10, CREAM);
        u.sparkle(CX + 102, playY, 10, CREAM);
        if (continuing) {
            float retry = h * .789f;
            u.box(CX, retry, 126, 31, 16, 0xc6ffffe3);
            u.strong("新开一局", CX, retry, 16, PINE);
            v.target("restart", "新开一局", CX, retry, 130, 40, v.menus::openRedeal);
        }
        float y = h * .902f;
        float height = Math.min(81, h * .105f);
        int[] selected = p.pool();
        for (int i = 0; i < 3; i++) {
            float x = CX + (i - 1) * 114;
            String titleText = i == 0 ? "皮肤图鉴" : i == 1 ? "砖块图鉴" : "我的羊群";
            final int j = i;
            u.face(x, y, 98, height, 20, CREAM, TAN, BROWN, 5);
            float picY = y - height * .23f;
            if (i == 0) {
                u.icon("palette", x, picY, height * .70f);
            } else if (i == 1) {
                u.c.save();
                u.c.rotate(-11, x-10, picY);
                v.board.card(selected[0], x - 9, picY, height * .47f);
                u.c.restore();
                u.c.save();
                u.c.rotate(9, x+11, picY);
                v.board.card(selected[Math.min(selected.length-1,1)], x + 9, picY+2, height * .46f);
                u.c.restore();
            } else {
                u.image(art.skin(p.buddy), x, picY, height * .75f);
                if (p.wins() > 0) u.badge(p.wins() > 999 ? "999+" : String.valueOf(p.wins()), x + 38, y - height*.47f, 11, RED);
            }
            u.heading(titleText, x, y + height * .285f, 18, BROWN);
            v.target("menu-"+i, titleText, x, y, 102, height + 10, () -> v.openGallery(j == 0 ? SKINS : j == 1 ? TILES : FLOCK));
        }
    }

    private void drawLamb(int id, float x, float y, float s, float lift) {
        u.image(art.skin(id), x, y - lift, s, s * .95f, 255);
    }

    void prize() {
        float h = v.h;
        confetti();
        v.icon("home", "回到牧场，稍后领取", 39, 35, "house", () -> v.show(HOME));
        u.outline("挑战成功！", CX, h * .093f, 34, BROWN, CREAM, 6);
        u.outline("选一只加入羊群", CX, h * .18f, 26, PINE, CREAM, 4);
        int current = v.chosen < 0 ? 1 : v.chosen;
        float heroY = h * .348f, wave = v.wave(500, 3);
        u.sparkle(CX - 110, heroY, 15 + wave, WHITE);
        u.sparkle(CX + 118, heroY - 37, 12 - wave, WHITE);
        drawLamb(p.candidate(current), CX, heroY, h * .259f, wave);
        float y = h * .614f;
        float cardH = Math.min(171, h * .228f);
        for (int i = 0; i < 3; i++) {
            final int slot = i;
            int skin = p.candidate(i), count = p.owned(skin);
            float x = CX + (i - 1) * 123;
            boolean chosen = v.chosen == i;
            float cy = y - (chosen ? 8 : 0);
            u.face(x, cy, 111, cardH, 20, chosen ? 0xffffed9f : CREAM, chosen ? HONEY_SIDE : TAN,
                    chosen ? 0xffbc641c : BROWN, 5);
            if (chosen) {
                u.border(x, cy, 106, cardH - 6, 18, 0xffffb02e, 3);
                u.dot(x + 41, cy - cardH / 2 + 7, 13, PINE);
                u.tick(x + 41, cy - cardH / 2 + 7, 13, WHITE);
            }
            u.image(art.skin(skin), x, cy - cardH * .155f, 93, cardH * .54f, 255);
            u.fit(art.skinName(skin), x, cy + cardH * .178f, 16, BROWN, 100);
            String subtitle = count == 0 ? "新伙伴" : "已有 " + count + " 只";
            u.fit(subtitle, x, cy + cardH * .355f, 13, count == 0 ? JADE : MUTED, 94);
            v.target("pick-skin-" + i, art.skinName(skin) + "，" + subtitle, x, cy, 114, cardH, () -> v.chosen = slot);
        }
        if (v.chosen < 0) {
            v.chip("choose-first", "先点选一只羊", CX, h * .854f, 236, 54, 3, null);
        } else v.button("adopt", "加入羊群", CX, h * .854f, 236, 58, v::claim);
    }

    void welcome() {
        float h = v.h;
        confetti();
        u.outline("欢迎新伙伴", CX, h * .131f, 43, BROWN, CREAM, 7);
        float lift = v.wave(500, 3.1f);
        u.icon("confetti", 65, h * .31f, 53);
        u.icon("stars", WIDTH - 67, h * .32f, 47);
        drawLamb(v.adopted, CX, h * .377f, Math.min(236, h * .32f), lift);
        u.fit(art.skinName(v.adopted) + " 加入了羊群", CX, h * .582f, 23, DARK, WIDTH - 44);
        u.strong("羊群里有 " + p.wins() + " 只羊啦", CX, h * .649f, 17, PINE);
        if (p.pending()) v.button("next", "再领一只", CX, h * .775f, 242, 58, v::rewards);
        else v.button("next", p.canContinue() ? "继续挑战" : "新开一局", CX, h * .775f, 242, 58,
                p.canContinue() ? v::play : v.menus::openRedeal);
        v.chip("flock", "我的羊群", CX + 73, h * .90f, 134, 44, 0, () -> v.openGallery(FLOCK));
        v.chip("home", "回到牧场", CX - 73, h * .90f, 134, 44, 0, () -> v.show(HOME));
    }

    private void confetti() {
        if (v.p.reducedMotion) return;
        float t = (v.now - v.entered) / 2450f;
        if (t >= 1) return;
        v.animateFrame();
        int[] colors = {0xffff874c, 0xffeab60f, 0xfff272a7, 0xff3ebf90, 0xff65aee4};
        for (int i = 0; i < 55; i++) {
            float x = ((i * 137) % 393) + 19 * (float) Math.sin(9 * t + 12 * i);
            float y = v.h * (t * 1.7f - ((i * 71) % 100) / 180f);
            u.c.save();
            u.c.rotate(t * 546 + i * 112, x, y);
            u.box(x, y, 5, 11, 2, colors[i % colors.length]);
            u.c.restore();
        }
    }
}
