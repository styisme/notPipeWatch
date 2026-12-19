package io.github.gohoski.notpipe.watch.player;

import android.app.Activity;
import android.content.DialogInterface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.VideoView;

import java.util.Locale;

import io.github.gohoski.notpipe.R;
import io.github.gohoski.notpipe.ui.watch.WatchUi;

/**
 * 手表播放器的控制层：进度条 + 播放暂停 + 倍速 + 全屏，全部自己画，不依赖系统 MediaController。
 *
 * <p>交互按哔哩终端在手表上的那套手感来做，但实现完全不同（本项目没有引用其任何代码）：
 * <ul>
 *     <li>单击画面：显隐控制条，并在 3.5 秒后自动隐藏；</li>
 *     <li>双击画面：播放 / 暂停；</li>
 *     <li>左右拖动：按屏幕宽度映射成 ±120 秒的快进快退，松手才真正 seek；</li>
 *     <li>长按：临时 2 倍速，松手恢复（Android 6.0 以下没有变速接口，自动跳过）；</li>
 *     <li>表冠：由宿主页面转发 {@link #seekBy(int)}，一格 5 秒。</li>
 * </ul>
 *
 * <p>只实现 YouTube 侧存在的功能：弹幕、投币、收藏、多 P 这些 B 站专有项一个都没有。
 */
public final class WatchPlayerBar extends FrameLayout {

    /** 播放状态变化回调，宿主用它同步自己的 videoPlaying 之类的状态。 */
    public interface OnPlayStateListener {
        void onPlayStateChanged(boolean playing);
    }

    /** 拖动一次最多能跳多少毫秒（屏幕横向走满时的幅度）。 */
    private static final int DRAG_MAX_MS = 120000;
    /** 控制条自动隐藏延迟。 */
    private static final long HIDE_DELAY_MS = 3500L;
    /** 进度刷新间隔。 */
    private static final long TICK_MS = 400L;

    private static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};

    private final Activity activity;
    private final VideoView video;

    private final ImageView centerButton;
    private final SeekBar seekBar;
    private final TextView timeLabel;
    private final TextView speedLabel;
    private final ImageView fullscreenButton;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final GestureDetector gestures;

    private MediaPlayer player;
    private float speed = 1f;
    private boolean active = true;
    private boolean dragging;
    private int dragStartPosition;
    private boolean dragSeeking;
    private float dragStartX;
    private boolean longPressBoost;
    private float speedBeforeBoost = 1f;

    private OnPlayStateListener playStateListener;
    private OnClickListener fullscreenListener;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            if (active) handler.postDelayed(this, TICK_MS);
        }
    };

    private final Runnable autoHide = new Runnable() {
        @Override
        public void run() {
            if (video != null && video.isPlaying() && !dragging) {
                setPanelVisible(false);
            }
        }
    };

    public WatchPlayerBar(Activity activity, VideoView video) {
        super(activity);
        this.activity = activity;
        this.video = video;

        int gap = WatchUi.dp(activity, 6f);

        // ---- 中央播放/暂停
        centerButton = new ImageView(activity);
        centerButton.setImageResource(R.drawable.ic_watch_pause);
        centerButton.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        centerButton.setPadding(WatchUi.dp(activity, 7f), WatchUi.dp(activity, 7f),
                WatchUi.dp(activity, 7f), WatchUi.dp(activity, 7f));
        GradientDrawable circle = new GradientDrawable();
        circle.setShape(GradientDrawable.OVAL);
        circle.setColor(0x66000000);
        centerButton.setBackgroundDrawable(circle);
        int size = WatchUi.dp(activity, 40f);
        LayoutParams centerLp = new LayoutParams(size, size);
        centerLp.gravity = Gravity.CENTER;
        addView(centerButton, centerLp);
        centerButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlayPause();
            }
        });

        // ---- 底部：进度条 + 时间 + 倍速 + 全屏
        LinearLayout bottom = new LinearLayout(activity);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(0x8C000000);
        bottom.setPadding(gap, WatchUi.dp(activity, 2f), gap, WatchUi.dp(activity, 3f));

        seekBar = new SeekBar(activity);
        seekBar.setMax(1000);
        seekBar.setPadding(0, 0, 0, 0);
        bottom.addView(seekBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, WatchUi.dp(activity, 18f)));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        timeLabel = new TextView(activity);
        timeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        timeLabel.setTextColor(0xFFFFFFFF);
        timeLabel.setText("0:00 / 0:00");
        row.addView(timeLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        speedLabel = new TextView(activity);
        speedLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        speedLabel.setTextColor(0xFFFFFFFF);
        speedLabel.setPadding(gap, 0, gap, 0);
        speedLabel.setText(getSpeedLabel());
        row.addView(speedLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        fullscreenButton = new ImageView(activity);
        fullscreenButton.setImageResource(R.drawable.ic_full_screen);
        fullscreenButton.setPadding(WatchUi.dp(activity, 2f), 0, 0, 0);
        int fs = WatchUi.dp(activity, 16f);
        row.addView(fullscreenButton, new LinearLayout.LayoutParams(fs, fs));

        bottom.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LayoutParams bottomLp = new LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.gravity = Gravity.BOTTOM;
        addView(bottom, bottomLp);

        speedLabel.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                showSpeedDialog();
            }
        });
        fullscreenButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (fullscreenListener != null) fullscreenListener.onClick(v);
            }
        });
        // Android 6.0 以下没有 PlaybackParams，倍速项直接不出现
        speedLabel.setVisibility(supportsSpeed() ? VISIBLE : GONE);

        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) updateTimeLabel(progressToMs(progress));
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
                dragging = true;
                handler.removeCallbacks(autoHide);
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                dragging = false;
                if (video != null) video.seekTo(progressToMs(bar.getProgress()));
                scheduleAutoHide();
            }
        });

        gestures = new GestureDetector(activity, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                togglePanel();
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                togglePlayPause();
                showPanel();
                return true;
            }

            @Override
            public void onLongPress(MotionEvent e) {
                startBoost();
            }
        });
        gestures.setIsLongpressEnabled(true);

        setClickable(true);
        handler.post(tick);
    }

    // ------------------------------------------------------------------ 外部接口

    /** 播放器准备好后把 MediaPlayer 交进来（倍速要用它）。 */
    public void bindPlayer(MediaPlayer mp) {
        this.player = mp;
        applySpeed(speed);
        showPanel();
        refresh();
    }

    /** 宿主页面暂停或退出时调用，停掉刷新与临时倍速。 */
    public void onRelease() {
        this.player = null;
        endBoost();
        handler.removeCallbacks(tick);
        handler.removeCallbacks(autoHide);
    }

    public void setActive(boolean active) {
        this.active = active;
        handler.removeCallbacks(tick);
        if (active) handler.post(tick);
    }

    public void setOnPlayStateListener(OnPlayStateListener listener) {
        this.playStateListener = listener;
    }

    public void setOnFullscreenClickListener(OnClickListener listener) {
        this.fullscreenListener = listener;
    }

    /** 表冠滚动：正数快进，负数快退。 */
    public void seekBy(int deltaMs) {
        if (video == null) return;
        int duration = safeDuration();
        if (duration <= 0) return;
        int target = video.getCurrentPosition() + deltaMs;
        if (target < 0) target = 0;
        if (target > duration) target = duration;
        video.seekTo(target);
        showPanel();
        scheduleAutoHide();
        refresh();
    }

    public void togglePlayPause() {
        if (video == null) return;
        if (video.isPlaying()) {
            video.pause();
        } else {
            video.start();
        }
        syncButton();
        if (playStateListener != null) playStateListener.onPlayStateChanged(video.isPlaying());
        showPanel();
    }

    public void showPanel() {
        setPanelVisible(true);
        scheduleAutoHide();
    }

    // ------------------------------------------------------------------ 内部

    private boolean supportsSpeed() {
        return Build.VERSION.SDK_INT >= 23;
    }

    private String getSpeedLabel() {
        return activity.getString(R.string.player_speed_format, trimSpeed(speed));
    }

    /** 1.0 -> "1"，1.5 -> "1.5"，0.75 -> "0.75"。 */
    private static String trimSpeed(float value) {
        String text = String.format(Locale.US, "%.2f", value);
        while (text.endsWith("0")) text = text.substring(0, text.length() - 1);
        if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        return text;
    }

    private int safeDuration() {
        if (video == null) return 0;
        try {
            return video.getDuration();
        } catch (Exception e) {
            return 0;
        }
    }

    private int progressToMs(int progress) {
        int duration = safeDuration();
        return duration <= 0 ? 0 : (int) ((long) duration * progress / 1000L);
    }

    private void refresh() {
        if (video == null) return;
        int duration = safeDuration();
        int position = 0;
        try {
            position = video.getCurrentPosition();
        } catch (Exception ignored) {
        }
        if (!dragging && duration > 0) {
            seekBar.setProgress((int) ((long) position * 1000L / duration));
        }
        if (!dragging) updateTimeLabel(position, duration);
        syncButton();
    }

    private void updateTimeLabel(int position) {
        updateTimeLabel(position, safeDuration());
    }

    private void updateTimeLabel(int position, int duration) {
        timeLabel.setText(formatTime(position) + " / " + formatTime(duration));
    }

    private static String formatTime(int ms) {
        if (ms < 0) ms = 0;
        int total = ms / 1000;
        int hours = total / 3600;
        int minutes = (total % 3600) / 60;
        int seconds = total % 60;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    private void syncButton() {
        boolean playing = video != null && video.isPlaying();
        centerButton.setImageResource(playing ? R.drawable.ic_watch_pause : R.drawable.ic_watch_play);
        centerButton.setContentDescription(activity.getString(
                playing ? R.string.player_pause : R.string.player_play));
        // 播放时中央按钮只在控制条可见时出现，避免一直挡画面
        centerButton.setAlpha(0.9f);
    }

    private void togglePanel() {
        boolean showing = centerButton.getVisibility() == VISIBLE;
        setPanelVisible(!showing);
        if (!showing) scheduleAutoHide();
    }

    private void setPanelVisible(boolean visible) {
        int state = visible ? VISIBLE : GONE;
        centerButton.setVisibility(state);
        fullscreenButton.setVisibility(state);
        timeLabel.setVisibility(state);
        if (supportsSpeed()) speedLabel.setVisibility(state);
        // 进度条本身不隐藏，否则播放时看不到进度，只把它压淡一点
        seekBar.setAlpha(visible ? 1f : 0.45f);
        handler.removeCallbacks(autoHide);
    }

    private void scheduleAutoHide() {
        handler.removeCallbacks(autoHide);
        if (video != null && video.isPlaying()) {
            handler.postDelayed(autoHide, HIDE_DELAY_MS);
        }
    }

    private void startBoost() {
        if (!supportsSpeed() || longPressBoost) return;
        longPressBoost = true;
        speedBeforeBoost = speed;
        setSpeedValue(2f, false);
        showPanel();
    }

    private void endBoost() {
        if (!longPressBoost) return;
        longPressBoost = false;
        setSpeedValue(speedBeforeBoost, false);
    }

    private void showSpeedDialog() {
        if (!supportsSpeed()) return;
        final String[] labels = new String[SPEEDS.length];
        int checked = 0;
        for (int i = 0; i < SPEEDS.length; i++) {
            labels[i] = activity.getString(R.string.player_speed_format, trimSpeed(SPEEDS[i]));
            if (Math.abs(SPEEDS[i] - speed) < 0.01f) checked = i;
        }
        new android.app.AlertDialog.Builder(activity)
                .setTitle(R.string.player_speed)
                .setSingleChoiceItems(labels, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        setSpeedValue(SPEEDS[which], true);
                        dialog.dismiss();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void setSpeedValue(float value, boolean persist) {
        if (persist) speed = value;
        applySpeed(value);
        speedLabel.setText(activity.getString(R.string.player_speed_format, trimSpeed(value)));
        if (persist) showPanel();
    }

    private void applySpeed(float value) {
        if (!supportsSpeed() || player == null) return;
        try {
            PlaybackParams params = player.getPlaybackParams();
            params.setSpeed(value);
            player.setPlaybackParams(params);
        } catch (Exception ignored) {
            // 某些机型 / 某些流不支持变速，保持原速即可
        }
    }

    // ------------------------------------------------------------------ 触摸

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragStartX = event.getX();
                dragStartPosition = video == null ? 0 : video.getCurrentPosition();
                dragSeeking = false;
                handler.removeCallbacks(autoHide);
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - dragStartX;
                int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
                if (!dragSeeking && Math.abs(dx) > slop * 2) {
                    dragSeeking = true;
                    dragging = true;
                }
                if (dragSeeking) {
                    int duration = safeDuration();
                    int delta = (int) (dx / Math.max(1, getWidth()) * DRAG_MAX_MS);
                    int target = dragStartPosition + delta;
                    if (target < 0) target = 0;
                    if (duration > 0 && target > duration) target = duration;
                    updateTimeLabel(target, duration);
                    seekBar.setProgress(duration > 0 ? (int) ((long) target * 1000L / duration) : 0);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragSeeking) {
                    int duration = safeDuration();
                    int delta = (int) ((event.getX() - dragStartX) / Math.max(1, getWidth()) * DRAG_MAX_MS);
                    int target = dragStartPosition + delta;
                    if (target < 0) target = 0;
                    if (duration > 0 && target > duration) target = duration;
                    if (video != null) video.seekTo(target);
                    dragSeeking = false;
                    dragging = false;
                    showPanel();
                    refresh();
                }
                endBoost();
                scheduleAutoHide();
                break;
            case MotionEvent.ACTION_CANCEL:
                dragSeeking = false;
                dragging = false;
                endBoost();
                refresh();
                break;
            default:
                break;
        }
        gestures.onTouchEvent(event);
        return true;
    }
}
