package com.cloudmeadow.game;

import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/** Only decoded image files can become new tiles. There is no skin import path. */
final class ImageImport {
    interface Progress { void update(String value); }
    private final Art art;
    private final ContentResolver resolver;
    private final Progress progress;
    private final byte[] buffer = new byte[16384];
    private final MessageDigest digest;
    private int added, skipped, failed;
    private static final int MAX_BYTES = 24 * 1024 * 1024;

    ImageImport(Art art, ContentResolver resolver, Progress progress) {
        this.art = art;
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
                String type = resolver.getType(uri);
                if (type != null && !type.startsWith("image/")) { failed++; continue; }
                String filename = lookup(uri);
                try (InputStream stream = resolver.openInputStream(uri)) {
                    if (stream == null) throw new IOException("Unreadable");
                    read(stream, filename);
                }
            } catch (IOException | RuntimeException e) { failed++; }
        }
        return summary();
    }

    String summary() {
        return "新增 " + added + " · 重复 " + skipped + " · 失败 " + failed;
    }

    private String lookup(Uri uri) {
        try (Cursor cursor = resolver.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) return cursor.getString(0);
        }
        return "自选图片";
    }

    void read(InputStream in, String filename) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        int n;
        while ((n = in.read(buffer)) != -1) {
            if (raw.size() + n > MAX_BYTES) throw new IOException("Image too large");
            raw.write(buffer, 0, n);
        }
        try {
            byte[] bytes = raw.toByteArray();
            String hash = hex(digest.digest(bytes));
            if (art.contains(hash)) { skipped++; return; }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
            int longest = Math.max(opts.outWidth, opts.outHeight);
            if (opts.outMimeType == null || !opts.outMimeType.startsWith("image/")
                    || opts.outWidth <= 0 || opts.outHeight <= 0 || longest > 32768) { failed++; return; }
            int size = 224;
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
            name = Art.cleanName(name.substring(name.lastIndexOf('/') + 1).replaceFirst("\\.[^.]+$", ""));
            if (name.isEmpty()) name = "自选图片";
            if (art.addTile(name, hash, compressed.toByteArray())) added++;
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
