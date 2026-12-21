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
                return Player.decode(Base64.decode(encoded, Base64.NO_WRAP), art.skinCount(), art.tileCount());
            } catch (IllegalArgumentException | IOException error) {
                Log.w("Meadow", "Cannot restore " + key + " record", error);
            }
        }
        return new Player(art.skinCount(), art.tileCount());
    }

    void save(Player p) {
        String old = prefs.getString("current", null);
        String data = Base64.encodeToString(p.encode(), Base64.NO_WRAP);
        if (data.equals(old)) return;
        // SharedPreferences persists the two snapshots together and drains pending writes on stop.
        prefs.edit().putString("previous", old).putString("current", data).apply();
    }
}
