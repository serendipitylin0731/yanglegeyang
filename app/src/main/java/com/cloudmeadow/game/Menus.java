package com.cloudmeadow.game;

import com.cloudmeadow.game.core.Deal;
import com.cloudmeadow.game.core.Player;

import static com.cloudmeadow.game.Ink.*;
import static com.cloudmeadow.game.MeadowView.Page.*;
import static com.cloudmeadow.game.MeadowView.Popup.*;

final class Menus {
    private final MeadowView v;
    private final Player p;
    private final Ink u;

    Menus(MeadowView view) { v = view; u = view.u; p = v.p; }
    void draw() {
        v.dim();
        switch (v.modal) {
            case SETTINGS: settings(); break;
            case HELP: help(); break;
            case REDEAL: redeal(); break;
            case IMPORT: materials(); break;
            default: break;
        }
    }

    private float panel(String title, float height) {
        float cy = v.h / 2 - 2;
        u.panel(CX, cy, 354, height);
        float top = cy - height / 2;
        u.heading(title, CX, top + 41, 28, BROWN);
        v.icon("close", "关闭", CX + 145, top + 29, "close", v::closePopup);
        return top;
    }

    private void toggle(String id, String label, float y, boolean on, Runnable change) {
        u.strong(label, 104, y, 17, BROWN);
        int track = on ? 0xff70c679 : 0xffd9ceb3;
        u.box(286, y, 58, 30, 15, track);
        u.border(286, y, 58, 30, 15, on ? JADE : MUTED, 1.5f);
        u.dot(286 + (on ? 13 : -13), y + 1.3f, 12, 0x594c3020);
        u.dot(286 + (on ? 13 : -13), y - 1, 12, CREAM);
        if (on) u.tick(299, y-1, 10, JADE);
        v.target(id, label + (on ? "，已开启" : "，已关闭"), CX, y, 285, 46, () -> {
            change.run(); v.save();
        });
    }

    private void settings() {
        boolean game = v.page == GAME;
        float top = panel(game ? "暂停一下" : "牧场设置", 540);
        u.box(CX, top + 155, 312, 154, 19, 0xffffefcb);
        u.strong("新牌局难度", CX, top + 100, 17, BROWN);
        for (int i = 0; i < Deal.MODES.length; i++) {
            final int index = i;
            v.chip("mode-" + i, Deal.MODES[i], CX + (i-1) * 98, top + 143, 89, 40,
                    p.mode == i ? 2 : 0, () -> { p.mode = index; v.save(); });
        }
        u.strong(Deal.tiles(p.mode, p.level()) + " 张牌    ·    最多 " + Deal.kinds(p.mode, p.level()) + " 种", CX, top + 190, 15, PINE);
        String hint = p.active() != null ? "当前牌局保持原难度" : p.mode == 1 ? "随关卡增加牌量和种类" : "每一关的牌量固定";
        u.text(hint, CX, top+213, 13, MUTED);
        toggle("sound", "游戏音效", top + 266, p.sound, () -> {
            p.sound = !p.sound;
            if (p.sound) v.sound(Sounds.MATCH);
        });
        toggle("haptics", "触感反馈", top + 314, p.haptics, () -> p.haptics = !p.haptics);
        toggle("motion", "简化动效", top + 362, p.reducedMotion, () -> p.reducedMotion = !p.reducedMotion);
        v.chip("help", "玩法说明", CX - 74, top + 420, 135, 42, 0, () -> v.popup(HELP));
        if (game) v.chip("restart", "换一局", CX + 74, top + 420, 135, 42, 0, () -> v.popup(REDEAL));
        else v.chip("import", "素材管理", CX + 74, top + 420, 135, 42, 0, () -> v.popup(IMPORT));
        v.button("resume", game ? "继续游戏" : "完成", CX, top + 483, 229, 48, v::closePopup);
    }

    private void help() {
        float top = panel("怎么玩", 548);
        for (int i = 0; i < 3; i++) v.board.card(1, CX + (i - 1) * 54, top + 98, 45, false);
        u.strong("点亮色砖块，拿走上层就能翻开下层", CX, top + 153, 15, BROWN);
        u.text("相同图案凑齐三张，自动消除", CX, top + 181, 15, DARK);
        u.text("七格装满时，可以用剩下的道具自救", CX, top + 208, 15, DARK);
        u.box(CX, top + 321, 314, 164, 18, 0xfffff0cd);
        String[] names = {"移出","撤回","洗牌"};
        String[] tips = {"把前 3 张放到暂存区，随时取回","还原上一步，包括刚消掉的牌","重排桌上的牌，保留槽内和暂存牌"};
        for (int i = 0; i < 3; i++) {
            float y = top + 267 + i * 39;
            u.box(79, y, 57, 29, 12, i == 0 ? 0xffb3e698 : i == 1 ? 0xffffda6d : 0xffb6e4fb);
            u.heading(names[i], 79, y, 16, BROWN);
            u.fit(tips[i], 225, y, 13.5f, BROWN, 221);
        }
        u.strong("每种道具每局各 1 次", CX, top + 382, 14, PINE);
        u.text("清空所有砖块，从三只羊里选一只加入羊群", CX, top + 435, 14, BROWN);
        u.text("换一局就有新牌阵，随时都能玩", CX, top + 459, 14, MUTED);
        v.button("ok", "知道了", CX, top + 503, 207, 47, v::closePopup);
    }

    private void redeal() {
        float top = panel("换一局吗？", 326);
        u.image(v.art.skin(p.buddy), CX, top + 118, 103);
        u.strong("本局进度将清空，羊群会保留", CX, top + 192, 16, BROWN);
        u.text("同一关重新发牌，三个道具全部补满", CX, top + 218, 14, MUTED);
        v.chip("cancel", "再想想", CX - 75, top + 269, 127, 45, 0, v::closePopup);
        v.chip("confirm", "换一局", CX + 75, top + 269, 134, 45, 1, v::start);
    }

    private void materials() {
        boolean busy = v.host.importing;
        float top = panel("素材管理", 473);
        u.box(CX, top+135, 306, 126, 18, 0xfff0f5ce);
        u.image(v.art.skin(p.buddy), CX-79, top + 115, 73);
        v.board.card(0, CX + 79, top + 114, 54, false);
        u.strong("皮肤 " + v.art.skinCount() + " 款", CX - 78, top + 171, 16, PINE);
        u.strong("砖块 " + v.art.tileCount() + " 张", CX + 78, top + 171, 16, PINE);
        if (busy) {
            u.strong("正在导入素材…", CX, top + 249, 19, BROWN);
            u.fit(v.host.importStatus, CX, top + 290, 15, PINE, 290);
            u.text("可以先关闭这个窗口", CX, top+336, 14, MUTED);
        } else {
            u.fit("已内置整套素材，可继续添加自己的图片", CX, top + 228, 15, BROWN, 312);
            u.fit("支持多选图片或 ZIP，自动跳过重复图片", CX, top + 257, 14, MUTED, 302);
            v.chip("load-skins", "导入皮肤", CX-75, top + 313, 137, 48, 2, () -> v.host.openFiles(true));
            v.chip("load-tiles", "导入砖块", CX+75, top + 313, 137, 48, 1, () -> v.host.openFiles(false));
            u.fit(v.host.importStatus.isEmpty() ? "素材与游戏进度仅保存在这台设备上" : v.host.importStatus,
                    CX, top+367, 14, PINE, 305);
        }
        v.chip("credits", "素材来源", CX, top+422, 165, 38, 0, v.host::credits);
    }
}
