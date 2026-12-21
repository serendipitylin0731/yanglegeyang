package com.cloudmeadow.game;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.View;

import com.cloudmeadow.game.core.Player;

/** One music player per activity, independent of scene changes and short sound effects. */
final class Sounds {
    static final int TAP = 0, PICK = 1, MATCH = 2, TOOL = 3, WIN = 4, SHEEP = 5, WARNING = 6;
    private final int[] effects = new int[7];
    private final SoundPool pool;
    private final Player player;
    private final AudioManager audio;
    private final AudioManager.OnAudioFocusChangeListener listener = this::focusChanged;
    private AudioFocusRequest request;
    private boolean silent = true, focused, closed;
    final MediaPlayer track;

    Sounds(Context context, Player player) {
        this.player = player;
        audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        AudioAttributes effectsAudio = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        pool = new SoundPool.Builder().setMaxStreams(5).setAudioAttributes(effectsAudio).build();
        int[] ids = {R.raw.tap, R.raw.pick, R.raw.match, R.raw.tool, R.raw.win, R.raw.sheep, R.raw.warning};
        for (int i = 0; i < ids.length; i++) effects[i] = pool.load(context, ids[i], 1);
        AudioAttributes musicAudio = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
        track = MediaPlayer.create(context, R.raw.meadow_music, musicAudio, AudioManager.AUDIO_SESSION_ID_GENERATE);
        if (track != null) track.setLooping(true);
        if (Build.VERSION.SDK_INT >= 26) {
            request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(musicAudio).setOnAudioFocusChangeListener(listener).build();
        }
    }

    void play(View view, int event) {
        if (silent || closed) return;
        if (player.sound) pool.play(effects[event], .65f, .65f, 1, 0, 1);
        if (player.haptics && event != TAP) {
            view.performHapticFeedback(event == PICK ? HapticFeedbackConstants.CLOCK_TICK
                    : HapticFeedbackConstants.VIRTUAL_KEY);
        }
    }

    private void focusChanged(int change) {
        if (closed || track == null || silent || !player.music) return;
        if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
            track.setVolume(.09f, .09f);
        } else if (change == AudioManager.AUDIOFOCUS_GAIN) {
            focused = true;
            playTrack();
        } else {
            if (track.isPlaying()) track.pause();
            if (change == AudioManager.AUDIOFOCUS_LOSS) focused = false;
        }
    }

    private void playTrack() {
        track.setVolume(.48f, .48f);
        if (!track.isPlaying()) track.start();
    }

    void updateMusic() {
        if (closed || track == null) return;
        if (silent || !player.music) {
            if (track.isPlaying()) track.pause();
            if (focused) {
                if (Build.VERSION.SDK_INT >= 26) audio.abandonAudioFocusRequest(request);
                else audio.abandonAudioFocus(listener);
                focused = false;
            }
            return;
        }
        if (!focused) {
            int result = Build.VERSION.SDK_INT >= 26
                    ? audio.requestAudioFocus(request)
                    : audio.requestAudioFocus(listener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
            focused = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        }
        if (focused) playTrack();
    }

    void pause() {
        silent = true;
        pool.autoPause();
        updateMusic();
    }

    void resume() {
        silent = false;
        updateMusic();
    }

    void close() {
        pause();
        closed = true;
        if (track != null) track.release();
        pool.release();
    }
}
