package com.cloudmeadow.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;
import android.util.Log;

import com.cloudmeadow.game.core.Player;

import java.io.IOException;

final class SaveStore {
    private final SharedPreferences prefs;

    SaveStore(Context context) { prefs = context.getSharedPreferences("meadow", Context.MODE_PRIVATE); }

    Player load(Art art) {
        for (String key : new String[]{"current", "previous"}) {
            String encoded = prefs.getString(key, null);
            if (encoded == null) continue;
            try {
                Player restored = Player.decode(Base64.decode(encoded, Base64.NO_WRAP), art.skinCount(), art.tileLimit());
                // A previous process may have stopped on the loss panel, or between
                // committing a tile deletion in SQLite and persisting the updated set.
                if (restored.active() != null && restored.active().full()) restored.leaveResult();
                art.repair(restored);
                // Keep the last readable snapshot when repairing a broken primary entry.
                if ("previous".equals(key)) prefs.edit().putString("current", encoded).apply();
                return restored;
            } catch (IllegalArgumentException | IOException error) {
                Log.w("Meadow", "Cannot restore " + key + " record", error);
            }
        }
        return new Player(art.skinCount(), art.tileLimit());
    }

    void flush(Player p) { write(p, true); }
    void save(Player p) { write(p, false); }

    private void write(Player p, boolean flush) {
        String old = prefs.getString("current", null);
        String data = Base64.encodeToString(p.encode(), Base64.NO_WRAP);
        SharedPreferences.Editor edit = prefs.edit();
        if (!data.equals(old)) edit.putString("previous", old).putString("current", data);
        else if (!flush) return;
        // Normal picks can queue writes. A result must reach disk before returning to
        // the UI, even if the process is stopped immediately without an onPause.
        if (flush) {
            if (!edit.commit()) Log.w("Meadow", "Could not flush saved game");
        } else edit.apply();
    }
}
