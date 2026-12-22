package com.cloudmeadow.game;

import com.cloudmeadow.game.core.Round;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/** Each visible or buried card travels from its old spot to a spot with the
 * same artwork. The new round state is already safe to save during the flight. */
final class ShuffleMotion {
    static final int DURATION = 1320;
    private static final double GOLDEN_ANGLE = Math.PI * (3 - Math.sqrt(5));
    private final float oldStep, oldMid;
    private final Tile[] outgoing, incoming;
    private long start;

    private static final class Tile {
        final int face;
        final double angle;

        Tile(int face, int index) {
            this.face = face;
            // Spread consecutive cards around the ring so the top cards in
            // paint order stay legible even when the table has 270 cards.
            angle = index * GOLDEN_ANGLE;
        }
    }

    ShuffleMotion(Round b, float step, float mid) {
        oldStep = step;
        oldMid = mid;
        outgoing = new Tile[b.remaining()];
        incoming = new Tile[b.remaining()];
        int n = 0;
        for (int id = 0; id < b.total(); id++) if (b.present(id)) {
            outgoing[n] = new Tile(b.face(id), n);
            n++;
        }
    }

    void deal(Round b, long now) {
        Map<Integer, ArrayDeque<Tile>> byFace = new HashMap<>();
        for (Tile tile : outgoing) {
            ArrayDeque<Tile> same = byFace.get(tile.face);
            if (same == null) byFace.put(tile.face, same = new ArrayDeque<>());
            same.add(tile);
        }
        int n = 0;
        for (int id = 0; id < b.total(); id++) if (b.present(id)) {
            incoming[n++] = byFace.get(b.face(id)).removeLast();
        }
        start = now;
    }

    boolean finished(long now) { return now - start >= DURATION; }

    private static float smooth(float t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    void draw(BoardScene board, Round b, long now, float step, float mid, float radius) {
        float t = (now - start) / (float) DURATION;
        boolean gathering = t < .5f;
        float ring = smooth((gathering ? t : 1 - t) / .32f);
        double turn = smooth(t) * Math.PI * 1.65;
        float pitch = gathering ? oldStep : step;
        float centreY = gathering ? oldMid : mid;
        float size = pitch + (Math.min(35, radius * .29f) - pitch) * ring;
        Tile[] tiles = gathering ? outgoing : incoming;
        int shade = Math.round(255 * (1 - ring));
        int n = 0;
        for (int id = 0; id < b.total(); id++) if (b.present(id)) {
            Tile tile = tiles[n++];
            Round.Place point = b.place(id);
            float x = point.x * pitch / Round.UNIT, y = centreY + point.y * pitch / Round.UNIT;
            float circleX = radius * (float) Math.cos(tile.angle + turn);
            float circleY = mid + radius * (float) Math.sin(tile.angle + turn);
            board.boardTile(tile.face, Ink.CX + x + (circleX - x) * ring,
                    y + (circleY - y) * ring, size, b.exposed(id) ? 0 : shade, 0, Round.UNIT);
        }
    }
}
