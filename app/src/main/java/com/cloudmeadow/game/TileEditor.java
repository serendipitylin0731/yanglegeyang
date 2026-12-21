package com.cloudmeadow.game;

import com.cloudmeadow.game.core.Deal;
import com.cloudmeadow.game.core.TileSet;

import java.util.Arrays;
import java.util.List;

import static com.cloudmeadow.game.Ink.*;

/** The upper tray is stable across page changes, searches, and imports. */
final class TileEditor {
    private static final int COLS = 5;
    private static final float STEP = 68, LEFT = CX - COLS * STEP / 2, TOP = 99;
    private final MeadowView v;
    private final Gallery gallery;
    private final Ink u;
    private final Art art;
    private TileSet draft;
    private float rowHeight, startX, startY, dragX, dragY;
    private int selected = -1, picked = -1, source = -1, over = -1;
    private boolean fromTray, dragging;

    TileEditor(MeadowView view, Gallery gallery) {
        this.v = view;
        this.gallery = gallery;
        u = view.u;
        art = view.art;
    }

    void open() {
        draft = new TileSet(v.p.pool());
        selected = picked = -1;
        cancel();
    }

    int at(int slot) { return draft.at(slot); }
    boolean dirty() { return !Arrays.equals(draft.tiles(), v.p.pool()); }
    boolean includes(int id) { return draft.indexOf(id) >= 0; }

    void repair() {
        draft.repair(art::selectable);
        if (!art.selectable(picked)) picked = -1;
    }

    void begin(String target, float x, float y) {
        cancel();
        if (target == null) return;
        fromTray = target.startsWith("slot-");
        if (fromTray) source = draft.at(Integer.parseInt(target.substring(5)));
        else if (target.startsWith("option-")) source = Integer.parseInt(target.substring(7));
        startX = x;
        startY = y;
    }

    boolean move(float x, float y) {
        if (source < 0) return false;
        float dx = Math.abs(x - startX), up = startY - y;
        if (!dragging) {
            // A horizontal swipe on the library still pages through themes.
            if (fromTray) dragging = Math.hypot(dx, up) >= 13;
            else dragging = up > 12 && (up > dx * .45f || y < TOP + 3 * rowHeight);
        }
        if (dragging) {
            dragX = x;
            dragY = y;
            over = slotAt(x, y);
        }
        return dragging;
    }

    private int slotAt(float x, float y) {
        int col = (int)Math.floor((x - LEFT) / STEP);
        int row = (int)Math.floor((y - TOP) / rowHeight);
        if (col < 0 || col >= COLS || row < 0 || row >= 3) return -1;
        return row * COLS + col;
    }

    boolean end(float x, float y) {
        boolean dragged = move(x, y);
        int dest = over, tile = source;
        cancel();
        if (dragged && dest >= 0) replace(dest, tile);
        return dragged;
    }

    void cancel() {
        dragging = false;
        source = over = -1;
    }

    private void replace(int slot, int face) {
        selected = picked = -1;
        if (draft.replace(slot, face)) v.sound(Sounds.PICK);
        v.changed();
    }

    private void tapSlot(int slot) {
        if (picked >= 0) replace(slot, picked);
        else selected = selected == slot ? -1 : slot;
    }

    private void tapOption(int face) {
        if (selected >= 0) replace(selected, face);
        else picked = picked == face ? -1 : face;
    }

    void apply() {
        boolean changed = dirty();
        v.p.select(draft.tiles());
        v.checkpoint();
        v.show(v.galleryOrigin);
        v.note(changed && v.p.canContinue() ? "已保存，下次新开一局时生效" : "已保存 15 种砖块");
    }

    void draw(int page, int pages, String query, List<Integer> hits) {
        rowHeight = Math.min(82, (v.h - 229) * .134f);
        float end = TOP + 3 * rowHeight;
        u.face(CX, (64 + end + 6) / 2, 360, end + 6 - 64, 19, 0xfffff8df, TAN, BROWN, 4);
        u.box(89, 83, 118, 24, 12, 0xffd9edb3);
        u.strong("我的搭配 · 15 种", 89, 83, 13, PINE);
        String hint = "把下方砖块拖到上面替换";
        if (dragging) hint = over < 0 ? "拖到上方任意位置" :
                draft.indexOf(source) >= 0 ? "松开交换位置" : "松开替换" + art.tileName(draft.at(over));
        else if (selected >= 0) hint = "点下方图案替换" + art.tileName(draft.at(selected));
        else if (picked >= 0) hint = "点上方位置放入" + art.tileName(picked);
        u.fit(hint, 255, 83, 13, over >= 0 ? JADE : BROWN, 201);
        drawSlots();
        float bar = end + 36;
        themeBar(bar, page, pages, query, hits.size());
        drawOptions(bar + 24, v.h - 74, page, hits);
        float bottom = v.h - 39;
        boolean undo = draft.canUndo();
        v.chip("undo-edit", "撤销", CX - 120, bottom, 101, 46, undo ? 0 : 3, undo ? () -> {
            draft.undo();
            selected = picked = -1;
            v.changed();
        } : null);
        v.button("apply", "保存搭配", CX + 58, bottom, 221, 47, this::apply);
        if (dragging) floatingTile();
    }

    private void drawSlots() {
        float size = Math.min(58, (rowHeight - 7) / 1.125f);
        for (int i = 0; i < Deal.KINDS; i++) {
            int tile = draft.at(i);
            float x = LEFT + (i % COLS + .5f) * STEP;
            float y = TOP + (i / COLS + .5f) * rowHeight;
            boolean focus = dragging ? over == i : selected == i;
            if (focus || (dragging && source == tile)) {
                u.box(x, y, STEP - 3, rowHeight - 1, 12, focus ? 0xffffdf6a : 0xffd9edb3);
                u.border(x, y, STEP - 4, rowHeight - 2, 12, focus ? 0xffdf8521 : JADE, 2.2f);
            }
            v.board.card(tile, x, y - size * .0625f, size, false);
            final int slot = i;
            v.target("slot-" + i, "搭配第 " + (i + 1) + " 格，" + art.tileName(tile)
                    + (focus ? "，选中" : ""), x, y, STEP, rowHeight, () -> tapSlot(slot));
        }
    }

    private void themeBar(float y, int page, int pages, String query, int count) {
        boolean search = !query.isEmpty();
        String name = search ? Gallery.shortName(query, 10) + " · " + count + " 张" : art.themeName(page);
        u.box(CX, y, 254, 38, 19, 0xfafffcec);
        u.border(CX, y, 254, 38, 19, 0xffa1a161, 1.6f);
        gallery.arrows(y, 157, pages);
        u.border(90, y - 2, 14, 14, 7, PINE, 2.4f);
        u.line(95, y + 3, 101, y + 9, 2.6f, PINE);
        v.target("search", "搜索砖块或主题", 91, y, 44, 44,
                () -> v.host.ask("搜索砖块", "主题、图案或主题编号", query, false, gallery::search));
        float x = search ? 169 : 181;
        u.fit(name, x, y, 16, PINE, search ? 109 : 130);
        if (search) {
            u.close(304, y, 5, BROWN);
            v.target("clear-search", "清除搜索", 305, y, 37, 41, () -> gallery.search(""));
        }
        u.fit((page + 1) + " / " + pages, search ? 257 : 280, y, 14, BROWN, 54);
        v.target("theme-jump", name + "，跳转页码", search ? 200 : 212, y, search ? 171 : 195, 42, gallery::jump);
    }

    private void drawOptions(float start, float end, int page, List<Integer> hits) {
        float stepY = Math.min(119, (end - start) / 4);
        start += (end - start - stepY * 4) / 2;
        if (hits.isEmpty()) {
            u.heading("没有找到砖块", CX, (start + end) / 2 - 25, 22, PINE);
            v.chip("reset-search", "查看全部", CX, (start + end) / 2 + 34, 128, 41, 0, () -> gallery.search(""));
            return;
        }
        boolean labels = stepY >= 68;
        float side = Math.min(70, (stepY - (labels ? 26 : 10)) / 1.125f);
        for (int k = 0; k < 16 && page * 16 + k < hits.size(); k++) {
            int id = hits.get(page * 16 + k);
            int inSlot = draft.indexOf(id);
            boolean focus = dragging ? source == id : picked == id;
            float x = CX + (k % 4 - 1.5f) * 89;
            float y = start + (k / 4 + .5f) * stepY;
            float h = stepY - 5;
            u.box(x, y + 2, 83, h, 13, 0x58587527);
            u.box(x, y, 83, h, 13, focus ? 0xffffeb92 : inSlot >= 0 ? 0xffe7fac8 : 0xf7fffde9);
            u.border(x, y, 83, h, 13, focus ? 0xffcc7619 : inSlot >= 0 ? 0xff589356 : 0xffadac69,
                    focus ? 2.6f : 1.4f);
            v.board.card(id, x, y - (labels ? 8.5f : 0) - side * .0625f, side, false);
            if (labels) u.fit(Gallery.shortName(art.tileName(id), 6), x, y + h / 2 - 10, 13, BROWN, 75);
            if (inSlot >= 0) {
                float badgeY = y - h / 2 + 10;
                u.dot(x + 31, badgeY, 10, CREAM);
                u.dot(x + 31, badgeY, 8.5f, JADE);
                u.tick(x + 31, badgeY, 9, WHITE);
            }
            String description = art.tileName(id) + (inSlot < 0 ? "，未选" : "，已在第 " + (inSlot + 1) + " 格");
            v.target("option-" + id, description, x, y, 86, stepY - 1, () -> tapOption(id));
        }
    }

    private void floatingTile() {
        float x = Math.min(WIDTH - 35, Math.max(35, dragX)), y = Math.max(34, dragY - 52);
        u.box(x, y + 7, 63, 66, 10, 0x54362713);
        v.board.card(source, x, y - 4, 60, false);
        u.dot(dragX, dragY, 10, 0x85ffffff);
        u.dot(dragX, dragY, 6, over >= 0 ? JADE : BROWN);
    }
}
