package com.cloudmeadow.game;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.Log;
import android.view.MotionEvent;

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
                case "pasture": pasture(); break;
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

    private void tap(String id) {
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
        });
    }

    private void snapshot(String name) throws Exception {
        frame();
        File file = new File(activity.getFilesDir(), name + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            check(screen.compress(Bitmap.CompressFormat.PNG, 100, out), "PNG");
        }
    }

    private void play() throws Exception {
        check(game.page == HOME && player.active() == null && player.wins() == 0, "Use a fresh debug app");
        tap("help");
        snapshot("instructions");
        tap("ok");
        tap("settings");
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
        tap("group-2");
        tap("apply");
        check(player.pool().length == 736, "all 736 tiles");
        tap("menu-1");
        tap("group-3");
        tap("select-1");
        tap("next-page");
        tap("select-19");
        tap("selected");
        check(game.gallery.hits.equals(Arrays.asList(1,19)), "mix themes");
        tap("select-1");
        check(game.gallery.hits.equals(Arrays.asList(19)), "selected items stay in sync");
        tap("selected");
        tap("select-1");
        tap("apply");
        check(Arrays.equals(player.pool(), new int[]{1,19}), "apply individual choices");
        tap("menu-1");
        onUi(() -> game.gallery.search("星际漫游"));
        check(game.gallery.hits.size() == 16, "last theme name");
        tap("group-0");
        tap("apply");
        check(player.pool()[0] == 720 && player.pool().length == 16, "select a theme");
        tap("play");
        Round b = player.active();
        check(game.page == GAME && b.total() == 72, "first game");
        snapshot("round");
        List<Integer> route = TestPath.first(b, player.pool());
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
        tap("back");
        tap("back");
        tap("next");
        Round active = player.active();
        check(active.level == 2 && active.total() == 108, "next level");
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
        check(game.page == GAME && player.active().parked.size() == 2, "resume round");
        Round old = player.active();
        tap("settings");
        tap("mode-2");
        tap("restart");
        tap("confirm");
        Round b = player.active();
        check(old.seed != b.seed && old.pattern != b.pattern && b.level == 2 && b.total() == 240, "new layout");
        snapshot("hard");
        for (int j = 0; j < 20 && !b.full(); j++) tap("tile-" + open(b));
        check(b.full(), "fill hand");
        snapshot("loss");
        tap("save-undo");
        check(!b.full() && !b.available(Round.UNDO), "rescue undo");
        for (int j = 0; j < 20 && !b.full(); j++) tap("tile-" + open(b));
        tap("save-park");
        check(b.slots.size() == 4 && b.parked.size() == 3, "rescue park");
        snapshot("rescue");
        tap("home");
        tap("restart");
        tap("confirm");
        check(player.active().remaining() == 240 && player.wins() == 1, "unlimited restarts");
    }

    private void assets() throws Exception {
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
        // Mixed ZIP, duplicate supplied art, a broken image and a macOS resource fork.
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            String[] names = {"skin/已有.png","block/theme0/block_1.png","__MACOSX/._x.png","skin/坏图.png",
                    "skins/新伙伴.png","tiles/新砖块.png","tiles/重复.png"};
            String[] data = {"art/skins/0.png", "art/tiles/0.png", null, null, "art/block_bg.png",
                    "art/blackMask.png","art/blackMask.png"};
            for (int i = 0; i < names.length; i++) {
                zip.putNextEntry(new ZipEntry(names[i]));
                if (data[i] != null) try (InputStream source = activity.getAssets().open(data[i])) {
                    byte[] buffer = new byte[4096];
                    int n;
                    while ((n = source.read(buffer)) != -1) zip.write(buffer, 0, n);
                } else zip.write(new byte[]{1,2,3});
                zip.closeEntry();
            }
        }
        ImageImport imp = new ImageImport(art, true, activity.getContentResolver(), value -> {});
        imp.read(new ByteArrayInputStream(bytes.toByteArray()), "测试.zip");
        check(imp.summary().equals("新增 2 · 重复 3 · 失败 1"), imp.summary());
        onUi(() -> {
            art.reload();
            check(art.skinCount() == 746 && art.tileCount() == 737, "extended library");
            check(art.skinName(745).equals("新伙伴") && art.tileName(736).equals("新砖块"), "UTF-8 names");
        });
    }

    private void pasture() throws Exception {
        // Feed the same model from its public actions, then interact with a multi-page herd.
        onUi(() -> {
            player.mode = 0;
            player.reducedMotion = true;
            player.select(new int[]{0});
            for (int i = 0; i < 16; i++) {
                check(player.start(), "start herd test");
                Round deal = player.active();
                while (!player.pending()) check(player.pick(open(deal)), "herd test pick");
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
}
