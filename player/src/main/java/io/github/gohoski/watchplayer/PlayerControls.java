package io.github.gohoski.watchplayer;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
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

/**
 * 全屏播放器的控制层：进度条、播放/暂停、倍速、关闭，外加手势与表冠。
 *
 * <p>手感参照哔哩终端在手表上的那套，但代码是本仓库自己写的：
 * <ul>
 *     <li>单击：显隐控制条（播放中 3.5 秒自动隐藏）</li>
 *     <li>双击：播放 / 暂停</li>
 *     <li>左右拖动：±120 秒快进快退，松手才 seek</li>
 *     <li>长按：临时 2×，松手恢复（Android 6.0 以下没有倍速接口，自动跳过）</li>
 *     <li>表冠：由宿主页面转发 {@link #seekBy(int)}，一格 5 秒</li>
 * </ul>
 */
public final class PlayerControls extends FrameLayout {

    /** 播放状态回调，宿主用来同步自己的状态。 */
    public interface Listener {
        void onPlayStateChanged(boolean playing);

        /** 点关闭按钮。 */
        void onCloseRequested();
    }

    private static final int DRAG_MAX_MS = 120000;
    private static final long HIDE_DELAY_MS = 3500L;
    private static final long TICK_MS = 400L;
    private static final float[] SPEEDS = {0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f};

    private final Context context;
    private final VideoView video;

    private final ImageView playButton;
    private final ImageView closeButton;
    private final SeekBar seekBar;
    private final TextView timeLabel;
    private final TextView speedLabel;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final GestureDetector gestures;

    private MediaPlayer player;
    private Listener listener;
    private float speed = 1f;
    private boolean dragging;
    private boolean dragSeeking;
    private int dragStartPosition;
    private float dragStartX;
    private boolean boost;
    private float speedBeforeBoost = 1f;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, TICK_MS);
        }
    };

    private final Runnable autoHide = new Runnable() {
        @Override
        public void run() {
            if (video != null && video.isPlaying() && !dragging) setPanelVisible(false);
        }
    };

    public PlayerControls(Context context, VideoView video) {
        super(context);
        this.context = context;
        this.video = video;

        int gap = dp(6f);

        // 关闭：左上角
        closeButton = new ImageView(context);
        closeButton.setImageDrawable(PlayerIcons.create(PlayerIcons.CLOSE, 0xFFFFFFFF));
        closeButton.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        closeButton.setPadding(dp(7f), dp(7f), dp(7f), dp(7f));
        closeButton.setBackgroundDrawable(circle(0x66000000));
        closeButton.setContentDescription(context.getString(R.string.wp_close));
        int closeSize = dp(30f);
        LayoutParams closeLp = new LayoutParams(closeSize, closeSize);
        closeLp.gravity = Gravity.TOP | Gravity.LEFT;
        closeLp.topMargin = gap;
        closeLp.leftMargin = gap;
        addView(closeButton, closeLp);
        closeButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onCloseRequested();
            }
        });

        // 中央：播放 / 暂停
        playButton = new ImageView(context);
        playButton.setImageDrawable(PlayerIcons.create(PlayerIcons.PAUSE, 0xFFFFFFFF));
        playButton.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        playButton.setPadding(dp(8f), dp(8f), dp(8f), dp(8f));
        playButton.setBackgroundDrawable(circle(0x66000000));
        int size = dp(42f);
        LayoutParams centerLp = new LayoutParams(size, size);
        centerLp.gravity = Gravity.CENTER;
        addView(playButton, centerLp);
        playButton.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlayPause();
            }
        });

        // 底部：进度条 + 时间 + 倍速
        LinearLayout bottom = new LinearLayout(context);
        bottom.setOrientation(LinearLayout.VERTICAL);
        bottom.setBackgroundColor(0x8C000000);
        bottom.setPadding(gap, dp(2f), gap, dp(3f));

        seekBar = new SeekBar(context);
        seekBar.setMax(1000);
        seekBar.setPadding(0, 0, 0, 0);
        bottom.addView(seekBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(18f)));

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        timeLabel = new TextView(context);
        timeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        timeLabel.setTextColor(0xFFFFFFFF);
        timeLabel.setText("0:00 / 0:00");
        row.addView(timeLabel, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        speedLabel = new TextView(context);
        speedLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        speedLabel.setTextColor(0xFFFFFFFF);
        speedLabel.setPadding(gap, 0, gap, 0);
        speedLabel.setText(speedText(speed));
        row.addView(speedLabel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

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
        if (!supportsSpeed()) speedLabel.setVisibility(GONE);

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

        gestures = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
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

        setClickable(true);
        handler.post(tick);
    }

    // ------------------------------------------------------------------ 对外接口

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    /** 播放器准备好之后把 MediaPlayer 交进来，倍速要用它。 */
    public void onPrepared(MediaPlayer mp) {
        this.player = mp;
        applySpeed(speed);
        showPanel();
        refresh();
    }

    public void release() {
        this.player = null;
        endBoost();
        handler.removeCallbacks(tick);
        handler.removeCallbacks(autoHide);
    }

    /** 表冠：正数快进，负数快退。 */
    public void seekBy(int deltaMs) {
        if (video == null) return;
        int duration = safeDuration();
        if (duration <= 0) return;
        int target = currentPosition() + deltaMs;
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
        if (listener != null) listener.onPlayStateChanged(video.isPlaying());
        showPanel();
    }

    public void showPanel() {
        setPanelVisible(true);
        scheduleAutoHide();
    }

    public int currentPosition() {
        if (video == null) return 0;
        try {
            return video.getCurrentPosition();
        } catch (Exception e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------ 内部

    private int dp(float value) {
        return (int) (value * context.getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable circle(int color) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.OVAL);
        bg.setColor(color);
        return bg;
    }

    private boolean supportsSpeed() {
        return PlaybackSpeed.supported();
    }

    private String speedText(float value) {
        return context.getString(R.string.wp_speed_format, trimSpeed(value));
    }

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
        int position = currentPosition();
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

    static String formatTime(int ms) {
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

    @SuppressLint("SetTextI18n")
    private void syncButton() {
        boolean playing = video != null && video.isPlaying();
        playButton.setImageDrawable(PlayerIcons.create(
                playing ? PlayerIcons.PAUSE : PlayerIcons.PLAY, 0xFFFFFFFF));
        playButton.setContentDescription(context.getString(
                playing ? R.string.wp_pause : R.string.wp_play));
    }

    private void togglePanel() {
        boolean showing = playButton.getVisibility() == VISIBLE;
        setPanelVisible(!showing);
        if (!showing) scheduleAutoHide();
    }

    private void setPanelVisible(boolean visible) {
        int state = visible ? VISIBLE : GONE;
        playButton.setVisibility(state);
        closeButton.setVisibility(state);
        timeLabel.setVisibility(state);
        if (supportsSpeed()) speedLabel.setVisibility(state);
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
        if (!supportsSpeed() || boost) return;
        boost = true;
        speedBeforeBoost = speed;
        setSpeed(2f, false);
        showPanel();
    }

    private void endBoost() {
        if (!boost) return;
        boost = false;
        setSpeed(speedBeforeBoost, false);
    }

    private void showSpeedDialog() {
        if (!supportsSpeed()) return;
        final String[] labels = new String[SPEEDS.length];
        int checked = 0;
        for (int i = 0; i < SPEEDS.length; i++) {
            labels[i] = speedText(SPEEDS[i]);
            if (Math.abs(SPEEDS[i] - speed) < 0.01f) checked = i;
        }
        new android.app.AlertDialog.Builder(context)
                .setTitle(R.string.wp_speed)
                .setSingleChoiceItems(labels, checked, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        setSpeed(SPEEDS[which], true);
                        dialog.dismiss();
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void setSpeed(float value, boolean persist) {
        if (persist) speed = value;
        applySpeed(value);
        speedLabel.setText(speedText(value));
        if (persist) showPanel();
    }

    private void applySpeed(float value) {
        PlaybackSpeed.apply(player, value);
    }

    // ------------------------------------------------------------------ 触摸

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                dragStartX = event.getX();
                dragStartPosition = currentPosition();
                dragSeeking = false;
                handler.removeCallbacks(autoHide);
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getX() - dragStartX;
                int slop = ViewConfiguration.get(context).getScaledTouchSlop();
                if (!dragSeeking && Math.abs(dx) > slop * 2) {
                    dragSeeking = true;
                    dragging = true;
                }
                if (dragSeeking) {
                    int duration = safeDuration();
                    int target = clamp(dragStartPosition + dragDelta(event), duration);
                    updateTimeLabel(target, duration);
                    seekBar.setProgress(duration > 0 ? (int) ((long) target * 1000L / duration) : 0);
                }
                break;
            case MotionEvent.ACTION_UP:
                if (dragSeeking) {
                    int duration = safeDuration();
                    int target = clamp(dragStartPosition + dragDelta(event), duration);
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

    private int dragDelta(MotionEvent event) {
        float dx = event.getX() - dragStartX;
        return (int) (dx / Math.max(1, getWidth()) * DRAG_MAX_MS);
    }

    private static int clamp(int value, int duration) {
        if (value < 0) return 0;
        if (duration > 0 && value > duration) return duration;
        return value;
    }
}
