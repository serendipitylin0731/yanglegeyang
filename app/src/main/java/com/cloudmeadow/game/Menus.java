package com.cloudmeadow.game;

import com.cloudmeadow.game.core.Deal.Difficulty;
import com.cloudmeadow.game.core.Player;

import static com.cloudmeadow.game.Ink.*;
import static com.cloudmeadow.game.MeadowView.Page.*;
import static com.cloudmeadow.game.MeadowView.Popup.*;

final class Menus {
    private final MeadowView v;
    private final Player p;
    private final Ink u;
    private static final Difficulty[] DIFFICULTIES = Difficulty.values();
    private Difficulty pendingDifficulty;

    Menus(MeadowView view) { v = view; u = view.u; p = v.p; }
    void draw() {
        v.dim();
        switch (v.modal) {
            case SETTINGS: settings(); break;
            case HELP: help(); break;
            case REDEAL: redeal(); break;
            case IMPORT: materials(); break;
            case MANAGE_TILES: v.tileManager.draw(); break;
            case DELETE_TILE: v.tileManager.confirm(); break;
            case LEAVE_EDITOR: leaveEditor(); break;
            default: break;
        }
    }

    float panel(String title, float height) {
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
            change.run(); v.checkpoint();
        });
    }

    private void settings() {
        boolean game = v.page == GAME;
        float top = panel(game ? "暂停一下" : "牧场设置", 467);
        u.box(CX, top + 185, 308, 222, 18, 0xfffff1d0);
        toggle("music", "背景音乐", top + 106, p.music, () -> {
            p.music = !p.music;
            v.host.sounds.updateMusic();
        });
        toggle("sound", "游戏音效", top + 158, p.sound, () -> {
            p.sound = !p.sound;
            if (p.sound) v.sound(Sounds.MATCH);
        });
        toggle("haptics", "触感反馈", top + 210, p.haptics, () -> p.haptics = !p.haptics);
        toggle("motion", "简化动效", top + 262, p.reducedMotion, () -> p.reducedMotion = !p.reducedMotion);
        v.chip("help", "玩法说明", CX - 76, top + 338, 138, 43, 0, () -> v.popup(HELP));
        if (game) v.chip("restart", "新开一局", CX + 76, top + 338, 138, 43, 0, this::openRedeal);
        else v.chip("import", "素材管理", CX + 76, top + 338, 138, 43, 0, () -> v.popup(IMPORT));
        v.button("resume", game ? "继续挑战" : "完成", CX, top + 405, 229, 49, v::closePopup);
    }

    private void help() {
        float top = panel("怎么玩", 548);
        for (int i = 0; i < 3; i++) v.board.card(1, CX + (i - 1) * 54, top + 98, 45);
        u.strong("先拿上层的牌，底下的牌会逐渐露出", CX, top + 153, 15, BROWN);
        u.text("点亮色牌，凑齐三个相同图案自动消除", CX, top + 181, 15, DARK);
        u.text("首次满槽可复活移出 3 张，再满就失败", CX, top + 208, 15, DARK);
        u.box(CX, top + 321, 314, 164, 18, 0xfffff0cd);
        String[] names = {"移出","撤回","洗牌"};
        String[] tips = {"暂存最左 3 张，叠放时先取上层","还原上一步，包括刚消掉的牌","只打乱图案，牌的位置不变"};
        for (int i = 0; i < 3; i++) {
            float y = top + 267 + i * 39;
            u.box(79, y, 57, 29, 12, i == 0 ? 0xffb3e698 : i == 1 ? 0xffffda6d : 0xffb6e4fb);
            u.heading(names[i], 79, y, 16, BROWN);
            u.fit(tips[i], 225, y, 13.5f, BROWN, 221);
        }
        u.strong("每种道具每局各 1 次", CX, top + 382, 14, PINE);
        u.text("清空所有砖块，从三只羊里选一只加入羊群", CX, top + 435, 14, BROWN);
        u.text("新开一局可选难度，继续挑战保留原难度", CX, top + 459, 14, MUTED);
        v.button("ok", "知道了", CX, top + 503, 207, 47, v::closePopup);
    }

    void openRedeal() {
        pendingDifficulty = p.difficulty;
        v.popup(REDEAL);
    }

    // On the home screen this is an immediate preference. In the dialog it
    // remains a draft until the player confirms replacing the current game.
    void difficulties(float y, boolean draft) {
        Difficulty selected = draft ? pendingDifficulty : p.difficulty;
        for (Difficulty d : DIFFICULTIES) {
            float x = CX + (d.ordinal() - 1) * 104;
            boolean active = d == selected;
            u.face(x, y, 95, 54, 17, active ? 0xffb1ec87 : CREAM,
                    active ? 0xff59af57 : TAN, active ? PINE : BROWN, 4);
            u.heading(d.label, x, y - 9, 20, active ? PINE : BROWN);
            u.strong(d.total + " 张", x, y + 12, 13, active ? PINE : MUTED);
            if (active) {
                u.dot(x + 32, y - 13, 8, PINE);
                u.tick(x + 32, y - 13, 9, WHITE);
            }
            v.target("difficulty-" + d.ordinal(), d.label + "，" + d.total + " 张" + (active ? "，已选" : ""),
                    x, y + 2, 99, 60, () -> {
                        if (draft) pendingDifficulty = d;
                        else if (p.difficulty != d) {
                            p.difficulty = d;
                            v.checkpoint();
                        }
                    });
        }
    }

    private void redeal() {
        boolean replacing = p.canContinue();
        float top = panel(replacing ? "新开一局吗？" : "选择难度", 315);
        difficulties(top + 118, true);
        String hint;
        switch (pendingDifficulty) {
            case EASY: hint = "层数少，同图案更容易凑齐"; break;
            case NORMAL: hint = "层数适中，图案分批出现"; break;
            default: hint = "保留原版难度，层数多，图案更分散";
        }
        u.strong(hint, CX, top + 183, 15, PINE);
        u.text(replacing ? "确认后会替换当前对局，羊群保留" : "每种道具各 1 次，每局可复活 1 次",
                CX, top + 213, 14, BROWN);
        v.chip("cancel", "取消", CX - 75, top + 260, 127, 45, 0, v::closePopup);
        v.chip("confirm", "新开一局", CX + 75, top + 260, 134, 45, 1, () -> {
            p.difficulty = pendingDifficulty;
            v.start();
        });
    }

    private void leaveEditor() {
        float top = panel("保存这套搭配吗？", 272);
        u.strong("新开的牌局将使用这 15 种砖块", CX, top + 108, 16, BROWN);
        u.text("当前牌局会保留原来的砖块", CX, top + 143, 14, MUTED);
        v.chip("discard", "放弃修改", CX - 77, top + 211, 137, 45, 0, () -> v.show(v.galleryOrigin));
        v.chip("save", "保存搭配", CX + 77, top + 211, 137, 45, 1, v.gallery.editor::apply);
    }

    private void materials() {
        boolean busy = v.host.importing;
        float top = panel("素材管理", 473);
        u.box(CX, top+135, 306, 126, 18, 0xfff0f5ce);
        u.image(v.art.skin(p.buddy), CX-79, top + 115, 73);
        v.board.card(0, CX + 79, top + 114, 54);
        u.strong("皮肤 " + v.art.skinCount() + " 款", CX - 78, top + 171, 16, PINE);
        u.strong("砖块 " + v.art.tileCount() + " 张", CX + 78, top + 171, 16, PINE);
        if (busy) {
            u.strong("正在导入砖块…", CX, top + 249, 19, BROWN);
            u.fit(v.host.importStatus, CX, top + 290, 15, PINE, 290);
            u.text("可以先关闭这个窗口", CX, top+336, 14, MUTED);
        } else {
            int count = v.art.tileCount() - v.art.baseTiles();
            u.fit("已导入 " + count + " 张砖块，可改名或删除", CX, top + 228, 15, BROWN, 312);
            u.fit("支持一次选择多张图片，自动跳过重复项", CX, top + 257, 14, MUTED, 302);
            v.chip("manage-tiles", "管理砖块", CX-75, top + 313, 137, 48, 2, v.tileManager::open);
            v.chip("load-tiles", "导入砖块", CX+75, top + 313, 137, 48, 1, v.host::openFiles);
            u.fit(v.host.importStatus.isEmpty() ? "素材与游戏进度仅保存在这台设备上" : v.host.importStatus,
                    CX, top+367, 14, PINE, 305);
        }
        v.chip("credits", "素材来源", CX, top+422, 165, 38, 0, v.host::credits);
    }
}
