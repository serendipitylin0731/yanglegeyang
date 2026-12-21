package com.cloudmeadow.game;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.media.MediaPlayer;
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
                case "pasture": pasture(); break;
                case "music": music(); break;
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
        File file = new File(activity.getFilesDir(), name + ".png");
        try (FileOutputStream out = new FileOutputStream(file)) {
            check(screen.compress(Bitmap.CompressFormat.PNG, 100, out), "PNG");
        }
    }

    private void play() throws Exception {
        check(game.page == HOME && player.active() == null && player.wins() == 0, "Use a fresh debug app");
        check(game.find("play").label.equals("新开一局") && game.find("restart") == null, "first home");
        snapshot("home");
        tap("help");
        snapshot("instructions");
        tap("ok");
        tap("settings");
        snapshot("settings");
        check(game.find("mode-0") == null && player.music, "no difficulty selector");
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
        check(player.active().remaining() == 270 && player.wins() == 1, "unlimited restarts");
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
            art.refresh(player);
            check(art.skinCount() == 746 && art.tileCount() == 737, "extended library");
            check(player.owned(745) == 0, "new skin should not be owned");
            check(art.skinName(745).equals("新伙伴") && art.tileName(736).equals("新砖块"), "UTF-8 names");
            game.draw(canvas);
        });
        tap("menu-1");
        onUi(() -> game.gallery.search("新砖块"));
        drag("option-736", "slot-3", false);
        tap("apply");
        check(player.pool()[3] == 736, "newly imported tile selectable");
    }

    private void pasture() throws Exception {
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
