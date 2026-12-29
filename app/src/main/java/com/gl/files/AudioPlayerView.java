package com.gl.files;

import static com.gl.files.Ui.tr;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/** Small foreground audio player. Owns its player and stops polling when paused or closed. */
final class AudioPlayerView extends LinearLayout {
    private final MediaPlayer player = new MediaPlayer();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::update;
    private final SeekBar timeline;
    private final TextView elapsed, total, state, play, restart;
    private boolean prepared, released, failed, dragging, seeking, completed, foreground, playWhenReady;
    private int duration, seekPosition, restoredPosition;
    private Boolean shownPlaying;

    AudioPlayerView(Context context, Uri uri, String name, int position, boolean autoplay, boolean active) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(14), dp(14), dp(14), dp(14));
        setBackground(UiKit.panel(context).getBackground());
        restoredPosition = Math.max(0, position);
        playWhenReady = autoplay;
        foreground = active;

        TextView title = label(name, 14, Ui.colors.text);
        title.setTypeface(null, Typeface.BOLD);
        title.setMaxLines(2); title.setEllipsize(TextUtils.TruncateAt.END);
        addView(title, new LayoutParams(-1, -2));
        state = label(tr("Загрузка аудио…"), 12, Ui.colors.muted);
        LayoutParams stateParams = new LayoutParams(-1, -2); stateParams.topMargin = dp(6);
        addView(state, stateParams);

        timeline = new SeekBar(context);
        timeline.setMax(1); timeline.setEnabled(false);
        timeline.setContentDescription(tr("Позиция в треке"));
        timeline.setProgressTintList(ColorStateList.valueOf(Ui.colors.accent));
        timeline.setThumbTintList(ColorStateList.valueOf(Ui.colors.accent));
        timeline.setProgressBackgroundTintList(ColorStateList.valueOf((Ui.colors.accent & 0xffffff) | 0x33000000));
        LayoutParams timelineParams = new LayoutParams(-1, dp(48)); timelineParams.topMargin = dp(10);
        addView(timeline, timelineParams);
        LinearLayout times = new LinearLayout(context);
        elapsed = label("00:00", 12, Ui.colors.text);
        total = label("--:--", 12, Ui.colors.muted); total.setGravity(Gravity.END);
        times.addView(elapsed, new LayoutParams(0, -2, 1)); times.addView(total, new LayoutParams(-2, -2));
        addView(times);

        LinearLayout controls = new LinearLayout(context); controls.setGravity(Gravity.CENTER);
        play = UiKit.button(context, tr("Воспроизвести"), this::toggle);
        play.setCompoundDrawablePadding(dp(8)); play.setMinimumWidth(dp(142));
        restart = UiKit.button(context, tr("Сначала"), () -> seek(0));
        UiKit.rowTouch(restart); restart.setMinimumHeight(dp(44));
        LayoutParams playParams = new LayoutParams(0, -2, 1);
        playParams.rightMargin = dp(8); controls.addView(play, playParams);
        controls.addView(restart, new LayoutParams(-2, -2));
        LayoutParams controlsParams = new LayoutParams(Math.min(dp(320),getResources().getDisplayMetrics().widthPixels-dp(60)), -2); controlsParams.gravity=Gravity.CENTER_HORIZONTAL;controlsParams.topMargin = dp(16);
        addView(controls, controlsParams);
        play.setEnabled(false); restart.setEnabled(false); renderPlay(false);

        timeline.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onStartTrackingTouch(SeekBar bar) { dragging = true; }
            @Override public void onProgressChanged(SeekBar bar, int value, boolean user) {
                if (user) { showElapsed(value); if (!dragging) seek(value); }
            }
            @Override public void onStopTrackingTouch(SeekBar bar) {
                dragging = false; seek(bar.getProgress());
            }
        });
        player.setOnPreparedListener(media -> {
            if (released || failed) return;
            prepared = true; duration = Math.max(0, media.getDuration());
            timeline.setMax(Math.max(1, duration)); timeline.setEnabled(duration > 0);
            play.setEnabled(true); restart.setEnabled(duration > 0);
            total.setText(duration > 0 ? AudioTime.format(duration) : "--:--");
            total.setContentDescription(tr("Длительность") + ": " + total.getText());
            if (duration > 0 && restoredPosition > 0) seek(AudioTime.clamp(restoredPosition, duration));
            else startIfRequested();
            update();
        });
        player.setOnSeekCompleteListener(media -> {
            if (released || !prepared || failed) return;
            seeking = false;
            startIfRequested(); update();
        });
        player.setOnCompletionListener(media -> {
            if (released) return;
            completed = true; playWhenReady = false; seeking = false; update();
        });
        player.setOnErrorListener((media, what, extra) -> {
            fail(tr("Не удалось воспроизвести аудио. Проверь файл или выбери внешнее приложение."));
            return true;
        });
        try {
            player.setAudioAttributes(new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build());
            player.setDataSource(context, uri);
            player.prepareAsync();
        } catch (Exception error) {
            fail(tr("Не удалось открыть аудио: ") + Ui.error(error));
        }
    }

    private int dp(int value) { return UiKit.dp(getContext(), value); }
    private TextView label(String value, int size, int color) {
        TextView label = new TextView(getContext()); label.setText(value); label.setTextSize(size); label.setTextColor(color);
        return label;
    }
    private void showElapsed(int value) {
        elapsed.setText(AudioTime.format(value));
        elapsed.setContentDescription(tr("Прошло") + ": " + elapsed.getText());
    }
    private void renderPlay(boolean playing) {
        if (shownPlaying != null && shownPlaying == playing) return;
        shownPlaying = playing;
        play.setText(tr(playing ? "Пауза" : "Воспроизвести"));
        Drawable icon = getContext().getDrawable(playing ? R.drawable.ic_media_pause : R.drawable.ic_media_play).mutate();
        icon.setTint(Ui.colors.link); icon.setBounds(0, 0, dp(20), dp(20));
        play.setCompoundDrawables(icon, null, null, null);
    }
    private void toggle() {
        if (!prepared || released || failed) return;
        try {
            boolean playing=player.isPlaying();
            if (playing || playWhenReady) { if(playing)player.pause(); playWhenReady = false; }
            else {
                playWhenReady = true;
                if (completed || (duration > 0 && position() >= duration)) seek(0); else startIfRequested();
            }
            update();
        } catch (IllegalStateException error) { fail(tr("Не удалось воспроизвести аудио. Проверь файл или выбери внешнее приложение.")); }
    }
    private void startIfRequested() {
        if (!released && prepared && !failed && foreground && playWhenReady && !seeking) {
            try { player.start(); completed = false; }
            catch (IllegalStateException error) { fail(tr("Не удалось воспроизвести аудио. Проверь файл или выбери внешнее приложение.")); }
        }
    }
    private void seek(int position) {
        if (!prepared || released || failed || duration <= 0) return;
        seekPosition = AudioTime.clamp(position, duration); seeking = true; completed = false;
        try { player.seekTo((long) seekPosition, MediaPlayer.SEEK_CLOSEST); update(); }
        catch (IllegalStateException error) { seeking = false; fail(tr("Не удалось перемотать аудио.")); }
    }
    private void update() {
        handler.removeCallbacks(tick);
        if (released || failed || !prepared) return;
        try {
            boolean playing = player.isPlaying();
            if (!dragging) {
                int position = position(); timeline.setProgress(position); showElapsed(position);
            }
            renderPlay(playing || (playWhenReady && seeking));
            state.setText(tr(completed ? "Трек завершён" : playing ? "Воспроизведение" : "Пауза"));
            if (foreground && playing) handler.postDelayed(tick, 250);
        } catch (IllegalStateException error) { fail(tr("Не удалось воспроизвести аудио. Проверь файл или выбери внешнее приложение.")); }
    }
    int position() {
        if (released || failed || !prepared) return restoredPosition;
        try { return AudioTime.clamp(seeking ? seekPosition : completed ? duration : player.getCurrentPosition(), duration); }
        catch (IllegalStateException error) { return 0; }
    }
    boolean wantsPlayback() { return !failed && !released && playWhenReady; }
    void foreground(boolean active) {
        foreground = active;
        if (!active) {
            handler.removeCallbacks(tick);
            playWhenReady = false;
            if (prepared && !released && !failed) try { if (player.isPlaying()) player.pause(); } catch (IllegalStateException ignored) {}
        } else startIfRequested();
        update();
    }
    private void fail(String message) {
        if (released) return;
        failed = true; prepared = false; playWhenReady = false;
        handler.removeCallbacks(tick);
        timeline.setEnabled(false); play.setEnabled(false); restart.setEnabled(false);
        state.setText(message); state.setTextColor(Ui.colors.error);
        try { player.reset(); } catch (IllegalStateException ignored) {}
    }
    void release() {
        if (released) return;
        released = true; handler.removeCallbacks(tick);
        player.setOnPreparedListener(null); player.setOnCompletionListener(null); player.setOnSeekCompleteListener(null); player.setOnErrorListener(null);
        player.release();
    }
}
