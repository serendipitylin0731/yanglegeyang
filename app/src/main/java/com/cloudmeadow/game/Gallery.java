package com.cloudmeadow.game;

import com.cloudmeadow.game.core.Deal;
import com.cloudmeadow.game.core.Player;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.List;
import java.util.Locale;

import static com.cloudmeadow.game.Ink.*;
import static com.cloudmeadow.game.MeadowView.Page.*;
import static com.cloudmeadow.game.MeadowView.Popup.*;

/** Searchable, paged catalogues. Changes to the tile pool never mutate an active deal. */
final class Gallery {
    private static final int PER_SKIN_PAGE = 20;
    private final MeadowView v;
    private final Player p;
    private final Art art;
    private final Ink u;
    private final BitSet draft = new BitSet();
    final List<Integer> hits = new ArrayList<>();
    private int page, preview = -1;
    private static final int HERD_PAGE = 12;
    private boolean roster;
    private String query = "";
    private MeadowView.Page section = SKINS;
    private boolean selectedOnly;

    Gallery(MeadowView view) { v = view; p = v.p; art = v.art; u = v.u; }

    void open(MeadowView.Page section) {
        this.section = section;
        roster = false;
        draft.clear();
        for (int id : p.pool()) draft.set(id);
        selectedOnly = false;
        search("");
        if (section == TILES) page = Math.max(0, draft.nextSetBit(0) / 16);
        else if (section == SKINS && hits.contains(p.buddy)) page = hits.indexOf(p.buddy) / PER_SKIN_PAGE;
    }

    void refreshAfterImport(int oldSkins, int oldTiles) {
        selectedOnly = false;
        search("");
        if (section == SKINS && oldSkins < art.skinCount()) page = oldSkins / PER_SKIN_PAGE;
        if (section == TILES && oldTiles < art.tileCount()) page = oldTiles / 16;
    }

    void dismiss() {
        if (preview >= 0) {
            preview = -1;
            v.changed();
        } else if (section == FLOCK && roster) {
            roster = false;
            search("");
        } else v.show(v.galleryOrigin);
    }

    void search(String input) {
        preview = -1;
        page = 0;
        hits.clear();
        query = input.trim();
        String key = query.toLowerCase(Locale.ROOT);
        boolean number = key.matches("[0-9]+");
        boolean tiles = section == TILES;
        int count = tiles ? art.tileCount() : art.skinCount();
        for (int id = 0; id < count; id++) {
            if (section == FLOCK && p.owned(id) == 0) continue;
            if (tiles && selectedOnly && !draft.get(id)) continue;
            if (!key.isEmpty()) {
                String code = (tiles ? art.themeCode(id / 16) : art.skinCode(id)).toLowerCase(Locale.ROOT);
                String label = tiles ? art.themeName(id / 16) + " " + art.tileName(id) : art.skinName(id);
                if (number ? !code.equals(key) : !label.toLowerCase(Locale.ROOT).contains(key) && !code.contains(key))
                    continue;
            }
            hits.add(id);
        }
        v.changed();
    }

    private boolean grazing() { return section == FLOCK && !roster; }
    private int size() { return grazing() ? HERD_PAGE : section == TILES ? 16 : PER_SKIN_PAGE; }
    private int entries() { return grazing() ? p.wins() : hits.size(); }
    private int pages() { return Math.max(1, (entries() + size() - 1) / size()); }

    void turn(int delta) {
        if (preview >= 0) {
            preview = (preview + delta + entries()) % entries();
            page = preview / size();
        } else page = (page + delta + pages()) % pages();
        v.changed();
        v.sound(Sounds.TAP);
    }

    private void jump() {
        v.host.ask("跳到第几页", "1 – " + pages(), "", true, input -> {
            try { page = Math.min(pages()-1, Math.max(0, Integer.parseInt(input) - 1)); }
            catch (NumberFormatException ignored) { v.note("请输入页码"); }
            v.invalidate();
        });
    }

    void draw() {
        float h = v.h;
        v.icon("back", section == TILES ? "返回，不保存修改" : "返回", 38, 35, "back", this::dismiss);
        String title = section == TILES ? "砖块图鉴" : section == SKINS ? "皮肤图鉴" : "我的羊群";
        u.outline(title, CX, 33, 30, BROWN, CREAM, 5);
        if (grazing()) {
            v.icon("roster", "按款式查看羊群名册", WIDTH - 38, 35, "book", () -> {
                if (p.wins() == 0) { open(SKINS); v.show(SKINS); }
                else { roster = true; search(""); }
            });
        } else v.icon("import", "导入图片或压缩包", WIDTH - 38, 35, "add", () -> v.popup(IMPORT));
        if (section == FLOCK && p.wins() == 0) {
            u.image(art.skin(p.buddy), CX, h * .335f, 177);
            u.heading("羊群还在路上", CX, h * .531f, 27, BROWN);
            u.strong("每过一关，选一只羊带回牧场", CX, h * .604f, 17, PINE);
            v.button("go-play", p.pending() ? "挑选新伙伴" : "去闯关", CX, h * .761f, 234, 57, v::play);
            return;
        }
        if (grazing()) flock();
        else {
            searchBar();
            if (section == TILES) tiles();
            else skins();
        }
        if (preview >= 0 && v.modal == NONE) {
            v.targets.clear();
            skinDetail();
        }
    }

    /** The meadow shows individuals, newest first. The book groups them by skin. */
    private void flock() {
        u.box(CX, 82, 216, 32, 16, 0xeefffce9);
        u.fit(p.wins() + " 只伙伴   ·   " + hits.size() + " 款皮肤", CX, 82, 16, PINE, 202);
        float t = v.wave(940, 1);
        int count = Math.min(HERD_PAGE, p.wins() - page * HERD_PAGE);
        int cols = count == 1 ? 1 : count <= 6 ? 2 : 3;
        int rows = (count + cols - 1) / cols;
        float top = v.h * .206f, bottom = v.h - (pages() > 1 ? 155 : 128);
        float dx = 378f / cols, dy = (bottom - top) / rows;
        float size = Math.min(count == 1 ? 213 : dx * .84f, dy - 10);
        for (int j = 0; j < count; j++) {
            int row = j / cols, col = j % cols;
            int rowCount = Math.min(cols, count - row * cols);
            final int offset = page * HERD_PAGE + j;
            int id = p.member(p.wins()-1-offset);
            float wave = (float) Math.sin(.0032 * v.now + row * .7 + col * 2.5);
            if (v.p.reducedMotion || preview >= 0 || v.modal != NONE) wave = 0;
            float x = CX + (col - (rowCount-1)*.5f) * dx + t * (row % 2 == 0 ? 4 : -4);
            float y = top + (row + .5f) * dy + wave * 2.8f;
            if (count == 2) y += (col - .5f) * dy * .28f;
            if (count == 1) y -= 22;
            u.image(art.skin(id), x, y, size, size * .94f, 255);
            if (count == 1) {
                float tagY = y + size * .51f + 26;
                u.box(CX, tagY, 178, 39, 19, 0xdffffbee);
                u.fit(shortName(art.skinName(id), 10), CX, tagY, 20, BROWN, 162);
                u.daisy(CX - 113, y+26, 8);
                u.daisy(CX + 134, y+40, 13);
            }
            v.target("member-" + offset, "第 " + (p.wins() - offset) + " 只，" + art.skinName(id),
                    x, y, Math.min(dx-5, size+10), Math.min(dy-5, size+3), () -> {
                        preview = offset;
                        v.changed();
                        v.sound(Sounds.SHEEP);
                    });
        }
        if (pages() > 1) pageBar(v.h - 119);
        else u.strong("点小羊看详情", CX, v.h - 117, 15, PINE);
        v.chip("roster-button", "羊群名册", CX - 91, v.h - 57, 142, 51, 0,
                () -> { roster = true; search(""); });
        v.button("go-play", p.pending() ? "领取伙伴" : "继续闯关", CX + 80, v.h - 57, 162, 51, v::play);
    }

    private void searchBar() {
        boolean tiles = section == TILES;
        String prompt = tiles ? "搜主题、砖块名或主题编号" : "搜索名字或编号";
        float x = 141;
        u.box(x, 89, 245, 36, 18, 0xfaffffef);
        u.border(x, 89, 245, 36, 18, 0xff8d8056, 1.55f);
        u.border(40, 87, 12, 12, 6, MUTED, 2.3f);
        u.line(44, 92, 49, 97, 2.3f, MUTED);
        u.fit(query.isEmpty() ? prompt : query, x+5, 89, 14, query.isEmpty() ? MUTED : DARK, 181);
        v.target("search", prompt, x, 89, 244, 41,
                () -> v.host.ask(tiles ? "搜索砖块" : "搜索皮肤", prompt, query, false, this::search));
        if (!query.isEmpty()) {
            u.close(244, 89, 5, MUTED);
            v.target("clear-search", "清除搜索", 245, 89, 38, 42, () -> search(""));
        }
        if (tiles) {
            String label = selectedOnly ? "查看全部" : "已选 " + draft.cardinality();
            v.chip("selected", label, 322, 88, 101, 34, selectedOnly ? 2 : 0, () -> {
                selectedOnly = !selectedOnly;
                search("");
            });
        } else {
            v.chip("switch", section == SKINS ? "我的羊群" : "全部皮肤", 322, 88, 101, 34, 0, () -> {
                MeadowView.Page next = section == SKINS ? FLOCK : SKINS;
                open(next);
                v.show(next);
            });
        }
    }

    private void pageBar(float y) {
        u.box(CX, y, 139, 31, 16, 0xeafffce8);
        u.strong((page + 1) + "  /  " + pages(), CX, y, 15, DARK);
        v.target("jump", "跳页，第 " + (page + 1) + " 页，共 " + pages() + " 页",
                CX, y, 142, 43, this::jump);
        arrows(y, 104, pages());
    }

    private void arrows(float y, float offset, int total) {
        if (total < 2) return;
        u.pageArrow(CX - offset, y, -1);
        u.pageArrow(CX + offset, y, 1);
        v.target("prev", "上一页", CX-offset, y, 48, 48, () -> turn(-1));
        v.target("next-page", "下一页", CX+offset, y, 48, 48, () -> turn(1));
    }

    private void empty(float y) {
        u.heading("没有找到", CX, y, 24, PINE);
        v.chip("reset-search", "查看全部", CX, y + 58, 135, 42, 0, () -> {
            selectedOnly = false; search("");
        });
    }

    private void skins() {
        int total = hits.size();
        String summary = query.isEmpty() ? (section == SKINS ? "全部 " + total + " 款  ·  点击预览"
                : "共 " + p.wins() + " 只  ·  " + total + " 款") : "找到 " + total + " 款";
        float h = v.h;
        float start = 148, end = h - 69;
        float dy = Math.min(123, (end - start) / 5);
        start += (end - start - dy * 5) / 2;
        u.box(CX, 129, 218, 26, 13, 0xcefbffe0);
        u.fit(summary, CX, 129, 14, PINE, 204);
        for (int k = 0; k < size(); k++) {
            final int index = page * size() + k;
            if (index >= total) break;
            int id = hits.get(index), owned = p.owned(id);
            float x = CX + ((k % 4) - 1.5f) * 91;
            float y = start + (k / 4 + .5f) * dy;
            float height = dy - 10;
            boolean buddy = id == p.buddy;
            u.box(x, y+3, 84, height, 14, 0x604c7c39);
            u.box(x, y, 84, height, 14, buddy ? 0xffffedaa : 0xfafffcee);
            u.border(x, y, 84, height, 14, buddy ? 0xffc77f27 : 0xffa4af6b, buddy ? 2.5f : 1.3f);
            u.image(art.skin(id), x, y - 9, 76, height - 22, 255);
            u.fit(shortName(art.skinName(id), 7), x, y + height / 2 - 12, 13, BROWN, 77);
            if (owned > 0) u.badge(owned > 999 ? "999+" : String.valueOf(owned), x+31, y - height/2 + 6, 10, JADE);
            if (buddy) u.icon("stars", x - 32, y - height/2 + 9, 21);
            v.target("skin-" + id, art.skinName(id) + "，" + art.skinCode(id) + "，已有 " + owned + " 只",
                    x, y, 88, height + 5, () -> { preview = index; v.changed(); });
        }
        if (total == 0) empty(h * .44f);
        else pageBar(h - 35);
    }

    private void skinDetail() {
        int id = grazing() ? p.member(p.wins() - 1 - preview) : hits.get(preview);
        float cy = v.h * .5f;
        v.dim();
        u.panel(CX, cy, 340, 433);
        String code = art.skinCode(id);
        u.fit((grazing() ? "第 " + (p.wins()-preview) + " 关  ·  " : "") + "编号 " + code,
                CX, cy - 179, 16, MUTED, 220);
        u.image(art.skin(id), CX, cy - 56, 211, 192, 255);
        arrows(cy - 55, 136, entries());
        u.fit(shortName(art.skinName(id), 18), CX, cy + 69, 24, BROWN, 274);
        int owned = p.owned(id);
        u.fit(owned == 0 ? "羊群里暂时没有这一款" : "我的羊群中有 " + owned + " 只", CX, cy + 109, 15, PINE, 280);
        v.icon("close-detail", "关闭", CX + 139, cy - 189, "close", this::dismiss);
        boolean wearing = p.buddy == id && !p.followNewest;
        v.chip("wear", wearing ? "跟随新加入的羊" : "设为牧场伙伴", CX, cy + 164, 230, 51, 1, () -> {
            p.buddy = id; p.followNewest = wearing;
            v.save(); dismiss(); v.note(wearing ? "将跟随下次加入的羊" : "已设为牧场伙伴");
        });
    }

    private void tiles() {
        float h = v.h;
        int total = hits.size();
        boolean themed = !selectedOnly && query.isEmpty();
        String title = themed ? art.themeName(page) + "  ·  " + art.themeCode(page)
                : (selectedOnly ? "已选砖块" : "搜索结果") + "  ·  " + total + " 张";
        float barY = 138;
        u.box(CX, barY, 245, 35, 17, 0xecffffef);
        u.fit(title, CX, barY, 17, PINE, 228);
        arrows(barY, 156, pages());
        v.target("theme-jump", "点击跳页，" + title, CX, barY, 246, 42, this::jump);
        float start = 168, end = h - 173;
        float dy = Math.min(124, (end - start)/4);
        start += (end - start - dy * 4) / 2;
        for (int k = 0; k < size(); k++) {
            final int index = page * size() + k;
            if (index >= total) break;
            int id = hits.get(index);
            float x = CX + (k % 4 - 1.5f) * 88;
            float y = start + (k / 4 + .5f) * dy;
            float side = Math.min(72, (dy - 28) / 1.125f);
            boolean marked = draft.get(id);
            if (marked) {
                u.box(x, y - 1, 81, dy - 5, 14, 0xeefaffd7);
                u.border(x, y-1, 81, dy-5, 14, 0xff5e9f4e, 2);
            } else {
                u.box(x, y - 1, 81, dy - 5, 14, 0xbdfeffe6);
            }
            v.board.card(id, x, y - 9.5f - side * .0625f, side, false);
            u.fit(shortName(art.tileName(id), 6), x, y + dy / 2 - 13, 13, BROWN, 76);
            if (marked) {
                u.dot(x+29, y - dy / 2 + 13, 11, CREAM);
                u.dot(x+29, y - dy / 2 + 13, 9.5f, 0xff338657);
                u.tick(x+29, y - dy / 2 + 13, 10, WHITE);
            }
            v.target("select-" + id, art.tileName(id) + (marked ? "，已选" : "，未选"), x, y, 85, dy - 1,
                    () -> { draft.flip(id); refreshSelection(); });
        }
        if (total == 0) empty((start + end)/2 - 20);
        float controls = h - 145;
        String[] actions = {themed ? "只选本套" : "只选本页", themed ? "加入本套" : "加入本页", "全选", "清空"};
        for (int i = 0; i < 4; i++) {
            final int op = i;
            float x = CX + (i - 1.5f) * 91;
            v.chip("group-" + i, actions[i], x, controls, 84, 35, 0, () -> modify(op));
        }
        int n = draft.cardinality(), kinds = Deal.kinds(p.mode, p.level());
        String info = n == 0 ? "至少选一张砖块" : n <= kinds ? "新局使用全部 " + n + " 种"
                : "新局从 " + n + " 种里随机抽 " + kinds + " 种";
        u.box(CX, h - 102, 343, 28, 14, 0xcaffffeb);
        u.fit((page + 1) + " / " + pages() + " 页     " + info, CX, h - 102, 14, PINE, 330);
        v.target("jump", "点击跳页", CX, h - 102, 335, 33, this::jump);
        if (n > 0) v.button("apply", "保存选择", CX, h - 47, 236, 53, this::apply);
        else v.chip("disabled", "保存选择", CX, h - 47, 236, 53, 3, null);
    }

    static String shortName(String name, int length) {
        if (name.codePointCount(0, name.length()) <= length) return name;
        return name.substring(0, name.offsetByCodePoints(0, length - 1)) + "…";
    }

    private void modify(int operation) {
        if (operation <= 1) {
            if (operation == 0) draft.clear();
            for (int i = page * size(); i < Math.min(hits.size(), (page+1)*size()); i++) draft.set(hits.get(i));
        } else if (operation == 2) draft.set(0, art.tileCount());
        else draft.clear();
        if (selectedOnly && operation > 1) { selectedOnly = false; search(""); }
        else refreshSelection();
    }

    private void refreshSelection() {
        if (!selectedOnly) { v.invalidate(); return; }
        int current = page;
        search(query);
        page = Math.min(current, pages() - 1);
    }

    private void apply() {
        int[] selected = new int[draft.cardinality()];
        int n = 0;
        for (int i = draft.nextSetBit(0); i >= 0; i = draft.nextSetBit(i+1)) selected[n++] = i;
        if (n == 0) return;
        boolean change = !Arrays.equals(selected, p.pool());
        p.select(selected);
        v.save();
        v.show(v.galleryOrigin);
        if (change && p.active() != null && !p.pending()) v.note("已保存，新牌局生效");
        else v.note("已选择 " + n + " 种砖块");
    }

}
