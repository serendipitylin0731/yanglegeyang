package com.cloudmeadow.game;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.cloudmeadow.game.core.Deal;
import com.cloudmeadow.game.core.Player;
import com.cloudmeadow.game.core.Round;
import com.cloudmeadow.game.core.TestPath;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static com.cloudmeadow.game.MeadowView.Page.*;

/** Dependency-free device checks. Each phase runs in a separate app process. */
public final class GameInstrumentation extends Instrumentation {
    private MainActivity activity;
    private MeadowView game;
    private Player player;
    private Bitmap screen;
    private Canvas canvas;
    private String phase;
    private int taps;

    @Override public void onCreate(Bundle args) {
        super.onCreate(args);
        phase = args.getString("phase", "play");
        start();
    }

    @Override public void onStart() {
        Bundle report = new Bundle();
        try {
            Intent start = new Intent(Intent.ACTION_MAIN);
            start.setClassName(getTargetContext().getPackageName(), MainActivity.class.getName());
            start.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            activity = (MainActivity) startActivitySync(start);
            game = activity.game;
            player = game.p;
            waitForIdleSync();
            screen = Bitmap.createBitmap(game.getWidth(), game.getHeight(), Bitmap.Config.ARGB_8888);
            canvas = new Canvas(screen);
            frame();
            switch (phase) {
                case "play": play(); break;
                case "claim": claim(); break;
                case "resume": resume(); break;
                case "assets": assets(); break;
                case "manage": manage(); break;
                case "reopen": reopen(); break;
                case "pasture": pasture(); break;
                case "music": music(); break;
                case "layouts": layouts(true); break;
                case "shuffle": layouts(false); break;
                case "difficulty": difficulty(); break;
                default: throw new AssertionError(phase);
            }
            onUi(() -> { game.save(); activity.finish(); });
            waitForIdleSync();
            report.putString("checks", "PASS " + phase + ", " + taps + " taps");
            finish(Activity.RESULT_OK, report);
        } catch (Throwable failure) {
            report.putString("failure", Log.getStackTraceString(failure));
            finish(Activity.RESULT_CANCELED, report);
        }
    }

    private void check(boolean passed, String message) {
        if (!passed) throw new AssertionError(message + " after " + taps + " taps");
    }

    private void onUi(Runnable step) {
        AtomicReference<Throwable> error = new AtomicReference<>();
        runOnMainSync(() -> {
            try { step.run(); } catch (Throwable e) { error.set(e); }
        });
        if (error.get() != null) throw new AssertionError(error.get());
    }

    private void frame() { onUi(() -> game.draw(canvas)); }

    private void freshHome() {
        frame();
        check(game.page == HOME && game.find("play").label.equals("开始游戏")
                && game.find("restart") == null && !player.canContinue(), "expected start on home");
    }

    private void fillTray() {
        Round b = player.active();
        for (int j = 0; j < 50 && !b.full(); j++) tap("tile-" + open(b));
        frame();
        check(b.full() && b.awaitingRevival() == player.canContinue(), "incorrect full state");
        check(game.find("tool-1") == null && game.find("tool-2") == null && game.find("tool-4") == null,
                "available props on full tray");
        check(b.awaitingRevival() == (game.find("revive") != null)
                && b.lost() == (game.find("again") != null), "wrong overflow panel");
    }

    private void tap(String id) { tap(id, null); }

    private void tap(String id, Runnable afterTap) {
        onUi(() -> {
            game.draw(canvas);
            MeadowView.Target target = game.find(id);
            check(target != null, "Missing " + id + " in " + game.page + " / " + game.modal);
            float x = game.originX + target.area.centerX() * game.scale;
            float y = game.originY + target.area.centerY() * game.scale;
            check(x >= 0 && x < game.getWidth() && y >= 0 && y < game.getHeight(), "Out of bounds " + id);
            long down = SystemClock.uptimeMillis();
            MotionEvent first = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, x, y, 0);
            MotionEvent last = MotionEvent.obtain(down, down + 10, MotionEvent.ACTION_UP, x, y, 0);
            game.dispatchTouchEvent(first);
            game.dispatchTouchEvent(last);
            first.recycle();
            last.recycle();
            taps++;
            if (afterTap != null) afterTap.run();
        });
    }

    private void drag(String source, String dest, boolean cancel) {
        onUi(() -> {
            game.draw(canvas);
            MeadowView.Target from = game.find(source), to = game.find(dest);
            check(from != null && to != null, "drag targets " + source + " / " + dest);
            long down = SystemClock.uptimeMillis();
            for (int j = 0; j <= 8; j++) {
                float t = j / 8f;
                float x = game.originX + game.scale * (from.area.centerX() * (1-t) + to.area.centerX() * t);
                float y = game.originY + game.scale * (from.area.centerY() * (1-t) + to.area.centerY() * t);
                int action = j == 0 ? MotionEvent.ACTION_DOWN : j == 8 ?
                        (cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP) : MotionEvent.ACTION_MOVE;
                MotionEvent event = MotionEvent.obtain(down, down + 32 * j, action, x, y, 0);
                game.dispatchTouchEvent(event);
                event.recycle();
                game.draw(canvas);
            }
            taps++;
        });
    }

    private void snapshot(String name) throws Exception {
        frame();
        writeImage(name, screen);
    }

    private void writeImage(String name, Bitmap source) throws Exception {
        File file = new File(activity.getFilesDir(), name + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            check(source.compress(Bitmap.CompressFormat.PNG, 100, out), "PNG");
        }
    }

    private void play() throws Exception {
        check(game.page == HOME && player.active() == null && player.wins() == 0, "Use a fresh debug app");
        freshHome();
        check(activity.getString(R.string.app_name).equals("猪了个猪"), "app title");
        snapshot("home");
        tap("help");
        snapshot("instructions");
        tap("ok");
        tap("settings");
        snapshot("settings");
        check(player.music, "default music");
        tap("import");
        snapshot("materials");
        check(game.find("load-skins") == null && game.find("load-tiles") != null, "tile imports only");
        tap("manage-tiles");
        snapshot("manage-empty");
        tap("close");
        check(game.modal == MeadowView.Popup.IMPORT, "back to materials");
        tap("close");
        check(game.modal == MeadowView.Popup.SETTINGS, "back to settings");
        check(activity.sounds.track != null && activity.sounds.track.isLooping(), "local loop available");
        tap("music");
        check(!activity.sounds.track.isPlaying() && player.sound && !player.music, "separate music toggle");
        tap("motion");
        tap("sound");
        tap("haptics");
        tap("resume");
        check(player.reducedMotion && !player.sound && !player.haptics, "options");
        tap("menu-2");
        check(game.page == FLOCK, "empty flock");
        snapshot("empty");
        tap("back");
        tap("menu-0");
        frame();
        check(game.find("import") == null, "skin gallery must not offer imports");
        check(game.gallery.hits.size() == 745 && game.art.skinName(19).equals("Bug羊"), "all sheep labels");
        tap("prev");
        snapshot("final-skin-page");
        tap("skin-744");
        tap("wear");
        check(player.buddy == 744 && player.wins() == 0, "skin without a win");
        onUi(() -> game.gallery.search("502"));
        check(game.gallery.hits.size() == 2, "duplicated number");
        onUi(() -> game.gallery.search("飞天猪羊"));
        check(game.gallery.hits.size() == 2, "both matching names");
        tap("clear-search");
        tap("skin-0");
        tap("wear");
        tap("skin-0");
        tap("wear");
        check(player.buddy == 0 && player.followNewest, "unpin buddy");
        tap("back");
        tap("menu-1");
        snapshot("tiles");
        check(game.gallery.hits.size() == 736, "all 736 tiles");
        int[] original = player.pool();
        check(original.length == 15, "fixed selection size");
        drag("option-15", "slot-1", true);
        check(!game.gallery.editor.dirty(), "cancel changed draft");
        drag("option-15", "slot-1", false);
        check(game.gallery.editor.at(1) == 15, "replace");
        drag("option-2", "slot-1", false);
        check(game.gallery.editor.at(1) == 2 && game.gallery.editor.at(2) == 15, "duplicates swap");
        tap("undo-edit");
        check(game.gallery.editor.at(1) == 15 && game.gallery.editor.at(2) == 2, "undo");
        tap("next-page");
        drag("option-19", "slot-9", false);
        check(game.gallery.editor.at(9) == 19 && game.gallery.editor.at(1) == 15, "mix themes");
        onUi(() -> game.gallery.search("星际漫游"));
        check(game.gallery.hits.size() == 16, "last theme name");
        tap("option-735");
        tap("slot-5");
        tap("slot-0");
        tap("option-720");
        check(game.gallery.editor.at(0) == 720 && game.gallery.editor.at(5) == 735, "both tap directions");
        drag("option-721", "apply", false);
        check(game.page == TILES && game.gallery.editor.at(1) == 15, "outside drop");
        check(Arrays.equals(original, player.pool()), "draft changed saved choices");
        snapshot("mixed");
        tap("back");
        snapshot("before-save");
        tap("close");
        tap("apply");
        int[] chosen = {720,15,2,3,4,735,6,7,8,19,10,11,12,13,14};
        check(Arrays.equals(chosen, player.pool()), "ordered selection");
        tap("menu-1");
        check(game.gallery.editor.at(0) == 720 && game.gallery.editor.at(9) == 19, "reopen editor");
        drag("option-721", "slot-2", false);
        tap("back");
        tap("discard");
        check(Arrays.equals(chosen, player.pool()), "discard");
        tap("difficulty-2");
        tap("play");
        Round b = player.active();
        check(game.page == GAME && b.total() == 270, "first challenge");
        for (int face : chosen) {
            int count = 0;
            for (int i = 0; i < b.total(); i++) if (b.face(i) == face) count++;
            check(count == 18, "selected face not used exactly 18 times");
        }
        snapshot("round");
        List<Integer> route = TestPath.route(b, player.pool(), -1);
        for (int i = 0; i < route.size(); i++) {
            int id = route.get(i);
            check(b.exposed(id), "route blocked");
            tap("tile-" + id);
            check(!b.present(id), "tile tap missed");
            if (i == 0) {
                tap("tool-1");
                check(b.parked.size() == 1, "park");
                tap("park-" + id);
                check(b.parked.isEmpty(), "retrieve");
            }
            if (i == 1) {
                tap("tool-2");
                check(b.exposed(id), "undo");
                tap("tile-" + id);
            }
        }
        waitForIdleSync();
        check(b.won() && player.pending() && game.page == PRIZE, "pending reward");
        check(player.wins() == 0, "wait for user");
        snapshot("prize");
        record();
    }

    private void record() {
        String data = android.util.Base64.encodeToString(player.encode(), android.util.Base64.NO_WRAP);
        check(activity.getSharedPreferences("expected", 0).edit().putString("bytes",data).commit(), "recording");
    }

    private void restored() {
        String expected = activity.getSharedPreferences("expected", 0).getString("bytes", "");
        check(Arrays.equals(player.encode(), android.util.Base64.decode(expected, android.util.Base64.NO_WRAP)),
                "state changed across process restart");
    }

    private void claim() throws Exception {
        restored();
        check(game.page == PRIZE, "resume at selection");
        int a = player.candidate(0), b = player.candidate(1), c = player.candidate(2);
        int[] groups = game.art.appearances();
        check(groups[a] != groups[b] && groups[a] != groups[c] && groups[b] != groups[c], "different sheep");
        tap("home");
        freshHome();
        check(player.pending() && game.find("rewards") != null, "deferred reward on home");
        snapshot("pending-home");
        tap("rewards");
        check(player.candidate(0) == a && player.candidate(1) == b && player.candidate(2) == c, "same choices");
        tap("pick-skin-0");
        tap("pick-skin-2");
        tap("pick-skin-1");
        snapshot("choice");
        tap("adopt");
        check(game.page == WELCOME && player.wins() == 1 && player.owned(b) == 1 && player.buddy == b, "selected sheep");
        snapshot("welcome");
        tap("flock");
        check(game.gallery.hits.size() == 1 && game.gallery.hits.get(0) == b, "personal flock");
        snapshot("flock");
        tap("member-0");
        tap("close-detail");
        tap("roster");
        check(game.gallery.hits.size() == 1, "roster");
        snapshot("roster");
        check(game.find("import") == null, "roster must not offer imports");
        tap("back");
        tap("back");
        tap("home");
        freshHome();
        check(game.find("rewards") == null, "no duplicate offer");
        tap("play");
        Round active = player.active();
        check(active.total() == 270, "next challenge");
        for (int t = 1; t <= 4; t *= 2) check(active.available(t), "fresh tools");
        for (int i = 0; i < 2; i++) tap("tile-" + open(active));
        tap("tool-1");
        tap("tool-4");
        check(!active.available(1) && !active.available(4) && active.parked.size() == 2, "tool counts");
        snapshot("stored");
        record();
    }

    private int open(Round r) {
        int best = -1, copies = 3;
        for (int id = 0; id < r.total(); id++) if (r.exposed(id)) {
            int count = 0;
            for (int j : r.slots) if (r.face(j) == r.face(id)) count++;
            if (count < copies) { best = id; copies = count; }
        }
        check(best >= 0, "open tile");
        return best;
    }

    private void resume() throws Exception {
        restored();
        check(game.page == HOME && player.active().parked.size() == 2 && player.canContinue(), "resume home");
        check(!player.music && !activity.sounds.track.isPlaying(), "persisted music preference");
        check(game.find("play").label.equals("继续挑战") && game.find("restart").label.equals("新开一局"), "resume actions");
        snapshot("continue");
        Round old = player.active();
        tap("restart");
        tap("cancel");
        restored();
        tap("play");
        check(game.page == GAME && old == player.active(), "continued same game");
        tap("home");
        tap("menu-1");
        drag("option-721", "slot-2", false);
        tap("back");
        tap("save");
        tap("play");
        check(player.pool()[2] == 721 && player.active() == old && old.parked.size() == 2, "editable future set");
        tap("settings");
        tap("restart");
        tap("confirm");
        Round b = player.active();
        check(old.seed != b.seed && old.pattern != b.pattern && b.total() == 270, "new layout");
        snapshot("hard");
        fillTray();
        snapshot("revive");
        onUi(() -> game.back());
        check(game.page == GAME && b.awaitingRevival(), "back answered revival");
        tap("decline");
        snapshot("loss");
        check(b.lost() && !player.canContinue() && game.find("revive") == null, "decline must end game");
        tap("home");
        freshHome();
        check(player.active() == null, "old loss still loaded");
        snapshot("after-loss");
        tap("play");
        check(player.active().seed != b.seed, "start returned to a failed board");
        b = player.active();
        fillTray();
        tap("revive");
        check(b.revived() && b.slots.size() == 4 && b.parked.size() == 3, "revive three");
        for (int t = 1; t <= 4; t *= 2) check(b.available(t), "revival consumed prop");
        snapshot("rescue");
        fillTray();
        check(b.lost() && !player.canContinue(), "failed despite remaining props");
        snapshot("second-loss");
        onUi(() -> game.back());
        freshHome();
        tap("play");
        b = player.active();
        for (int j = 0; j < 3; j++) tap("tile-" + open(b));
        tap("tool-1");
        snapshot("parked");
        int left = b.parked.get(0), centre = b.parked.get(1), right = b.parked.get(2);
        RectF a = game.find("park-" + left).area, c = game.find("park-" + right).area;
        tap("park-" + centre);
        snapshot("parked-gap");
        check(a.equals(game.find("park-" + left).area) && c.equals(game.find("park-" + right).area),
                "reserve recentered");
        tap("tool-2");
        fillTray();
        tap("revive");
        snapshot("stacked-reserve");
        check(b.parked.size() == 6 && b.slots.size() == 4, "two rows of reserve");
        for (int j = 0; j < 3; j++)
            check(game.find("park-" + b.parked.get(j)) == null
                    && game.find("park-" + b.parked.get(j+3)) != null, "reserve tap passed through");
        tap("park-" + b.parked.get(4));
        snapshot("stacked-open");
        check(game.find("park-" + centre) != null && game.find("park-" + left) == null, "reserve reveal");
        tap("home");
        tap("restart");
        tap("confirm");
        check(player.active().remaining() == 270 && player.wins() == 1, "unlimited restarts");
        fillTray(); // Relaunch at the unanswered question.
        record();
    }

    private void assets() throws Exception {
        restored();
        tap("play");
        check(player.active().awaitingRevival(), "lost pending revival");
        tap("revive");
        tap("tool-1");
        check(player.active().parked.size() == 6, "revived before move-out");
        fillTray();
        tap("home");
        freshHome();
        Art art = game.art;
        for (int i = 0; i < art.baseSkins(); i++) {
            int index = i;
            onUi(() -> {
                Bitmap b = art.skin(index);
                check(b.getWidth() > 0 && b.getHeight() > 0, "decode skin");
                if (index == 0) check(b.getPixel(0,0) == 0 && b.getPixel(60,60) == -1, "preserve white wool");
            });
        }
        for (int i = 0; i < art.baseTiles(); i++) {
            int index = i;
            onUi(() -> check(art.tile(index).getWidth() == 120, "decode tile"));
        }
        // A renamed archive must not be unpacked, even if it contains valid images.
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes);
             InputStream src = activity.getAssets().open("art/block_bg.png")) {
            zip.putNextEntry(new ZipEntry("tiles/trick.png"));
            byte[] buffer = new byte[4096];
            int n;
            while ((n = src.read(buffer)) != -1) zip.write(buffer, 0, n);
            zip.closeEntry();
        }
        ImageImport imp = new ImageImport(art, activity.getContentResolver(), value -> {});
        imp.read(new ByteArrayInputStream(bytes.toByteArray()), "伪装的图片.png");
        imp.read(new ByteArrayInputStream(new byte[]{1,2,3}), "坏图.png");
        for (String path : new String[]{"art/skins/0.png", "art/tiles/0.png", "art/blackMask.png", "art/blackMask.png"}) {
            try (InputStream in = activity.getAssets().open(path)) { imp.read(in, "新砖块.png"); }
        }
        check(imp.summary().equals("新增 1 · 重复 3 · 失败 2"), imp.summary());
        onUi(() -> {
            Intent pick = activity.tilePicker();
            check("image/*".equals(pick.getType()) && pick.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false)
                    && !pick.hasExtra(Intent.EXTRA_MIME_TYPES), "image-only multi-select");
            activity.onActivityResult(110, Activity.RESULT_OK,
                    new Intent().setData(android.net.Uri.parse("content://example.invalid/skin")));
            check(!activity.importing, "old skin request accepted");
            art.refresh(player);
            check(art.skinCount() == 745 && art.tileCount() == 737, "tile-only import");
            check(art.tileName(736).equals("新砖块"), "UTF-8 names");
            check(!art.deleteTile(0, player) && !art.renameTile(735, "禁止"), "built-in edit");
            check(!art.renameTile(736, " 　 ") && !art.renameTile(736, "\n"), "blank rename");
            game.draw(canvas);
        });
        String[] names = {"蜂蜜","铃声","星星","小花","礼物","彩带","草莓","小草","叶子","背包"};
        for (int i = 0; i < names.length; i++) {
            ByteArrayOutputStream data = new ByteArrayOutputStream();
            int index = i;
            onUi(() -> check(art.tile(100 + index).compress(Bitmap.CompressFormat.PNG, 100, data), "PNG sample"));
            imp.read(new ByteArrayInputStream(data.toByteArray()), names[i] + ".png");
        }
        onUi(() -> art.refresh(player));
        check(art.tileCount() == 747 && art.skinCount() == 745, "extra tiles " + imp.summary());
        tap("menu-1");
        onUi(() -> game.gallery.search("我的砖块"));
        drag("option-736", "slot-3", false);
        drag("option-740", "slot-5", false);
        drag("option-746", "slot-7", false);
        tap("apply");
        check(player.pool()[3] == 736 && player.pool()[5] == 740 && player.pool()[7] == 746,
                "newly imported tiles selectable");
        tap("play");
        tap("tile-" + open(player.active()));
        tap("tool-1");
        tap("tile-" + open(player.active()));
        tap("home");
        record();
    }

    private AccessibilityNodeInfo dialogNode(String text) {
        for (int i = 0; i < 30; i++) {
            AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            if (root != null) {
                for (AccessibilityNodeInfo item : root.findAccessibilityNodeInfosByText(text))
                    if (text.contentEquals(item.getText() == null ? "" : item.getText())) return item;
            }
            SystemClock.sleep(100);
        }
        throw new AssertionError("Missing dialog item " + text);
    }

    private void typeName(String old, String name) {
        Bundle args = new Bundle();
        args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, name);
        check(dialogNode(old).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args), "enter text");
        check(dialogNode("保存").performAction(AccessibilityNodeInfo.ACTION_CLICK), "save rename");
        waitForIdleSync();
    }

    private void manage() throws Exception {
        restored();
        Art art = game.art;
        Round active = player.active();
        check(active.uses(740) && active.parked.size() == 1 && active.slots.size() == 1, "imported game");
        tap("menu-1");
        onUi(() -> game.gallery.search("我的砖块"));
        drag("option-744", "slot-0", false);
        tap("manage-tiles");
        snapshot("manage-list");
        check(game.find("delete-735") == null && game.find("rename-746") != null, "manage imports only");
        // The number of rows varies by screen height. Wrap to the oldest page.
        tap("prev");
        frame();
        check(game.find("delete-736") != null, "older items");
        tap("next-page");
        onUi(() -> game.tileManager.search("小花"));
        tap("rename-740");
        typeName("小花", "　春日花朵  ");
        check(art.tileName(740).equals("春日花朵"), "rename");
        onUi(() -> game.tileManager.search("春日花朵"));
        snapshot("manage-search");
        tap("delete-740");
        snapshot("delete-confirm");
        tap("cancel-delete");
        check(art.isImported(740), "cancel deleted tile");
        tap("delete-740");
        onUi(() -> game.back());
        check(art.isImported(740), "back deleted tile");
        tap("delete-740");
        tap("confirm-delete");
        check(!art.selectable(740) && art.readable(740) && art.tileCount() == 746, "retired current tile");
        check(player.pool()[5] < 736 && player.pool()[3] == 736 && player.pool()[7] == 746, "repair selected slot");
        check(active.uses(740) && active == player.active() && active.usable(Round.UNDO), "game unchanged");
        onUi(() -> game.tileManager.search("小草"));
        tap("rename-744");
        typeName("小草", " 123 ");
        tap("close");
        frame();
        check(game.gallery.editor.at(0) == 744 && !game.gallery.editor.includes(740), "dirty draft survived");
        tap("undo-edit");
        check(!game.gallery.editor.dirty(), "undo restored deleted ID");
        onUi(() -> game.gallery.search("123"));
        check(game.gallery.hits.contains(744), "renamed numeric tile not searchable");
        tap("back");
        tap("settings");
        tap("import");
        tap("manage-tiles");
        onUi(() -> game.tileManager.search("蜂蜜"));
        tap("delete-737");
        tap("confirm-delete");
        check(!art.readable(737) && art.isImported(746) && art.tileId(art.tileCount() - 1) == 746, "stable IDs");
        tap("close");
        tap("close");
        tap("resume");
        check(game.page == HOME && game.modal == MeadowView.Popup.NONE, "nested return");
        record();
    }

    private void reopen() throws Exception {
        restored();
        Art art = game.art;
        check(art.tileName(744).equals("123") && art.tileName(746).equals("背包"), "durable name");
        check(!art.selectable(740) && !art.readable(737) && art.tileCount() == 745, "durable deletion");
        check(art.readable(740) && player.active().uses(740), "active image lost");
        tap("play");
        snapshot("with-retired");
        tap("tool-2");
        check(player.active().parked.size() == 1 && player.active().slots.isEmpty(), "saved undo");
        tap("home");
        ImageImport imp = new ImageImport(art, activity.getContentResolver(), value -> {});
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        onUi(() -> art.tile(103).compress(Bitmap.CompressFormat.PNG, 100, data));
        imp.read(new ByteArrayInputStream(data.toByteArray()), "重新导入.png");
        onUi(() -> art.refresh(player));
        check(art.isImported(747) && art.tileName(747).equals("重新导入") && !art.isImported(740),
                "reimport reused deleted ID");
        tap("restart");
        tap("confirm");
        check(!art.readable(740) && !player.active().uses(740) && player.active().uses(746), "retirement not purged");
        tap("home");
        tap("menu-1");
        onUi(() -> game.gallery.search("重新导入"));
        drag("option-747", "slot-0", false);
        tap("apply");
        tap("menu-1");
        frame();
        check(game.find("option-747") != null, "page containing sparse ID");
        tap("manage-tiles");
        tap("delete-747");
        tap("confirm-delete");
        check(!art.readable(747) && player.pool()[0] < 736, "last imported ID deleted");
        tap("close");
        tap("back");
        record();
    }

    private void pasture() throws Exception {
        restored();
        check(!game.art.readable(747) && game.art.isImported(746), "high ID deletion on reload");
        // Feed the same model from its public actions, then interact with a multi-page herd.
        onUi(() -> {
            player.reducedMotion = true;
            int lastPattern = player.active().pattern;
            for (int i = 0; i < 16; i++) {
                int previous = lastPattern;
                check(player.start(), "start herd test");
                Round deal = player.active();
                lastPattern = deal.pattern;
                for (int tile : TestPath.route(deal, player.pool(), previous))
                    check(player.pick(tile), "herd test pick");
                check(player.adopt(i % 3) >= 0, "herd test adopt");
            }
            game.show(HOME);
        });
        tap("menu-2");
        snapshot("many");
        tap("member-11");
        tap("next-page");
        snapshot("history");
        tap("close-detail");
        snapshot("grazing");
        tap("prev");
        tap("roster-button");
        snapshot("by-skin");
    }

    /** Inspect actual Canvas draws before higher tiles overpaint lower ones. */
    private final class BoardCanvas extends Canvas {
        private final Round board;
        private int next, faces;
        private boolean needsShade;
        private RectF base;
        private final RectF[] squares;
        BoardCanvas(Round r) { super(screen); board = r; squares = new RectF[r.total()]; }

        @Override public void drawBitmap(Bitmap image, Rect src, RectF dst, Paint paint) {
            if (needsShade) {
                check(image == game.art.shade && dst.equals(squares[next - 1]) && paint.getAlpha() == 255,
                        "shade must cover the artwork and lip together");
                needsShade = false;
            } else if (faces < board.remaining()) {
                if (image == game.art.boardBlock && base != null) {
                    check(dst.equals(base), "partial lip left its tile");
                } else if (image == game.art.boardBlock || image == game.art.boardFace) {
                    check(base == null, "base without artwork");
                    while (next < board.total() && !board.present(next)) next++;
                    base = squares[next] = new RectF(dst);
                } else if (base != null) {
                    check(image == game.art.tile(board.face(next)) && paint.getAlpha() == 255,
                            "changed face or draw order");
                    check(Math.abs(dst.width() / base.width() - .84f) < .001f
                            && Math.abs(dst.centerX() - base.centerX()) < .001f
                            && Math.abs(dst.top + dst.width()/2 - (base.centerY() - base.height()/36f)) < .001f,
                            "artwork offset");
                    needsShade = !board.exposed(next++);
                    faces++;
                    base = null;
                } else check(image != game.art.shade, "extra shade on exposed tile");
            }
            super.drawBitmap(image, src, dst, paint);
        }
    }

    private void checkSurface() {
        Round r = player.active();
        BoardCanvas trace = new BoardCanvas(r);
        game.draw(trace);
        check(trace.faces == r.remaining() && !trace.needsShade, "missing face or shade");
        for (int id = 0; id < r.total(); id++) {
            MeadowView.Target t = game.find("tile-" + id);
            check((t != null) == r.exposed(id), "hidden or missing target in " + r.pattern);
            if (t == null) continue;
            check(t.area.equals(trace.squares[id]), "painted square and hitbox differ");
            checkLip(r, id, t.area);
            if (game.pileLayout() == Deal.Piles.SIDES) check(t.area.width() >= 38, "small tile on short screen");
            check(t.area.left > 0 && t.area.right < Ink.WIDTH && t.area.top > 86
                    && t.area.bottom < game.board.messageY() - 22, "outside play area " + r.pattern);
        }
    }

    // Inspect both halves after *all* faces have been composited. A staggered
    // neighbour can hide just one half, independent of their paint order.
    private void checkLip(Round r, int id, RectF tile) {
        Round.Place p = r.place(id);
        int y = Math.round(game.originY + (tile.bottom - tile.height() / 18) * game.scale);
        for (int side = -1; side <= 1; side += 2) {
            float offset = side * .30f;
            float sample = p.x + offset * Round.UNIT;
            boolean flush = false;
            for (int j = 0; j < r.total(); j++) {
                Round.Place q = r.place(j);
                if (r.present(j) && q.y == p.y + Round.UNIT && Math.abs(q.x - sample) < Round.UNIT / 2
                        && q.pile == p.pile && q.layer == p.layer) {
                    flush = true;
                    break;
                }
            }
            int x = Math.round(game.originX + (tile.centerX() + offset * tile.width()) * game.scale);
            int pixel = screen.getPixel(x, y);
            boolean green = Color.green(pixel) > Color.red(pixel) + 20 && Color.green(pixel) > Color.blue(pixel) + 80;
            check(green != flush, "wrong lip on " + id + " side " + side + " in " + r.pattern);
        }
    }

    private RectF[] tileTargets(Round r) {
        RectF[] targets = new RectF[r.total()];
        for (int id = 0; id < r.total(); id++) {
            MeadowView.Target target = game.find("tile-" + id);
            if (target != null) targets[id] = new RectF(target.area);
        }
        return targets;
    }

    private void captureLayers(Round r) throws Exception {
        snapshot("layout-" + r.pattern);
        byte[] initial = player.encode();
        for (int layer = 1; layer <= 3; layer++) {
            int skip = layer;
            onUi(() -> TestPath.belowLayers(r, skip, this::checkSurface));
            // This is a diagram of the board. The tray and progress bar
            // have no meaning when entire layers are lifted together.
            int top = Math.round(game.originY + 82 * game.scale);
            int bottom = Math.round(game.originY + (game.board.messageY() - 24) * game.scale);
            Bitmap field = Bitmap.createBitmap(screen, 0, top, screen.getWidth(), bottom - top);
            writeImage("layer" + layer + "-" + r.pattern, field);
            field.recycle();
        }
        check(Arrays.equals(initial, player.encode()), "cross-section changed saved round");
    }

    private void difficulty() throws Exception {
        freshHome();
        check(player.difficulty == Deal.Difficulty.NORMAL && game.find("difficulty-1").label.contains("已选"),
                "default normal");
        onUi(() -> player.reducedMotion = true);
        snapshot("choose");
        tap("difficulty-0");
        tap("play");
        Round easy = player.active();
        check(easy.difficulty == Deal.Difficulty.EASY && easy.total() == 135, "easy launch");
        onUi(this::checkSurface);
        snapshot("easy");
        tap("tile-" + open(easy));
        tap("home");
        snapshot("continue-easy");
        tap("restart");
        tap("difficulty-2");
        tap("cancel");
        check(player.difficulty == Deal.Difficulty.EASY && player.active() == easy, "cancel changed round");
        tap("play");
        check(player.active() == easy && easy.remaining() == 134, "changed resumed difficulty");
        tap("settings");
        tap("restart");
        tap("difficulty-1");
        snapshot("redeal");
        tap("confirm");
        Round normal = player.active();
        check(normal.difficulty == Deal.Difficulty.NORMAL && normal.total() == 180, "normal launch");
        onUi(this::checkSurface);
        snapshot("normal");
        fillTray();
        tap("decline");
        tap("again");
        tap("difficulty-2");
        tap("confirm");
        check(player.active().difficulty == Deal.Difficulty.HARD && player.active().total() == 270, "hard retry");
        onUi(this::checkSurface);
        snapshot("hard");
        tap("home");
        tap("restart");
        tap("difficulty-0");
        tap("confirm");
        onUi(() -> {
            Round b = player.active();
            for (int id : TestPath.route(b, player.pool(), -1)) check(player.pick(id), "easy win");
            game.rewards();
        });
        tap("pick-skin-1");
        tap("adopt");
        tap("next");
        tap("difficulty-1");
        tap("confirm");
        check(player.active().total() == 180 && player.wins() == 1, "post-win difficulty");
    }

    private void layouts(boolean capture) throws Exception {
        boolean[] seen = new boolean[Deal.PATTERNS.length];
        int unique = 0;
        boolean checkedLayers = false;
        onUi(() -> {
            player.difficulty = Deal.Difficulty.HARD;
            int[] types = new int[Deal.KINDS];
            for (int i = 0; i < types.length; i++) types[i] = i;
            player.select(types);
            player.reducedMotion = true;
        });
        // The previous phases may have stopped partway through a cycle.
        for (int attempt = 0; unique < seen.length && attempt < 2 * seen.length; attempt++) {
            onUi(() -> {
                check(player.start(game.pileLayout()), "start surface");
                game.board.newRound();
                game.show(GAME);
                checkSurface();
            });
            Round r = player.active();
            if (seen[r.pattern]) continue;
            seen[r.pattern] = true;
            unique++;
            if (capture) captureLayers(r);
            List<Integer> path = TestPath.route(r, player.pool(), -1);
            onUi(() -> {
                for (int i = 0; i < 135; i++) check(player.pick(path.get(i)), "halfway move");
                checkSurface();
            });
            if (capture) snapshot("halfway-" + r.pattern);
            onUi(() -> {
                check(r.use(Round.UNDO), "undo reveal");
                checkSurface();
                RectF[] targets = tileTargets(r);
                check(r.use(Round.SHUFFLE), "shuffle halfway");
                checkSurface();
                check(Arrays.equals(targets, tileTargets(r)), "shuffle changed tap targets");
            });
            if (!checkedLayers) checkedLayers = checkDifferentLayers(r);
        }
        check(unique == seen.length, "missing motifs");
        check(checkedLayers, "no touching pair across layers");
        checkJoinedTiles();
        checkPartialReveal();
        checkShuffleAnimation();
    }

    private void checkShuffleAnimation() throws Exception {
        onUi(game::start);
        Round r = player.active();
        int pattern = r.pattern;
        for (int i = 0; i < 4; i++) tap("tile-" + open(r));
        tap("tool-1");
        snapshot("shuffle-before");
        RectF[] targets = tileTargets(r);
        RectF spot = game.find("park-" + r.parked.get(0)).area;
        onUi(() -> player.reducedMotion = false);
        // Sample the middle frame before returning to the event queue. A
        // slow emulator may already have finished the motion after a sleep.
        tap("tool-4", () -> {
            check(!r.available(Round.SHUFFLE), "shuffle was not activated");
            game.drawFrame(canvas, game.now + ShuffleMotion.DURATION / 2);
            check(game.targets.isEmpty(), "card selectable during shuffle");
        });
        writeImage("shuffle-circle", screen);
        SystemClock.sleep(ShuffleMotion.DURATION);
        snapshot("shuffle-after");
        check(Arrays.equals(targets, tileTargets(r)), "animated shuffle changed tap targets");
        check(r.pattern == pattern && r.parked.size() == 3 && r.slots.size() == 1
                && spot.equals(game.find("park-" + r.parked.get(0)).area), "shuffle moved reserve");
        onUi(() -> {
            player.reducedMotion = true;
            checkSurface();
        });
    }

    private boolean checkDifferentLayers(Round r) throws Exception {
        for (int i = 0; i < r.total(); i++) if (r.exposed(i) && r.place(i).pile == 0) {
            Round.Place p = r.place(i);
            for (int j = 0; j < r.total(); j++) if (r.exposed(j) && r.place(j).pile == 0) {
                Round.Place q = r.place(j);
                if (p.layer == q.layer || q.y != p.y + Round.UNIT || Math.abs(q.x - p.x) >= Round.UNIT) continue;
                snapshot("edge-layers");
                RectF lower = new RectF(game.find("tile-" + j).area);
                int x = (int) Math.ceil(game.originX + lower.left * game.scale);
                int y = (int) Math.ceil(game.originY + lower.top * game.scale);
                int w = (int) (lower.width() * game.scale) - 1;
                Bitmap before = Bitmap.createBitmap(screen, x, y, w, w);
                tap("tile-" + i);
                frame();
                check(!r.present(i) && game.find("tile-" + j).area.equals(lower), "lower hitbox changed");
                Bitmap after = Bitmap.createBitmap(screen, x, y, w, w);
                check(before.sameAs(after), "upper lip painted into a playable tile on another layer");
                before.recycle();
                after.recycle();
                tap("tile-" + j);
                check(!r.present(j), "lower tile not playable");
                return true;
            }
        }
        return false;
    }

    private void checkJoinedTiles() throws Exception {
        onUi(game::start);
        Round r = player.active();
        for (int i = 0; i < r.total(); i++) if (r.exposed(i) && r.place(i).pile == 0) {
            Round.Place p = r.place(i);
            for (int j = 0; j < r.total(); j++) if (r.exposed(j)) {
                Round.Place q = r.place(j);
                if (q.layer != p.layer || q.x != p.x || q.y != p.y + Round.UNIT) continue;
                snapshot("edge-joined");
                RectF face = new RectF(game.find("tile-" + i).area);
                checkLip(r, i, face);
                tap("tile-" + j);
                snapshot("edge-gap");
                check(game.find("tile-" + i).area.equals(face), "face shifted after opening a gap");
                checkLip(r, i, face);
                tap("tool-2");
                snapshot("edge-undo");
                check(r.exposed(j), "neighbour missing after undo");
                checkLip(r, i, face);
                return;
            }
        }
        throw new AssertionError("no touching pair");
    }

    private void checkPartialReveal() throws Exception {
        onUi(game::start);
        Round r = player.active();
        int[] seam = TestPath.seam(r);
        int lower = seam[0];
        snapshot("seam-before");
        Bitmap changed = Bitmap.createBitmap(screen.getWidth(), screen.getHeight(), screen.getConfig());
        onUi(() -> {
            TestPath.withAlternateFace(r, lower, () -> game.draw(new Canvas(changed)));
            check(screen.sameAs(changed), "fully covered artwork leaked between tiles");
        });
        for (int i = 1; i < seam.length - 1; i++) tap("tile-" + seam[i]);
        snapshot("seam-partial");
        check(r.covers(lower) == 1 && game.find("tile-" + lower) == null, "premature tap");
        onUi(() -> {
            TestPath.withAlternateFace(r, lower, () -> game.draw(new Canvas(changed)));
            check(!screen.sameAs(changed), "partly visible artwork replaced or hidden");
        });
        changed.recycle();
        tap("tile-" + seam[seam.length - 1]);
        snapshot("seam-open");
        check(r.exposed(lower) && game.find("tile-" + lower) != null, "missing revealed tile");
        tap("tool-2");
        snapshot("seam-undo");
        check(!r.exposed(lower) && game.find("tile-" + lower) == null, "undo failed to restore cover");
    }

    private void music() throws Exception {
        MediaPlayer track = activity.sounds.track;
        check(track != null && track.isLooping() && !player.music && !track.isPlaying(), "music starts muted");
        tap("settings");
        tap("music");
        tap("resume");
        check(player.music && !player.sound && track.isPlaying(), "music with effects off");
        SystemClock.sleep(400);
        int before = track.getCurrentPosition();
        tap("menu-1");
        tap("next-page");
        tap("back");
        SystemClock.sleep(260);
        check(track == activity.sounds.track && track.getCurrentPosition() > before, "continuous across screens");
        CountDownLatch seek = new CountDownLatch(1);
        onUi(() -> {
            track.setOnSeekCompleteListener(mp -> seek.countDown());
            track.seekTo(track.getDuration() - 850);
        });
        check(seek.await(5, TimeUnit.SECONDS), "seek for loop test");
        int nearEnd = track.getCurrentPosition();
        check(nearEnd > track.getDuration() - 2500, "near end of music");
        SystemClock.sleep(2000);
        int looped = track.getCurrentPosition();
        check(looped < 4000 && track.isPlaying(), "music did not loop: " + nearEnd + " to " + looped);
        onUi(() -> callActivityOnPause(activity));
        check(!track.isPlaying(), "paused in background");
        int stopped = track.getCurrentPosition();
        SystemClock.sleep(330);
        check(Math.abs(stopped - track.getCurrentPosition()) < 120, "position changed in background");
        onUi(() -> callActivityOnResume(activity));
        SystemClock.sleep(500);
        check(track.isPlaying() && track.getCurrentPosition() > stopped, "resumed without restart");
        tap("settings");
        tap("music");
        check(!track.isPlaying() && !player.music, "stop music");
        tap("resume");
    }
}
