package com.cloudmeadow.game;

import android.content.ContentValues;
import android.content.Context;
import android.content.res.AssetManager;
import android.database.Cursor;
import android.database.DatabaseUtils;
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
import android.util.SparseArray;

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
    final Bitmap field, block, shade;
    final Bitmap face, dimFace, rim, dimRim;
    final Typeface display;
    private final List<String[]> skins = new ArrayList<>(), themes = new ArrayList<>();
    private final List<Extra> moreSkins = new ArrayList<>();
    private final SparseArray<Extra> tiles = new SparseArray<>();
    private final List<Integer> visibleTiles = new ArrayList<>(), retired = new ArrayList<>();
    private int tileLimit;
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
        super(context.getApplicationContext(), "meadow-art.sqlite", null, 2);
        assets = context.getAssets();
        Typeface typeface;
        try { typeface = Typeface.createFromAsset(assets, "kuai.ttf"); }
        catch (RuntimeException e) { typeface = Typeface.DEFAULT_BOLD; }
        display = typeface;
        Bitmap bg = optional("pasture.webp");
        field = bg != null ? bg : fallbackBackground();
        block = file("art/block_bg.png");
        shade = file("art/blackMask.png");
        face = boardPart(true, false);
        dimFace = boardPart(true, true);
        rim = boardPart(false, false);
        dimRim = boardPart(false, true);
        loadIndex("art/skins.tsv", skins);
        loadIndex("art/themes.tsv", themes);
        for (String[] s : skins) embedded.add(s[3]);
        loadIndex("art/tile-digests.txt", null);
        reload();
    }

    // The top 120x120 pixels form the physical tile. The final 15 pixels
    // are its decorative lip, which belongs behind every playable surface.
    private Bitmap boardPart(boolean front, boolean dim) {
        int size = block.getWidth();
        int height = front ? size : block.getHeight() - size;
        Bitmap part = Bitmap.createBitmap(size, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(part);
        // Carry the outline through transparent edge pixels at tile junctions.
        if (front) canvas.drawColor(block.getPixel(1, size / 2));
        int y = front ? 0 : -size;
        canvas.drawBitmap(block, 0, y, null);
        if (dim) canvas.drawBitmap(shade, 0, y, null);
        return part;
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
        // Never recycle a face ID. Saved boards use these IDs, not the current gallery order.
        db.execSQL("CREATE TABLE tiles (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, "
                + "digest TEXT UNIQUE, image BLOB NOT NULL)");
        db.execSQL("CREATE TABLE legacy_skins (id INTEGER PRIMARY KEY, name TEXT NOT NULL, image BLOB NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int version) {
        // 1.0 and 1.1 stored both kinds of art in one table. IDs were positions within
        // each kind, so separating the two ordered sets preserves all existing references.
        if (oldVersion == 1) {
            onCreate(db);
            db.execSQL("INSERT INTO tiles(name,digest,image) SELECT name,digest,image FROM art WHERE skin=0 ORDER BY id");
            db.execSQL("INSERT INTO legacy_skins(name,image) SELECT name,image FROM art WHERE skin=1 ORDER BY id");
            db.execSQL("DROP TABLE art");
        }
    }

    boolean contains(String digest) {
        if (embedded.contains(digest)) return true;
        try (Cursor c = getReadableDatabase().rawQuery("SELECT 1 FROM tiles WHERE digest=?", new String[]{digest})) {
            return c.moveToFirst();
        }
    }

    boolean addTile(String name, String digest, byte[] data) {
        if (digest == null || embedded.contains(digest)) return false;
        ContentValues v = new ContentValues();
        v.put("name", name);
        v.put("digest", digest);
        v.put("image", data);
        return getWritableDatabase().insertWithOnConflict("tiles", null, v, SQLiteDatabase.CONFLICT_IGNORE) != -1;
    }

    static String cleanName(String value) {
        return Gallery.shortName(value.replaceAll("[\\p{Cntrl}\\u200B\\uFEFF]", "")
                .replaceAll("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$", ""), 50);
    }

    boolean renameTile(int id, String name) {
        name = cleanName(name);
        if (!isImported(id) || name.isEmpty()) return false;
        Extra item = tiles.get(id);
        ContentValues values = new ContentValues();
        values.put("name", name);
        if (getWritableDatabase().update("tiles", values, "id=? AND digest IS NOT NULL",
                new String[]{String.valueOf(item.row)}) != 1) return false;
        tiles.put(id, new Extra(item.row, name));
        return true;
    }

    boolean inPlay(int id, Player player) {
        return player.canContinue() && player.active().uses(id);
    }

    boolean deleteTile(int id, Player player) {
        if (!isImported(id)) return false;
        Extra item = tiles.get(id);
        String[] args = {String.valueOf(item.row)};
        if (inPlay(id, player)) {
            // Hide it immediately and free the digest for re-import. Only this old
            // board still has access to the picture, even after a process restart.
            ContentValues values = new ContentValues();
            values.putNull("digest");
            if (getWritableDatabase().update("tiles", values, "id=? AND digest IS NOT NULL", args) != 1) return false;
            retired.add(id);
        } else {
            if (getWritableDatabase().delete("tiles", "id=?", args) != 1) return false;
            evictTile(id);
        }
        visibleTiles.remove(Integer.valueOf(id));
        repair(player);
        return true;
    }

    private void evictTile(int id) {
        cache.remove("tiles" + tiles.get(id).row);
        tiles.remove(id);
    }

    void releaseUnused(Player player) {
        for (int i = retired.size() - 1; i >= 0; i--) {
            int id = retired.get(i);
            if (inPlay(id, player)) continue;
            getWritableDatabase().delete("tiles", "id=? AND digest IS NULL",
                    new String[]{String.valueOf(tiles.get(id).row)});
            retired.remove(i);
            evictTile(id);
        }
    }

    // Only publish a new index after a batch has finished on the import thread.
    void refresh(Player player) {
        reload();
        player.expand(skinCount(), tileLimit);
        repair(player);
    }

    void repair(Player player) {
        player.repairTiles(this::selectable, this::readable);
    }

    private void reload() {
        moreSkins.clear();
        visibleTiles.clear();
        tiles.clear();
        retired.clear();
        SQLiteDatabase db = getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT id,name FROM legacy_skins ORDER BY id", null)) {
            while (c.moveToNext()) moreSkins.add(new Extra(c.getLong(0), c.getString(1)));
        }
        try (Cursor c = db.rawQuery("SELECT id,name,digest IS NULL FROM tiles ORDER BY id", null)) {
            while (c.moveToNext()) {
                int id = baseTiles() + c.getInt(0) - 1;
                tiles.append(id, new Extra(c.getLong(0), c.getString(1)));
                (c.getInt(2) == 0 ? visibleTiles : retired).add(id);
            }
        }
        // Both save snapshots can legally refer to a just-deleted high ID.
        tileLimit = baseTiles() + (int) DatabaseUtils.longForQuery(db,
                "SELECT COALESCE(MAX(seq),0) FROM sqlite_sequence WHERE name='tiles'", null);
    }

    boolean readable(int id) { return id >= 0 && (id < baseTiles() || tiles.get(id) != null); }
    boolean selectable(int id) { return readable(id) && !retired.contains(id); }
    boolean isImported(int id) { return id >= baseTiles() && selectable(id); }
    int tileLimit() { return tileLimit; }
    int tileId(int index) { return index < baseTiles() ? index : visibleTiles.get(index - baseTiles()); }

    int[] appearances() {
        int[] groups = new int[skinCount()];
        for (int i = 0; i < groups.length; i++)
            groups[i] = i < skins.size() ? Integer.parseInt(skins.get(i)[2]) : i;
        return groups;
    }

    int baseSkins() { return skins.size(); }
    int baseTiles() { return 16 * themes.size(); }
    int skinCount() { return baseSkins() + moreSkins.size(); }
    int tileCount() { return baseTiles() + visibleTiles.size(); }
    String skinName(int id) { return id < baseSkins() ? skins.get(id)[1] : moreSkins.get(id - baseSkins()).name; }
    String skinCode(int id) { return id < baseSkins() ? skins.get(id)[0] : "新" + (id - baseSkins() + 1); }
    String tileName(int id) { return id < baseTiles() ? themes.get(id / 16)[2 + id % 16] : tiles.get(id).name; }
    String themeName(int page) { return page < themes.size() ? themes.get(page)[1] : "我的砖块 " + (page - themes.size() + 1); }
    String themeCode(int page) { return page < themes.size() ? themes.get(page)[0] : "新" + (page - themes.size() + 1); }
    Bitmap skin(int id) { return id < baseSkins() ? file("art/skins/" + id + ".png") : imported("legacy_skins", moreSkins.get(id - baseSkins())); }
    Bitmap tile(int id) { return id < baseTiles() ? file("art/tiles/" + id + ".png") : imported("tiles", tiles.get(id)); }

    Bitmap icon(String name) {
        String key = "icons/" + name + ".webp";
        Bitmap found = cache.get(key);
        if (found != null) return found;
        Bitmap image = optional(key);
        if (image == null) image = fallbackIcon(name);
        cache.put(key, image);
        return image;
    }

    private Bitmap imported(String table, Extra item) {
        String key = table + item.row;
        Bitmap b = cache.get(key);
        if (b == null) {
            try (Cursor c = getReadableDatabase().rawQuery("SELECT image FROM " + table + " WHERE id=?",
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
