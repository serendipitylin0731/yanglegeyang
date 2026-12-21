package com.cloudmeadow.game;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import com.cloudmeadow.game.core.Player;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    interface Entry { void accept(String text); }
    private static final int PICK_TILES = 111;
    private final ExecutorService imports = Executors.newSingleThreadExecutor();
    Art art;
    Player player;
    Sounds sounds;
    SaveStore store;
    MeadowView game;
    String importStatus = "";
    boolean importing;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        art = new Art(this);
        store = new SaveStore(this);
        player = store.load(art);
        player.appearances(art.appearances());
        art.releaseUnused(player);
        sounds = new Sounds(this, player);
        game = new MeadowView(this);
        Window window = getWindow();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            window.setNavigationBarContrastEnforced(false);
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= 26)
                flags |= View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            else window.setNavigationBarColor(Color.rgb(61,97,61));
            window.getDecorView().setSystemUiVisibility(flags);
        }
        game.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets safe = insets.getInsetsIgnoringVisibility(
                        WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                game.insets(safe.left, safe.top, safe.right, safe.bottom);
            } else {
                game.insets(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        setContentView(game);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = window.getInsetsController();
            if (controller != null) {
                int flags = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(flags, flags);
            }
        }
        if (Build.VERSION.SDK_INT >= 33)
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    () -> { if (!game.back()) finish(); });
    }

    @Override public void onBackPressed() {
        if (!game.back()) super.onBackPressed();
    }

    @Override protected void onPause() {
        game.cancelTouch();
        store.flush(player);
        sounds.pause();
        super.onPause();
    }
    @Override protected void onResume() {
        super.onResume();
        sounds.resume();
        game.invalidate();
    }
    @Override protected void onDestroy() {
        imports.shutdownNow();
        sounds.close();
        if (!importing) art.close();
        super.onDestroy();
    }
    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (art != null) art.trim();
    }

    void ask(String title, String hint, String current, boolean numeric, Entry result) {
        ask(title, hint, current, numeric, false, result);
    }

    void askName(String current, Entry result) {
        ask("砖块改名", "输入新名称", current, false, true, result);
    }

    private void ask(String title, String hint, String current, boolean numeric, boolean rename, Entry result) {
        EditText field = new EditText(this);
        int margin = (int)(getResources().getDisplayMetrics().density * 23);
        field.setSingleLine();
        field.setHint(hint);
        field.setText(current);
        field.setSelectAllOnFocus(true);
        field.setInputType(numeric ? InputType.TYPE_CLASS_NUMBER : InputType.TYPE_CLASS_TEXT);
        field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(rename ? 100 : 50)});
        field.setImeOptions(numeric || rename ? EditorInfo.IME_ACTION_DONE : EditorInfo.IME_ACTION_SEARCH);
        FrameLayout box = new FrameLayout(this);
        box.setPadding(margin, margin/2, margin, 0);
        box.addView(field);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setNegativeButton("取消", null)
                .setPositiveButton(numeric ? "跳转" : rename ? "保存" : "搜索", null)
                .create();
        Runnable submit = () -> {
            if (!dialog.isShowing()) return;
            String input = field.getText().toString();
            if (rename) {
                if (Art.cleanName(input).isEmpty()) { field.setError("名称不能为空"); return; }
                if (input.codePointCount(0, input.length()) > 50) { field.setError("最多输入 50 个字"); return; }
                input = Art.cleanName(input);
            }
            dialog.dismiss();
            result.accept(input);
        };
        field.setOnEditorActionListener((text, action, event) -> {
            if (action == EditorInfo.IME_ACTION_DONE || action == EditorInfo.IME_ACTION_SEARCH
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER && event.getAction() == KeyEvent.ACTION_DOWN)) {
                submit.run();
                return true;
            }
            return false;
        });
        if (dialog.getWindow() != null)
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> submit.run());
        field.requestFocus();
    }

    void credits() {
        StringBuilder content = new StringBuilder(getString(R.string.app_name) + "  " + getString(R.string.version_name)
                + "\n\n皮肤、砖块来自本地素材包 skin.zip 和 block.zip，背景音乐来自本地音频文件。图片与音乐归各自权利人所有。本应用为独立项目。\n\n");
        for (String name : new String[]{"licenses/fluent-emoji.txt", "licenses/zcool.txt"}) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(getAssets().open(name), StandardCharsets.UTF_8))) {
                content.append(name.contains("fluent") ? "界面图标 · Fluent Emoji\n" : "标题字体 · 站酷快乐体\n");
                String line;
                while ((line = br.readLine()) != null) content.append(line).append('\n');
                content.append('\n');
            } catch (IOException ignored) { /* Source builds can omit the optional UI art. */ }
        }
        TextView text = new TextView(this);
        text.setText(content);
        text.setTextSize(14);
        int pad = (int)(22 * getResources().getDisplayMetrics().density);
        text.setPadding(pad,pad,pad,pad);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(text);
        new AlertDialog.Builder(this).setTitle("素材来源").setView(scroll).setPositiveButton("完成", null).show();
    }

    Intent tilePicker() {
        Intent pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        pick.addCategory(Intent.CATEGORY_OPENABLE);
        pick.setType("image/*");
        pick.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        return pick;
    }

    void openFiles() {
        if (importing) { game.note("正在导入砖块"); return; }
        try { startActivityForResult(tilePicker(), PICK_TILES); }
        catch (android.content.ActivityNotFoundException e) { game.note("未找到系统文件选择器"); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || request != PICK_TILES) return;
        List<Uri> items = new ArrayList<>();
        ClipData clips = data.getClipData();
        if (clips != null) {
            for (int i = 0; i < clips.getItemCount(); i++) {
                Uri uri = clips.getItemAt(i).getUri();
                if (uri != null) items.add(uri);
            }
        } else if (data.getData() != null) items.add(data.getData());
        if (items.isEmpty() || importing) return;
        importing = true;
        int oldTiles = art.tileCount();
        importStatus = "正在读取图片";
        game.invalidate();
        imports.execute(() -> {
            ImageImport worker = new ImageImport(art, getContentResolver(),
                    s -> runOnUiThread(() -> {
                        if (isDestroyed()) return;
                        importStatus = s;
                        game.invalidate();
                    }));
            String status = worker.run(items);
            runOnUiThread(() -> {
                importing = false;
                if (isDestroyed()) { art.close(); return; }
                art.refresh(player);
                importStatus = status;
                game.save();
                if (game.page == MeadowView.Page.TILES && art.tileCount() > oldTiles)
                    game.gallery.refreshAfterImport(oldTiles);
                if (game.modal == MeadowView.Popup.MANAGE_TILES)
                    game.tileManager.afterImport(art.tileCount() > oldTiles);
                if (game.modal != MeadowView.Popup.IMPORT) game.note(status);
                game.invalidate();
            });
        });
    }
}
