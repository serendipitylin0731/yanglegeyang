package com.cloudmeadow.game;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;

/** Drawing primitives in logical units. Boxes and text use centre coordinates throughout. */
final class Ink {
    static final int BROWN = 0xff613b23, DARK = 0xff4c3425, HONEY = 0xffffcc48,
            HONEY_SIDE = 0xffe38a27, CREAM = 0xfffffbec, TAN = 0xffe9bd83,
            PINE = 0xff225f4a,
            JADE = 0xff368764, MUTED = 0xff876950, RED = 0xffdf5945, WHITE = 0xffffffff,
            SHADOW = 0x37472e16;
    static final float WIDTH = 392f, CX = WIDTH / 2;
    final Art art;
    Canvas c;
    final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.DITHER_FLAG);
    private final Paint brush = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint font = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Paint.FontMetrics metrics = new Paint.FontMetrics();
    private final Typeface regular = Typeface.create("sans-serif-medium", Typeface.NORMAL);
    private final Typeface bold = Typeface.create("sans-serif", Typeface.BOLD);
    private final RectF dst = new RectF();
    private final Rect src = new Rect();
    private final Path path = new Path();

    Ink(Art art) {
        this.art = art;
        font.setTextAlign(Paint.Align.CENTER);
        font.setStrokeJoin(Paint.Join.ROUND);
        font.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
    }

    void background(float x, float y, float width, float height, float horizon) {
        Bitmap b = art.field;
        // Change the amount of meadow without cutting the windmill or the flowered corners off.
        int line = Math.round(b.getHeight() * .175f);
        float sy = y + height * horizon;
        int split = Math.round(line * .44f);
        float sky = Math.max(y + height * .055f, sy - (line - split) * width / b.getWidth());
        src.set(0, 0, b.getWidth(), split);
        dst.set(x, y, x + width, sky + .6f);
        c.drawBitmap(b, src, dst, brush);
        src.set(0, split, b.getWidth(), line);
        dst.set(x, sky, x + width, sy + .6f);
        c.drawBitmap(b, src, dst, brush);
        src.set(0, line, b.getWidth(), b.getHeight());
        dst.set(x, sy, x + width, y + height);
        c.drawBitmap(b, src, dst, brush);
    }

    void image(Bitmap b, float x, float y, float w, float h, int alpha) {
        float k = Math.min(w / b.getWidth(), h / b.getHeight());
        float dx = b.getWidth() * k * .5f, dy = b.getHeight() * k * .5f;
        dst.set(x - dx, y - dy, x + dx, y + dy);
        brush.setAlpha(alpha);
        c.drawBitmap(b, null, dst, brush);
        brush.setAlpha(255);
    }

    void image(Bitmap b, float x, float y, float size) { image(b, x, y, size, size, 255); }

    // Use hard edges on the board grid. Filtering the bitmap contents is fine,
    // but blending the edge of each abutting rectangle lets lower faces leak.
    void square(Bitmap b, float x, float y, float size, int alpha) {
        float r = size * .5f;
        dst.set(x - r, y - r, x + r, y + r);
        brush.setAlpha(alpha);
        brush.setAntiAlias(false);
        c.drawBitmap(b, null, dst, brush);
        brush.setAntiAlias(true);
        brush.setAlpha(255);
    }
    void icon(String name, float x, float y, float size) { image(art.icon(name), x, y, size); }

    private void style(int color, float weight) {
        paint.setStyle(weight == 0 ? Paint.Style.FILL : Paint.Style.STROKE);
        paint.setStrokeWidth(weight);
        paint.setColor(color);
    }

    void box(float x, float y, float w, float h, float radius, int color) {
        style(color, 0);
        c.drawRoundRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, radius, radius, paint);
    }
    void border(float x, float y, float w, float h, float radius, int color, float weight) {
        style(color, weight);
        c.drawRoundRect(x - w / 2, y - h / 2, x + w / 2, y + h / 2, radius, radius, paint);
    }
    void dot(float x, float y, float r, int color) {
        style(color, 0);
        c.drawCircle(x, y, r, paint);
    }
    void line(float x, float y, float endX, float endY, float weight, int color) {
        style(color, weight);
        c.drawLine(x, y, endX, endY, paint);
    }

    void chevron(float x, float y, float size, int direction, int color) {
        line(x - direction * size * .26f, y - size * .52f, x + direction * size * .26f, y, size * .28f, color);
        line(x - direction * size * .26f, y + size * .52f, x + direction * size * .26f, y, size * .28f, color);
    }

    void tick(float x, float y, float size, int color) {
        line(x - size * .47f, y - size * .02f, x - size * .12f, y + size * .33f, size * .22f, color);
        line(x - size * .12f, y + size * .33f, x + size * .45f, y - size * .34f, size * .22f, color);
    }

    void plus(float x, float y, float s, int color) {
        line(x - s, y, x + s, y, s * .39f, color);
        line(x, y - s, x, y + s, s * .39f, color);
    }

    void close(float x, float y, float s, int color) {
        line(x - s, y - s, x + s, y + s, s * .52f, color);
        line(x - s, y + s, x + s, y - s, s * .52f, color);
    }

    void sparkle(float x, float y, float r, int color) {
        path.rewind();
        path.moveTo(x, y - r);
        path.quadTo(x + r * .1f, y - r * .12f, x + r * .8f, y);
        path.quadTo(x + r * .12f, y + r * .12f, x, y + r);
        path.quadTo(x - r * .12f, y + r * .12f, x - r * .8f, y);
        path.quadTo(x - r * .12f, y - r * .12f, x, y - r);
        path.close();
        style(color, 0);
        c.drawPath(path, paint);
    }

    void daisy(float x, float y, float size) {
        for (int i = 0; i < 6; i++) {
            double rad = i * Math.PI / 3d;
            dot(x + (float)Math.cos(rad) * size * .6f, y + (float)Math.sin(rad) * size * .6f, size * .42f, WHITE);
        }
        dot(x, y, size * .4f, 0xfff6ad20);
        dot(x - size * .11f, y - size * .12f, size * .16f, 0xffffe45d);
    }

    void text(String str, float x, float y, float size, int color) {
        words(str, x, y, size, color, regular, WIDTH, 0, 0);
    }
    void strong(String str, float x, float y, float size, int color) {
        words(str, x, y, size, color, bold, WIDTH, 0, 0);
    }
    void fit(String str, float x, float y, float size, int color, float maxWidth) {
        words(str, x, y, size, color, bold, maxWidth, 0, 0);
    }
    void heading(String str, float x, float y, float size, int color) {
        words(str, x, y, size, color, art.display, 358, 0, 0);
    }
    void outline(String str, float x, float y, float size, int color, int outer, float weight) {
        words(str, x, y, size, color, art.display, 355, outer, weight);
    }

    private void words(String str, float x, float y, float size, int color, Typeface face,
                       float max, int outer, float weight) {
        font.setTypeface(face);
        font.setTextSize(size);
        float width = font.measureText(str);
        if (width > max) font.setTextSize(size * max / width);
        font.getFontMetrics(metrics);
        float base = y - (metrics.ascent + metrics.descent) * .5f;
        if (weight > 0) {
            font.setColor(outer);
            font.setStyle(Paint.Style.STROKE);
            font.setStrokeWidth(weight);
            c.drawText(str, x, base, font);
        }
        font.setStyle(Paint.Style.FILL);
        font.setColor(color);
        c.drawText(str, x, base, font);
    }

    /** A softly bevelled painted button with a chocolate keyline. */
    void face(float x, float y, float w, float h, float r, int surface, int side, int stroke, float depth) {
        box(x, y + depth + 2.8f, w, h, r, SHADOW);
        box(x, y + depth / 2, w, h + depth, r, side);
        border(x, y + depth / 2, w, h + depth, r, stroke, 2.3f);
        box(x, y, w, h, r, surface);
        border(x, y, w, h, r, stroke, 1.9f);
        border(x, y - .8f, w - 5, h - 5, Math.max(r - 2.5f, 1), 0x8dffffff, 1.5f);
    }

    void chip(float x, float y, float w, float h, String str, int kind) {
        int surface = kind == 1 ? HONEY : kind == 2 ? 0xff99dc7c : kind == 3 ? 0xffe8dfc9
                : kind == 4 ? 0xffffdbca : CREAM;
        int side = kind == 1 ? HONEY_SIDE : kind == 2 ? 0xff50ae68 : kind == 3 ? 0xffc2b69a
                : kind == 4 ? 0xffed8b66 : TAN;
        face(x, y, w, h, h * .46f, surface, side, kind == 3 ? 0xff99876d : BROWN, h * .088f);
        words(str, x, y - .4f, h * .47f, kind == 3 ? 0xff978769 : kind == 2 ? PINE : kind == 4 ? 0xff9c3326 : BROWN,
                Character.isDigit(str.charAt(str.length() - 1)) ? bold : art.display, w - 16, 0, 0);
    }

    void button(float x, float y, float w, float h, String str) {
        face(x, y, w, h, h * .5f, 0xffffcc47, 0xffdd7828, BROWN, h * .103f);
        paint.setShader(new LinearGradient(0, y-h*.49f, 0, y+h*.49f, 0xffffe874, 0xffffbb32, Shader.TileMode.CLAMP));
        box(x, y, w - 6, h - 6, h * .47f, WHITE);
        paint.setShader(null);
        box(x, y - h * .26f, w - h * .86f, h * .30f, h * .23f, 0x32ffffeb);
        line(x - w * .5f + h * .42f, y - h * .37f, x - w * .5f + h * .7f, y - h * .37f, h * .05f, 0xd0ffffee);
        words(str, x, y + 1.8f, h * .48f, 0xfffff0a8, art.display, w - 35, 0, 0);
        words(str, x, y - .5f, h * .48f, BROWN, art.display, w - 35, 0, 0);
    }

    void panel(float x, float y, float w, float h) {
        face(x, y, w, h, 26, CREAM, 0xffdba36a, BROWN, 6);
        border(x, y, w - 13, h - 13, 20, 0xfff0d8a7, 1.65f);
    }

    void badge(String text, float x, float y, float r, int shade) {
        float w = Math.max(r * 2, 9 + text.length() * r * .84f);
        box(x, y + 1, w, r * 2, r, 0x574b291c);
        box(x, y, w, r * 2, r, shade);
        border(x, y, w, r * 2, r, CREAM, 1.65f);
        fit(text, x, y, r * 1.34f, WHITE, w - 5);
    }

    void bubbleIcon(float x, float y, String icon) {
        face(x, y, 43, 42, 16, CREAM, TAN, BROWN, 3.5f);
        switch (icon) {
            case "back": chevron(x-1, y, 16, -1, BROWN); break;
            case "close": close(x, y, 6.3f, BROWN); break;
            case "add": plus(x, y, 10, BROWN); break;
            case "help": heading("?", x, y-1, 30, BROWN); break;
            default: icon(icon, x, y, 28);
        }
    }

    void pageArrow(float x, float y, int direction) {
        face(x, y, 33, 33, 16, CREAM, TAN, BROWN, 2);
        chevron(x, y, 12, direction, BROWN);
    }

    void logo(String name, float y) {
        for (int pass = 0; pass < 3; pass++) {
            for (int i = 0; i < name.length(); i++) {
                float x = CX + (i - 1.5f) * 76;
                float py = y + (i == 0 || i == 3 ? 7 : -2);
                c.save();
                c.rotate(i == 0 ? -9 : i == 1 ? -4 : i == 2 ? 3 : 9, x, py);
                String letter = name.substring(i, i + 1);
                int fill = i < 2 ? 0xffffce45 : 0xff85d966;
                if (pass == 0) outline(letter, x, py + 9, 78, 0x44385134, 0x44385134, 19);
                if (pass == 1) outline(letter, x, py + 3, 78, CREAM, CREAM, 17);
                if (pass == 2) {
                    outline(letter, x, py + 4, 78, BROWN, BROWN, 7.2f);
                    outline(letter, x, py, 78, fill, BROWN, 6.3f);
                    outline(letter, x, py - 1.3f, 78, fill, fill, .7f);
                }
                c.restore();
            }
        }
        daisy(CX + 142, y - 21, 13);
        sparkle(CX - 151, y - 41, 12, CREAM);
        sparkle(CX - 141, y - 52, 5, WHITE);
    }
}
