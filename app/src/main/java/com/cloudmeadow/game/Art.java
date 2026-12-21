package com.cloudmeadow.game;

import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.LruCache;

import com.cloudmeadow.game.core.Player;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Only compressed art and a small index live in the APK. Bitmaps are decoded on demand. */
final class Art extends SQLiteOpenHelper {
    private final AssetManager assets;
    final Bitmap field, block, mask;
    final Typeface display;
    private final List<String[]> skins = new ArrayList<>(), themes = new ArrayList<>();
    private final List<Extra> moreSkins = new ArrayList<>(), moreTiles = new ArrayList<>();
    private final Set<String> embedded = new HashSet<>();
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };

    private static final class Extra {
        final long row;
        final String name;
        Extra(long row, String name) { this.row = row; this.name = name; }
    }

    Art(Context context) {
        super(context.getApplicationContext(), "meadow-art.sqlite", null, 1);
        assets = context.getAssets();
        Typeface typeface;
        try { typeface = Typeface.createFromAsset(assets, "kuai.ttf"); }
        catch (RuntimeException e) { typeface = Typeface.DEFAULT_BOLD; }
        display = typeface;
        Bitmap bg = optional("pasture.webp");
        field = bg != null ? bg : fallbackBackground();
        block = file("art/block_bg.png");
        mask = file("art/blackMask.png");
        loadIndex("art/skins.tsv", skins);
        loadIndex("art/themes.tsv", themes);
        for (String[] s : skins) embedded.add(s[3]);
        loadIndex("art/tile-digests.txt", null);
        reload();
    }

    private void loadIndex(String name, List<String[]> dest) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(assets.open(name), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (dest == null) embedded.add(line);
                else dest.add(line.split("\t"));
            }
        } catch (IOException e) { throw new IllegalStateException("Missing index " + name, e); }
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE art (id INTEGER PRIMARY KEY, skin INTEGER NOT NULL, "
                + "name TEXT NOT NULL, digest TEXT NOT NULL, image BLOB NOT NULL, UNIQUE(skin,digest))");
    }
    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int version) { }

    boolean contains(boolean skin, String digest) {
        if (embedded.contains(digest)) return true;
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id FROM art WHERE skin=? AND digest=?",
                new String[]{skin ? "1" : "0", digest})) {
            return c.moveToFirst();
        }
    }

    boolean add(boolean skin, String name, String digest, byte[] data) {
        ContentValues v = new ContentValues();
        v.put("skin", skin ? 1 : 0);
        v.put("name", name);
        v.put("digest", digest);
        v.put("image", data);
        return getWritableDatabase().insertWithOnConflict("art", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    // Called on the UI thread. Never expose a bigger library with the previous ownership table.
    void refresh(Player player) {
        reload();
        player.expand(skinCount(), tileCount());
        player.appearances(appearances());
    }

    // Entries are append-only. Reload the metadata after a batch, never all the bitmaps.
    private void reload() {
        moreSkins.clear();
        moreTiles.clear();
        try (Cursor c = getReadableDatabase().rawQuery("SELECT id, skin, name FROM art ORDER BY id", null)) {
            while (c.moveToNext()) {
                (c.getInt(1) == 1 ? moreSkins : moreTiles).add(new Extra(c.getLong(0), c.getString(2)));
            }
        }
    }

    int[] appearances() {
        int[] groups = new int[skinCount()];
        for (int i = 0; i < groups.length; i++)
            groups[i] = i < skins.size() ? Integer.parseInt(skins.get(i)[2]) : i;
        return groups;
    }

    int baseSkins() { return skins.size(); }
    int baseTiles() { return 16 * themes.size(); }
    int skinCount() { return baseSkins() + moreSkins.size(); }
    int tileCount() { return baseTiles() + moreTiles.size(); }
    int pages() { return (tileCount() + 15) / 16; }
    String skinName(int id) { return id < baseSkins() ? skins.get(id)[1] : moreSkins.get(id - baseSkins()).name; }
    String skinCode(int id) { return id < baseSkins() ? skins.get(id)[0] : "新" + (id - baseSkins() + 1); }
    String tileName(int id) { return id < baseTiles() ? themes.get(id / 16)[2 + id % 16] : moreTiles.get(id - baseTiles()).name; }
    String themeName(int page) { return page < themes.size() ? themes.get(page)[1] : "我的砖块 " + (page - themes.size() + 1); }
    String themeCode(int page) { return page < themes.size() ? themes.get(page)[0] : "新" + (page - themes.size() + 1); }
    Bitmap skin(int id) { return id < baseSkins() ? file("art/skins/" + id + ".png") : imported(moreSkins.get(id - baseSkins())); }
    Bitmap tile(int id) { return id < baseTiles() ? file("art/tiles/" + id + ".png") : imported(moreTiles.get(id - baseTiles())); }

    Bitmap icon(String name) {
        String key = "icons/" + name + ".webp";
        Bitmap found = cache.get(key);
        if (found != null) return found;
        Bitmap image = optional(key);
        if (image == null) image = fallbackIcon(name);
        cache.put(key, image);
        return image;
    }

    private Bitmap imported(Extra item) {
        String key = "custom" + item.row;
        Bitmap b = cache.get(key);
        if (b == null) {
            try (Cursor c = getReadableDatabase().rawQuery("SELECT image FROM art WHERE id=?",
                    new String[]{String.valueOf(item.row)})) {
                if (c.moveToFirst()) {
                    byte[] data = c.getBlob(0);
                    b = BitmapFactory.decodeByteArray(data, 0, data.length);
                }
            }
            if (b == null) return icon("flower");
            cache.put(key, b);
        }
        return b;
    }

    private Bitmap optional(String key) {
        try (InputStream is = assets.open(key)) { return BitmapFactory.decodeStream(is); }
        catch (IOException ignored) { return null; }
    }

    private Bitmap file(String key) {
        Bitmap image = cache.get(key);
        if (image == null) {
            image = optional(key);
            if (image == null) throw new IllegalStateException("Invalid bitmap " + key);
            if (key.startsWith("art/skins/")) image = sprite(image);
            cache.put(key, image);
        }
        return image;
    }

    /** Older sheets use opaque white at the border. Resolve that matte in the
     * display cache only, keeping enclosed highlights and the wool opaque. */
    static Bitmap sprite(Bitmap original) {
        int w = original.getWidth(), h = original.getHeight();
        if (original.getPixel(0,0) != -1 || original.getPixel(w-1,0) != -1
                || original.getPixel(0,h-1) != -1 || original.getPixel(w-1,h-1) != -1)
            return original;
        int[] rgba = new int[w*h];
        int[] pending = new int[w*h];
        original.getPixels(rgba, 0, w, 0, 0, w, h);
        int limit = 0;
        for (int x = 0; x < w; x++) {
            limit = outside(rgba, pending, limit, x);
            limit = outside(rgba, pending, limit, x + w*(h-1));
        }
        for (int y = 1; y < h-1; y++) {
            limit = outside(rgba, pending, limit, y*w);
            limit = outside(rgba, pending, limit, y*w + w-1);
        }
        for (int start = 0; start < limit; start++) {
            int i = pending[start];
            if (i % w != 0) limit = outside(rgba, pending, limit, i-1);
            if (i % w != w-1) limit = outside(rgba, pending, limit, i+1);
            if (i >= w) limit = outside(rgba, pending, limit, i-w);
            if (i < w*(h-1)) limit = outside(rgba, pending, limit, i+w);
        }
        return Bitmap.createBitmap(rgba, w, h, Bitmap.Config.ARGB_8888);
    }

    private static int outside(int[] pixels, int[] pending, int n, int i) {
        int c = pixels[i];
        if ((c >>> 24) != 255) return n;
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        int min = Math.min(r, Math.min(g, b));
        if (min > 234) {
            pixels[i] = 0;
            pending[n++] = i;
        } else if (min > 0 && Math.max(r, Math.max(g, b)) - min < 5) {
            pixels[i] = (255 - min) << 24;
        }
        return n;
    }

    // Source builds without the optional UI art use system glyphs and an in-memory sky.
    private Bitmap fallbackIcon(String name) {
        String text;
        switch (name) {
            case "gear": text = "⚙"; break;
            case "house": text = "🏠"; break;
            case "book": text = "📚"; break;
            case "gift": text = "🎁"; break;
            case "palette": text = "🎨"; break;
            case "bag": text = "🎒"; break;
            case "confetti": text = "🎉"; break;
            case "stars": text = "✨"; break;
            case "bell": text = "🔔"; break;
            case "clover": text = "🍀"; break;
            case "ribbon": text = "🎀"; break;
            case "plant": text = "🌱"; break;
            default: text = "🌼";
        }
        Bitmap b = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setTextSize(96);
        p.setTextAlign(Paint.Align.CENTER);
        new Canvas(b).drawText(text, 64, 64 - (p.ascent() + p.descent()) / 2, p);
        return b;
    }

    private Bitmap fallbackBackground() {
        Bitmap b = Bitmap.createBitmap(420, 880, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        p.setShader(new LinearGradient(0, 0, 0, 880, new int[]{0xff87e0eb, 0xfff7fff2, 0xffaade73, 0xffdef59c, 0xffaeda69},
                new float[]{0,.17f,.18f,.5f,1}, Shader.TileMode.CLAMP));
        c.drawPaint(p);
        return b;
    }
    void trim() { cache.trimToSize(4 * 1024 * 1024); }
}
