package com.cloudmeadow.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.view.HapticFeedbackConstants;
import android.view.View;

import com.cloudmeadow.game.core.Player;

/** Very short local chimes. No audio focus changes, background music or vibration permission. */
final class Sounds {
    static final int TAP = 0, PICK = 1, MATCH = 2, TOOL = 3, WIN = 4, SHEEP = 5, WARNING = 6;
    private final int[] effects = new int[7];
    private final SoundPool pool;
    private final Player player;
    private boolean silent;
    Sounds(Context context, Player player) {
        this.player = player;
        AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        pool = new SoundPool.Builder().setMaxStreams(5).setAudioAttributes(attributes).build();
        int[] ids = {R.raw.tap, R.raw.pick, R.raw.match, R.raw.tool, R.raw.win, R.raw.sheep, R.raw.warning};
        for (int i = 0; i < ids.length; i++) effects[i] = pool.load(context, ids[i], 1);
    }
    void play(View view, int event) {
        if (silent) return;
        if (player.sound) pool.play(effects[event], .65f, .65f, 1, 0, 1);
        if (player.haptics && event != TAP) {
            view.performHapticFeedback(event == PICK ? HapticFeedbackConstants.CLOCK_TICK
                    : HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }
    void pause() { silent = true; pool.autoPause(); }
    void resume() { silent = false; }
    void close() { pool.release(); }
}
