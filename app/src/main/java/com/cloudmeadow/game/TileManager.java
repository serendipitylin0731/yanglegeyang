package com.cloudmeadow.game;

import android.database.sqlite.SQLiteException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static com.cloudmeadow.game.Ink.*;
import static com.cloudmeadow.game.MeadowView.Popup.*;

/** A separate list keeps destructive actions out of the drag-and-drop editor. */
final class TileManager {
    private final MeadowView v;
    private final Art art;
    private final Ink u;
    private final List<Integer> hits = new ArrayList<>();
    private String query = "";
    private int page, deleting = -1;

    TileManager(MeadowView view) {
        v = view;
        art = v.art;
        u = v.u;
    }

    void open() {
        search("");
        v.popup(MANAGE_TILES);
    }

    private float height() { return Math.min(814, v.h - 48); }
    private int rows() { return Math.max(4, (int) ((height() - 257) / 76)); }
    private int pages() { return Math.max(1, (hits.size() + rows() - 1) / rows()); }

    void turn(int step) {
        page = (page + pages() + step) % pages();
        v.changed();
        v.sound(Sounds.TAP);
    }

    void search(String name) {
        query = name.trim();
        page = 0;
        refresh();
    }

    void afterImport(boolean added) {
        if (added) search("");
        else refresh();
    }

    private void refresh() {
        hits.clear();
        String key = query.toLowerCase(Locale.ROOT);
        // Newest first so the newly imported pictures are easy to find.
        for (int i = art.tileCount() - 1; i >= art.baseTiles(); i--) {
            int id = art.tileId(i);
            if (key.isEmpty() || art.tileName(id).toLowerCase(Locale.ROOT).contains(key)) hits.add(id);
        }
        page = Math.min(page, pages() - 1);
        v.changed();
    }

    private boolean saved(int id) {
        for (int selected : v.p.pool()) if (selected == id) return true;
        return false;
    }

    private boolean inDraft(int id) {
        return v.page == MeadowView.Page.TILES && v.gallery.editor.includes(id);
    }

    private void afterEdit() {
        if (v.page == MeadowView.Page.TILES) v.gallery.refreshAfterEdit();
        v.host.importStatus = "";
        refresh();
    }

    private void rename(int id) {
        if (!art.isImported(id) || v.host.importing) return;
        v.host.askName(art.tileName(id), name -> {
            try {
                if (!art.renameTile(id, name)) { v.note("改名失败，请重试"); return; }
            } catch (SQLiteException e) { v.note("改名失败，请检查存储空间"); return; }
            afterEdit();
            v.note("砖块已改名");
        });
    }

    private void remove() {
        if (v.host.importing) return;
        try {
            if (!art.deleteTile(deleting, v.p)) { v.closePopup(); v.note("未找到这张砖块"); return; }
        } catch (SQLiteException e) { v.note("删除失败，请重试"); return; }
        v.checkpoint();
        deleting = -1;
        v.closePopup();
        afterEdit();
        v.note("已删除砖块");
    }

    void confirm() {
        float top = v.menus.panel("删除这张砖块？", 350);
        v.board.card(deleting, CX, top + 108, 69, false);
        u.fit(Gallery.shortName(art.tileName(deleting), 17), CX, top + 175, 20, BROWN, 296);
        boolean selected = saved(deleting) || inDraft(deleting);
        u.fit(selected ? "搭配里的空位将用内置砖块补齐" : "将从砖块图鉴中移除这张砖块",
                CX, top + 217, 16, BROWN, 300);
        u.fit(art.inPlay(deleting, v.p) ? "未完成的对局会保留原图，直到本局结束" : "手机里的原文件会保留",
                CX, top + 247, 14, MUTED, 306);
        v.chip("cancel-delete", "取消", CX - 76, top + 297, 136, 44, 0, v::closePopup);
        v.chip("confirm-delete", "确认删除", CX + 76, top + 297, 136, 44, 4, this::remove);
    }

    void draw() {
        float height = height(), top = v.menus.panel("管理砖块", height), bottom = top + height;
        int count = art.tileCount() - art.baseTiles();
        if (v.host.importing || count == 0) {
            float mid = top + height * .46f;
            u.icon("bag", CX, mid - 60, 125);
            u.heading(v.host.importing ? "正在导入砖块…" : "还没有导入砖块", CX, mid + 39, 23, BROWN);
            u.fit(v.host.importing ? v.host.importStatus : "从手机选择图片，支持一次多选",
                    CX, mid + 84, 15, PINE, 300);
            u.fit(v.host.importing ? "可以先关闭这个窗口" : "导入后可以在这里改名或删除",
                    CX, mid + 112, 14, MUTED, 300);
        } else {
            drawFilter(top + 91);
            page = Math.min(page, pages() - 1);
            float dy = (height - 257) / rows();
            for (int i = 0; i < rows() && page * rows() + i < hits.size(); i++)
                row(hits.get(page * rows() + i), top + 124 + (i + .5f) * dy, dy - 7);
            if (hits.isEmpty()) {
                u.heading("没有找到砖块", CX, top + height * .46f, 22, BROWN);
                v.chip("all-tiles", "查看全部", CX, top + height * .46f + 60, 136, 42, 0, () -> search(""));
            } else if (pages() > 1) {
                float y = bottom - 104;
                u.pageArrow(CX - 90, y, -1);
                u.pageArrow(CX + 90, y, 1);
                u.strong((page + 1) + " / " + pages(), CX, y, 16, BROWN);
                v.target("prev", "上一页", CX - 90, y, 48, 46, () -> turn(-1));
                v.target("next-page", "下一页", CX + 90, y, 48, 46, () -> turn(1));
                v.target("jump", "跳转页码", CX, y, 124, 44, this::jump);
            } else u.text("只显示自己导入的砖块", CX, bottom - 104, 14, MUTED);
        }
        if (!v.host.importing) v.button("load-tiles", "导入砖块", CX, bottom - 51, 223, 48, v.host::openFiles);
    }

    private void drawFilter(float y) {
        u.box(151, y, 217, 38, 19, WHITE);
        u.border(151, y, 217, 38, 19, 0xffc9aa82, 1.6f);
        u.border(63, y - 2, 13, 13, 7, PINE, 2.3f);
        u.line(68, y + 3, 74, y + 9, 2.6f, PINE);
        boolean all = query.isEmpty();
        u.fit(all ? "搜索已导入的砖块" : Gallery.shortName(query, 10), 151, y, 15, all ? MUTED : DARK, 143);
        v.target("search", "搜索已导入的砖块", 151, y, 216, 43,
                () -> v.host.ask("搜索已导入的砖块", "输入砖块名称", query, false, this::search));
        if (!all) {
            u.close(239, y, 5, MUTED);
            v.target("clear-search", "清除搜索", 239, y, 41, 42, () -> search(""));
        }
        u.fit((all ? "共 " : "找到 ") + hits.size() + " 张", 307, y, 15, PINE, 78);
    }

    private void jump() {
        v.host.ask("跳到第几页", "1 – " + pages(), "", true, text -> {
            try { page = Math.min(pages() - 1, Math.max(0, Integer.parseInt(text) - 1)); }
            catch (NumberFormatException error) { v.note("请输入页码"); return; }
            v.changed();
        });
    }

    private void row(int id, float y, float height) {
        boolean playing = art.inPlay(id, v.p);
        boolean selected = saved(id), draft = inDraft(id);
        String name = art.tileName(id);
        String status = selected ? "已搭配" : draft ? "编辑中" : "";
        if (playing) status += status.isEmpty() ? "本局使用" : " · 本局使用";
        u.box(CX, y, 316, height, 15, status.isEmpty() ? 0xfffff0cf : 0xffe5f4c7);
        v.board.card(id, 72, y - 3, Math.min(49, (height - 10) / 1.125f), false);
        u.fit(Gallery.shortName(name, 8), 158, y - 11, 16, BROWN, 107);
        u.fit(status.isEmpty() ? "未使用" : status, 158, y + 13, 12.5f, status.isEmpty() ? MUTED : PINE, 108);
        u.chip(250, y - 1, 55, 34, "改名", 0);
        u.chip(315, y - 1, 55, 34, "删除", 4);
        v.target("rename-" + id, "改名，" + name, 250, y, 62, 49, () -> rename(id));
        v.target("delete-" + id, "删除，" + name, 315, y, 62, 49, () -> {
            deleting = id;
            v.popup(DELETE_TILE);
        });
    }
}
