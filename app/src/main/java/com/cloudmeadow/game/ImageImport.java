package com.cloudmeadow.game;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Import through Android's file picker only. Archive paths never become output paths. */
final class ImageImport {
    interface Progress { void update(String value); }
    private final Art art;
    private final boolean defaultSkin;
    private final ContentResolver resolver;
    private final Progress progress;
    private final byte[] buffer = new byte[16384];
    private final MessageDigest digest;
    private int added, skipped, failed;
    private static final int MAX_BYTES = 24 * 1024 * 1024;

    ImageImport(Art art, boolean skin, ContentResolver resolver, Progress progress) {
        this.art = art;
        this.defaultSkin = skin;
        this.resolver = resolver;
        this.progress = progress;
        try { digest = MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }

    String run(List<Uri> choices) {
        for (Uri uri : choices) {
            if (Thread.currentThread().isInterrupted()) break;
            if (!ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) { failed++; continue; }
            try {
                String filename = lookup(uri);
                try (InputStream stream = resolver.openInputStream(uri)) {
                    if (stream == null) throw new IOException("Unreadable");
                    read(stream, filename);
                }
            } catch (IOException | RuntimeException e) { failed++; }
        }
        return summary();
    }

    String summary() { return "新增 " + added + " · 重复 " + skipped + " · 失败 " + failed; }

    private String lookup(Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
        }
        return "自选图片";
    }

    void read(InputStream input, String filename) throws IOException {
        BufferedInputStream stream = new BufferedInputStream(input);
        stream.mark(4);
        boolean zip = stream.read() == 'P' && stream.read() == 'K';
        stream.reset();
        if (!zip) {
            ingest(stream, filename, defaultSkin);
            return;
        }
        int start = added + failed + skipped;
        try (ZipInputStream zin = new ZipInputStream(stream)) {
            ZipEntry entry;
            while ((entry = zin.getNextEntry()) != null && !Thread.currentThread().isInterrupted()) {
                String path = entry.getName().replace('\\','/').toLowerCase(Locale.ROOT);
                String leaf = path.substring(path.lastIndexOf('/') + 1);
                if (entry.isDirectory() || path.startsWith("__macosx/") || leaf.startsWith(".")
                        || leaf.equals("block_bg.png") || leaf.equals("blackmask.png")
                        || !leaf.matches(".*\\.(png|jpe?g|webp|gif|bmp|avif)")) continue;
                String dirs = "/" + path.substring(0, path.length() - leaf.length());
                boolean skin = defaultSkin;
                if (dirs.contains("/skin/") || dirs.contains("/skins/") || dirs.contains("/皮肤/")) skin = true;
                if (dirs.contains("/block/") || dirs.contains("/tiles/") || dirs.contains("/砖块/")) skin = false;
                ingest(zin, entry.getName(), skin);
            }
        }
        if (start == added + failed + skipped) failed++;
    }

    private void ingest(InputStream in, String filename, boolean skin) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (raw.size() + n > MAX_BYTES) throw new IOException("Image too large");
            raw.write(buffer, 0, n);
        }
        try {
            byte[] bytes = raw.toByteArray();
            String hash = hex(digest.digest(bytes));
            if (art.contains(skin, hash)) { skipped++; return; }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            int longest = Math.max(opts.outWidth, opts.outHeight);
            if (opts.outWidth <= 0 || opts.outHeight <= 0 || longest > 32768) { failed++; return; }
            int size = skin ? 420 : 224;
            opts.inSampleSize = 1;
            while (longest > size * 2 * opts.inSampleSize) opts.inSampleSize *= 2;
            opts.inJustDecodeBounds = false;
            Bitmap b = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            if (b == null) { failed++; return; }
            float k = Math.min(1f, (float)size / Math.max(b.getWidth(), b.getHeight()));
            Bitmap small = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth()*k)),
                    Math.max(1, Math.round(b.getHeight()*k)), true);
            if (small != b) b.recycle();
            ByteArrayOutputStream compressed = new ByteArrayOutputStream();
            boolean ok = small.compress(Bitmap.CompressFormat.PNG, 100, compressed);
            small.recycle();
            if (!ok) { failed++; return; }
            String name = filename.replace('\\', '/');
            name = name.substring(name.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", "")
                    .replaceAll("[\\p{Cntrl}]", "").trim();
            if (name.isEmpty()) name = "自选图片";
            if (art.add(skin, Gallery.shortName(name, 50), hash, compressed.toByteArray())) added++;
            else skipped++;
        } catch (RuntimeException e) {
            failed++;
        } finally {
            if ((added + skipped + failed) % 25 == 0) progress.update(summary());
        }
    }

    private static String hex(byte[] data) {
        StringBuilder s = new StringBuilder(data.length * 2);
        for (byte b : data) {
            s.append(Character.forDigit((b >> 4) & 15, 16));
            s.append(Character.forDigit(b & 15, 16));
        }
        return s.toString();
    }
}
