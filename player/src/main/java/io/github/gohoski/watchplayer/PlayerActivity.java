package io.github.gohoski.watchplayer;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.SurfaceTexture;
import android.media.AudioManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.DisplayMetrics;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RelativeLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Timer;
import java.util.TimerTask;

import tv.danmaku.ijk.media.player.IMediaPlayer;
import tv.danmaku.ijk.media.player.IjkMediaPlayer;

/**
 * 手表全屏播放页。
 *
 * <p><b>来源声明</b>：本文件的播放内核接法（ijk 选项、surface / texture 双通道、
 * {@code changeVideoSize} 的等比与圆屏算法、缩放拖动手势、长按 3×、进度定时器）改编自
 * <b>哔哩终端 BiliClient</b> 的 {@code com.RobinNotBad.BiliClient.activity.player.PlayerActivity}
 * （GPL-3.0）。原文件 3105 行，含弹幕、字幕、画质、分P、互动视频、直播、听视频、电池等
 * B 站业务；本仓库只保留"把一路视频放出来"所需的部分，并按手表屏幕裁剪了控制层。
 *
 * <p>调用方只需要给地址：
 * <pre>
 * Intent intent = new Intent(context, PlayerActivity.class);
 * intent.putExtra(PlayerActivity.EXTRA_URL, playableUrl);
 * intent.putExtra(PlayerActivity.EXTRA_POSITION, positionMs);
 * startActivityForResult(intent, REQUEST);
 * </pre>
 */
public class PlayerActivity extends Activity implements IjkMediaPlayer.OnPreparedListener {

    /** 要播放的地址。 */
    public static final String EXTRA_URL = "io.github.gohoski.watchplayer.URL";
    /** 调用方自己的视频标识，可选，本页不解析，只用它做日志/扩展。 */
    public static final String EXTRA_ID = "io.github.gohoski.watchplayer.ID";
    /** 标题，可选。 */
    public static final String EXTRA_TITLE = "io.github.gohoski.watchplayer.TITLE";
    /** 起始进度（毫秒），可选。 */
    public static final String EXTRA_POSITION = "io.github.gohoski.watchplayer.POSITION";
    /** 返回给调用方的退出进度（毫秒）。 */
    public static final String RESULT_POSITION = "io.github.gohoski.watchplayer.RESULT_POSITION";

    /** 表冠一格跳多少毫秒。 */
    private static final int CROWN_STEP_MS = 5000;
    /** 控制条 4 秒后自动隐藏（与 BiliClient 的 hidecon 一致）。 */
    private static final long HIDE_DELAY_MS = 4000L;

    private static boolean sLibsLoaded = false;
    private boolean destroyed = false;

    private IjkMediaPlayer ijkPlayer;

    private SurfaceView surfaceView;
    private TextureView textureView;
    private SurfaceTexture mSurfaceTexture;

    private RelativeLayout root_layout, layout_control, layout_top, layout_video;
    private LinearLayout bottom_control, loading_info, layout_speed;
    private RelativeLayout bottom_buttons;

    private ImageView button_video;
    private SeekBar seekbar_progress, seekbar_speed;
    private TextView text_title, text_progress, text_speed, text_newspeed, text_volume,
            loading_text0, loading_text1, text_loop;
    private ProgressBar loading_progress;

    private Timer progressTimer;
    private Handler mainHandler;

    private String video_url;
    private boolean isPlaying, isPrepared, isSeeking, loop_enabled = false;
    private boolean gesture_moved, gesture_scaled, gesture_click_disabled;
    private boolean onLongClick = false;

    private int video_all, video_now, video_now_last;
    private int screen_width, screen_height, video_width, video_height;
    private float video_origX, video_origY, previousX, previousY;
    private long timestamp_click;
    private int startPosition;

    private AudioManager audioManager;
    private ScaleGestureDetector scaleGestureDetector;
    private ViewScaleGestureListener scaleGestureListener;

    private final float[] speed_values = {0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 1.75F, 2.0F, 3.0F};
    private final String[] speed_strs = {"x 0.5", "x 0.75", "x 1.0", "x 1.25", "x 1.5", "x 1.75", "x 2.0", "x 3.0"};
    private int speed_index = 2;

    // ------------------------------------------------------------------ 生命周期

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        setContentView(R.layout.watch_player);
        findview();

        video_url = getIntent().getStringExtra(EXTRA_URL);
        startPosition = getIntent().getIntExtra(EXTRA_POSITION, 0);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (video_url == null || video_url.length() == 0) {
            finish();
            return;
        }
        text_title.setText(title == null ? "" : title);

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        mainHandler = new Handler(Looper.getMainLooper());

        initUI();
        setVideoGestures();
        hideSystemUi();

        // ijk 的 .so 只需加载一次（BiliClient 也是这么写的）
        if (!sLibsLoaded) {
            IjkMediaPlayer.loadLibrariesOnce(null);
            sLibsLoaded = true;
        }
        ijkPlayer = new IjkMediaPlayer();

        setDisplay();
    }

    private void findview() {
        root_layout = findViewById(R.id.root_layout);
        layout_control = findViewById(R.id.control_layout);
        layout_top = findViewById(R.id.top);
        layout_video = findViewById(R.id.videoArea);
        bottom_control = findViewById(R.id.bottom_control);
        bottom_buttons = findViewById(R.id.bottom_buttons);
        loading_info = findViewById(R.id.loading_info);
        layout_speed = findViewById(R.id.layout_speed);

        button_video = findViewById(R.id.button_video);
        seekbar_progress = findViewById(R.id.videoprogress);
        seekbar_speed = findViewById(R.id.seekbar_speed);
        text_title = findViewById(R.id.text_title);
        text_progress = findViewById(R.id.text_progress);
        text_speed = findViewById(R.id.text_speed);
        text_newspeed = findViewById(R.id.text_newspeed);
        text_loop = findViewById(R.id.text_loop);
        text_volume = findViewById(R.id.showsound);
        loading_text0 = findViewById(R.id.loading_text0);
        loading_text1 = findViewById(R.id.loading_text1);
        loading_progress = findViewById(R.id.loading_progress);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (ijkPlayer != null && isPrepared && isPlaying) playerPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        destroyed = true;
        cancelAllTimers();
        if (ijkPlayer != null) {
            try {
                ijkPlayer.stop();
                ijkPlayer.release();
            } catch (Exception ignored) {
            }
            ijkPlayer = null;
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        hideSystemUi();
    }

    // ------------------------------------------------------------------ 播放内核（改编自 BiliClient）

    private void setDisplay() {
        DisplayMetrics displayMetrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);
        screen_width = displayMetrics.widthPixels;
        screen_height = displayMetrics.heightPixels;

        root_layout.setBackgroundColor(0xFF000000);

        // ijk 的选项整块照抄 BiliClient（听视频、直播、弹幕相关的那几条已删）
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_loop_filter", 48);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "opensles", 0);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-auto-rotate", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-handle-resolution-change", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "framedrop", 4);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "start-on-prepared", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "analyzeduration", 100);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "soundtouch", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "dns_cache_clear", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "fflags", "flush_packets");
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "reconnect", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "packet-buffering", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "max-buffer-size", 15 * 1024 * 1024);

        // Texture 还是 Surface：BiliClient 里是"设置项 + SDK<26 默认 Texture"，
        // 手表这边统一按 SDK 版本走，省掉一个设置项。
        boolean useTexture = Build.VERSION.SDK_INT < 26;

        if (useTexture) {
            textureView = new TextureView(this);
            textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture surfaceTexture, int i, int i1) {
                    mSurfaceTexture = surfaceTexture;
                    if (!destroyed && ijkPlayer != null) {
                        ijkPlayer.setSurface(new Surface(surfaceTexture));
                        if (!isPrepared) MPPrepare(video_url);
                        else ijkPlayer.seekTo(seekbar_progress.getProgress());
                    }
                }

                @Override
                public void onSurfaceTextureSizeChanged(SurfaceTexture surfaceTexture, int i, int i1) {
                }

                @Override
                public boolean onSurfaceTextureDestroyed(SurfaceTexture surfaceTexture) {
                    mSurfaceTexture = null;
                    if (!destroyed && ijkPlayer != null) ijkPlayer.setSurface(null);
                    return true;
                }

                @Override
                public void onSurfaceTextureUpdated(SurfaceTexture surfaceTexture) {
                }
            });
            layout_video.addView(textureView, new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            surfaceView = new SurfaceView(this);
            layout_video.addView(surfaceView, new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            final SurfaceHolder holder = surfaceView.getHolder();
            // BiliClient 用 200ms 定时器轮询 holder；这里改成回调 + surface 已就绪时直接开播
            holder.addCallback(new SurfaceHolder.Callback() {
                @Override
                public void surfaceCreated(SurfaceHolder surfaceHolder) {
                    if (destroyed || ijkPlayer == null) return;
                    ijkPlayer.setDisplay(surfaceHolder);
                    if (!isPrepared) MPPrepare(video_url);
                    else ijkPlayer.seekTo(seekbar_progress.getProgress());
                }

                @Override
                public void surfaceChanged(SurfaceHolder surfaceHolder, int i, int i1, int i2) {
                }

                @Override
                public void surfaceDestroyed(SurfaceHolder surfaceHolder) {
                    if (isPrepared && !destroyed && ijkPlayer != null) ijkPlayer.setDisplay(null);
                }
            });
            if (holder.getSurface() != null && holder.getSurface().isValid()) {
                ijkPlayer.setDisplay(holder);
                MPPrepare(video_url);
            }
        }
    }

    private void MPPrepare(final String nowurl) {
        if (ijkPlayer == null || destroyed) return;
        ijkPlayer.setOnPreparedListener(this);
        runOnUiThread(() -> loading_text0.setText(getString(R.string.wp_loading_video)));

        try {
            if (nowurl.contains("http")) {
                // BiliClient 会带 Referer 与 Cookie；这里只保留 Referer，B 站直链需要它
                Map<String, String> headers = new HashMap<String, String>();
                headers.put("Referer", "https://www.bilibili.com/");
                ijkPlayer.setDataSource(nowurl, headers);
            } else {
                ijkPlayer.setDataSource(nowurl);
            }
        } catch (IOException e) {
            e.printStackTrace();
        }

        ijkPlayer.setOnCompletionListener(iMediaPlayer -> {
            if (loop_enabled) {
                ijkPlayer.seekTo(0);
                ijkPlayer.start();
                return;
            }
            isPlaying = false;
            finishWithPosition(ijkPlayer.getDuration());
        });

        ijkPlayer.setOnErrorListener((iMediaPlayer, what, extra) -> {
            Toast.makeText(PlayerActivity.this, R.string.wp_error, Toast.LENGTH_LONG).show();
            finishWithPosition(0);
            return true;
        });

        ijkPlayer.setOnBufferingUpdateListener((mp, percent) ->
                seekbar_progress.setSecondaryProgress(percent * video_all / 100));

        ijkPlayer.setOnInfoListener((mp, what, extra) -> {
            if (what == IMediaPlayer.MEDIA_INFO_BUFFERING_START) {
                runOnUiThread(() -> {
                    loading_info.setVisibility(View.VISIBLE);
                    loading_text0.setText(getString(R.string.wp_buffering));
                    loading_text1.setText("");
                });
            } else if (what == IMediaPlayer.MEDIA_INFO_BUFFERING_END) {
                runOnUiThread(() -> loading_info.setVisibility(View.GONE));
            }
            return false;
        });

        ijkPlayer.setScreenOnWhilePlaying(true);
        ijkPlayer.prepareAsync();
    }

    @SuppressLint("SetTextI18n")
    @Override
    public void onPrepared(IMediaPlayer mediaPlayer) {
        if (destroyed) {
            if (ijkPlayer != null) ijkPlayer.release();
            return;
        }

        isPrepared = true;
        video_all = (int) ijkPlayer.getDuration();

        changeVideoSize();

        seekbar_progress.setMax(video_all);
        seekbar_progress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                text_progress.setText(formatTime(progress) + " / " + formatTime(video_all));
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                isSeeking = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                isSeeking = false;
                if (ijkPlayer != null) ijkPlayer.seekTo(seekBar.getProgress());
                autohideReset();
            }
        });

        if (startPosition > 5000) {
            ijkPlayer.seekTo(startPosition);
            Toast.makeText(this, R.string.wp_resume_from_last, Toast.LENGTH_SHORT).show();
        }
        startPosition = 0;

        // 倍速面板（BiliClient 的 seekbar_speed 1:1 搬过来）
        seekbar_speed.setProgress(speed_index);
        seekbar_speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                speed_index = progress;
                if (ijkPlayer != null) ijkPlayer.setSpeed(speed_values[progress]);
                text_speed.setText(speed_strs[progress]);
                text_newspeed.setText(speed_strs[progress]);
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        text_speed.setText(speed_strs[speed_index]);
        text_newspeed.setText(speed_strs[speed_index]);
        text_speed.setOnClickListener(view -> layout_speed.setVisibility(View.VISIBLE));
        layout_speed.setOnClickListener(view -> layout_speed.setVisibility(View.GONE));

        updateLoopLabel();
        text_loop.setOnClickListener(view -> {
            loop_enabled = !loop_enabled;
            updateLoopLabel();
        });

        button_video.setOnClickListener(view -> controlVideo());
        button_video.setImageDrawable(PlayerIcons.create(PlayerIcons.PAUSE, 0xFFFFFFFF));

        loading_info.setVisibility(View.GONE);
        isPlaying = true;

        progressChange();
        ijkPlayer.start();
    }

    private void updateLoopLabel() {
        text_loop.setText(loop_enabled ? R.string.wp_loop_on : R.string.wp_loop_off);
    }

    /**
     * 计算视频区域大小并居中。
     *
     * <p>普通屏用 BiliClient 的等比适配；圆屏用它的"内接矩形"算法，
     * 保证四角不被弧边吃掉（{@code sqrt(w^2 / (h^2/w^2 + 1))}）。
     */
    private void changeVideoSize() {
        if (!isPrepared || ijkPlayer == null) return;
        int width = ijkPlayer.getVideoWidth();
        int height = ijkPlayer.getVideoHeight();
        if (width == 0 || height == 0) return;

        if (isRoundScreen()) {
            float video_mul = (float) height / (float) width;
            double sqrt = Math.sqrt(screen_width * screen_width
                    / ((double) (height * height) / (width * width) + 1));
            video_height = (int) (sqrt * video_mul + 0.5);
            video_width = (int) (sqrt + 0.5);
        } else {
            int width_case1 = width * screen_height / height;
            int height_case2 = height * screen_width / width;
            if (width_case1 <= screen_width) {
                video_width = width_case1;
                video_height = screen_height;
            } else {
                video_width = screen_width;
                video_height = height_case2;
            }
        }

        runOnUiThread(() -> {
            layout_video.setLayoutParams(new RelativeLayout.LayoutParams(video_width, video_height));
            video_origX = (screen_width - video_width) / 2f;
            video_origY = (screen_height - video_height) / 2f;
            layout_video.postDelayed(() -> {
                layout_video.setX(video_origX);
                layout_video.setY(video_origY);
            }, 60); // BiliClient 的原注释：要等上面的绘制完成
        });
    }

    private void progressChange() {
        cancelProgressTimer();
        progressTimer = new Timer();
        progressTimer.schedule(new TimerTask() {
            @Override
            public void run() {
                if (!isPrepared || !isPlaying || isSeeking || ijkPlayer == null || destroyed) return;
                video_now = (int) ijkPlayer.getCurrentPosition();
                if (video_now_last != video_now) {
                    video_now_last = video_now;
                    runOnUiThread(() -> {
                        seekbar_progress.setProgress(video_now);
                        text_progress.setText(formatTime(video_now) + " / " + formatTime(video_all));
                    });
                }
            }
        }, 0, 250);
    }

    // ------------------------------------------------------------------ 控制层

    private void initUI() {
        DisplayMetrics displayMetrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);
        screen_width = displayMetrics.widthPixels;
        screen_height = displayMetrics.heightPixels;

        if (isRoundScreen()) {
            // BiliClient 的圆屏留白策略：进度条与按钮再往里收一圈
            int padding = (int) (screen_width * 0.03);
            bottom_buttons.setPadding(padding * 2, 0, padding * 2, padding);
            layout_top.setPadding(padding * 6, padding, padding * 6, 0);
        }

        layout_top.setOnClickListener(view -> finishWithPosition(video_now));
        button_video.setImageDrawable(PlayerIcons.create(PlayerIcons.PLAY, 0xFFFFFFFF));

        showcon();
        hidecon.run();
    }

    @SuppressLint("ClickableViewAccessibility")
    private void setVideoGestures() {
        scaleGestureListener = new ViewScaleGestureListener(layout_video);
        scaleGestureDetector = new ScaleGestureDetector(this, scaleGestureListener);

        layout_control.setOnTouchListener((v, event) -> {
            int action = event.getActionMasked();
            int pointerCount = event.getPointerCount();
            boolean singleTouch = pointerCount == 1;
            boolean doubleTouch = pointerCount == 2;

            scaleGestureDetector.onTouchEvent(event);
            boolean gesture_scaling = scaleGestureListener.scaling;
            if (!gesture_scaled && gesture_scaling) gesture_scaled = true;

            switch (action) {
                case MotionEvent.ACTION_MOVE:
                    if (singleTouch) {
                        if (gesture_scaling) {
                            videoMoveBy(0, 0); // 防止单指缩放出框
                        } else if (!gesture_scaled) {
                            float currentX = event.getX(0);
                            float currentY = event.getY(0);
                            float deltaX = currentX - previousX;
                            float deltaY = currentY - previousY;
                            if (deltaX != 0f || deltaY != 0f) {
                                videoMoveBy(deltaX, deltaY);
                                previousX = currentX;
                                previousY = currentY;
                            }
                        }
                    }
                    if (doubleTouch) {
                        float currentX = (event.getX(0) + event.getX(1)) / 2;
                        float currentY = (event.getY(0) + event.getY(1)) / 2;
                        float deltaX = currentX - previousX;
                        float deltaY = currentY - previousY;
                        if (deltaX != 0f || deltaY != 0f) {
                            videoMoveBy(deltaX, deltaY);
                            previousX = currentX;
                            previousY = currentY;
                        }
                    }
                    break;

                case MotionEvent.ACTION_DOWN:
                    if (singleTouch) {
                        previousX = event.getX(0);
                        previousY = event.getY(0);
                    }
                    break;

                case MotionEvent.ACTION_POINTER_DOWN:
                    if (doubleTouch) {
                        previousX = (event.getX(0) + event.getX(1)) / 2;
                        previousY = (event.getY(0) + event.getY(1)) / 2;
                    }
                    break;

                case MotionEvent.ACTION_POINTER_UP:
                    if (doubleTouch) {
                        int index = event.getActionIndex();
                        previousX = event.getX(index == 0 ? 1 : 0);
                        previousY = event.getY(index == 0 ? 1 : 0);
                    }
                    break;

                case MotionEvent.ACTION_UP:
                    if (onLongClick) {
                        onLongClick = false;
                        if (ijkPlayer != null) ijkPlayer.setSpeed(speed_values[speed_index]);
                        text_speed.setText(speed_strs[speed_index]);
                    }
                    if (gesture_moved) gesture_moved = false;
                    if (gesture_scaled) gesture_scaled = false;
                    break;
                default:
                    break;
            }

            if (!gesture_click_disabled && (gesture_moved || gesture_scaled)) {
                gesture_click_disabled = true;
                hidecon.run();
            }

            return false;
        });

        layout_control.setOnClickListener(view -> {
            if (gesture_click_disabled) gesture_click_disabled = false;
            else clickUI();
        });

        layout_control.setOnLongClickListener(view -> {
            if (ijkPlayer != null && isPlaying) {
                if (!onLongClick && !gesture_click_disabled) {
                    hidecon.run();
                    ijkPlayer.setSpeed(3.0F);
                    text_speed.setText("x 3.0");
                    onLongClick = true;
                    return true;
                }
                return false;
            }
            return false;
        });
    }

    private void clickUI() {
        long now_timestamp = System.currentTimeMillis();
        if (now_timestamp - timestamp_click < 300) {
            // 双击：先把画面缩放复位（BiliClient 的逻辑），否则播放 / 暂停
            if (scaleGestureListener != null && scaleGestureListener.can_reset) {
                scaleGestureListener.can_reset = false;
                layout_video.setX(video_origX);
                layout_video.setY(video_origY);
                layout_video.setScaleX(1.0f);
                layout_video.setScaleY(1.0f);
            } else {
                controlVideo();
                showcon();
            }
        } else {
            timestamp_click = now_timestamp;
            if (layout_top.getVisibility() == View.GONE) showcon();
            else hidecon.run();
        }
    }

    private void showcon() {
        layout_top.setVisibility(View.VISIBLE);
        bottom_control.setVisibility(View.VISIBLE);
        seekbar_progress.setVisibility(View.VISIBLE);
        seekbar_progress.setEnabled(false);
        seekbar_progress.postDelayed(progressbarEnable, 200);
        autohideReset();
    }

    private final Runnable progressbarEnable = () -> seekbar_progress.setEnabled(true);

    private final Runnable hidecon = () -> {
        layout_top.setVisibility(View.GONE);
        bottom_control.setVisibility(View.GONE);
        seekbar_progress.setVisibility(View.GONE);
        layout_speed.setVisibility(View.GONE);
    };

    private void autohideReset() {
        layout_control.removeCallbacks(hidecon);
        layout_control.postDelayed(hidecon, HIDE_DELAY_MS);
    }

    public void controlVideo() {
        if (isPlaying) {
            playerPause();
        } else {
            if (video_now >= video_all - 250 && ijkPlayer != null) {
                ijkPlayer.seekTo(0);
            }
            playerResume();
        }
        autohideReset();
    }

    private void playerPause() {
        isPlaying = false;
        if (ijkPlayer != null && isPrepared) ijkPlayer.pause();
        if (button_video != null) {
            button_video.setImageDrawable(PlayerIcons.create(PlayerIcons.PLAY, 0xFFFFFFFF));
        }
    }

    private void playerResume() {
        isPlaying = true;
        if (ijkPlayer != null && isPrepared) ijkPlayer.start();
        if (button_video != null) {
            button_video.setImageDrawable(PlayerIcons.create(PlayerIcons.PAUSE, 0xFFFFFFFF));
        }
    }

    private void videoMoveBy(float dx, float dy) {
        float x = dx + layout_video.getX();
        float y = dy + layout_video.getY();

        float width_delta = 0.5f * video_width * (layout_video.getScaleX() - 1f);
        float height_delta = 0.5f * video_height * (layout_video.getScaleY() - 1f);
        float video_x_min = video_origX - width_delta;
        float video_x_max = video_origX + width_delta;
        float video_y_min = video_origY - height_delta;
        float video_y_max = video_origY + height_delta;

        if (x < video_x_min) x = video_x_min;
        if (x > video_x_max) x = video_x_max;
        if (y < video_y_min) y = video_y_min;
        if (y > video_y_max) y = video_y_max;

        if (layout_video.getX() != x || layout_video.getY() != y) {
            layout_video.setX(x);
            layout_video.setY(y);
            if (!gesture_moved && (Math.abs(video_origX - x) > 5f || Math.abs(video_origY - y) > 5f)) {
                gesture_moved = true;
            }
        }
    }

    // ------------------------------------------------------------------ 按键 / 表冠

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK
                || keyCode == KeyEvent.KEYCODE_MENU
                || keyCode == KeyEvent.KEYCODE_ESCAPE
                || keyCode == 285) {
            finishWithPosition(video_now);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            changeVolume(true);
            return true;
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            changeVolume(false);
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (Build.VERSION.SDK_INT >= 18 && event.getAction() == MotionEvent.ACTION_SCROLL) {
            boolean rotary = false;
            try {
                rotary = event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER);
            } catch (Exception ignored) {
            }
            if (rotary && ijkPlayer != null && isPrepared) {
                float axis = event.getAxisValue(MotionEvent.AXIS_SCROLL);
                if (axis != 0f) {
                    seekToPosition(video_now + (axis > 0 ? CROWN_STEP_MS : -CROWN_STEP_MS));
                    return true;
                }
            }
        }
        return super.onGenericMotionEvent(event);
    }

    private void seekToPosition(long position) {
        if (position < 0) position = 0;
        if (video_all > 0 && position > video_all) position = video_all;
        if (ijkPlayer != null) ijkPlayer.seekTo(position);
        video_now = (int) position;
        seekbar_progress.setProgress(video_now);
        text_progress.setText(formatTime(video_now) + " / " + formatTime(video_all));
        showcon();
    }

    private void changeVolume(boolean add_or_cut) {
        int volumeNow = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC);
        int volumeMax = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int volumeNew = volumeNow + (add_or_cut ? 1 : -1);
        if (volumeNew >= 0 && volumeNew <= volumeMax) {
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, volumeNew, 0);
            volumeNow = volumeNew;
        }
        int show = (int) ((float) volumeNow / (float) volumeMax * 100);
        text_volume.setVisibility(View.VISIBLE);
        text_volume.setText(getString(R.string.wp_volume, show));
        text_volume.removeCallbacks(hideVolume);
        text_volume.postDelayed(hideVolume, 3000);
        autohideReset();
    }

    private final Runnable hideVolume = () -> text_volume.setVisibility(View.GONE);

    // ------------------------------------------------------------------ 工具

    private void finishWithPosition(long position) {
        if (destroyed) {
            setResult(RESULT_OK, null);
            finish();
            return;
        }
        Intent data = new Intent();
        data.putExtra(RESULT_POSITION, (int) Math.max(position, 0));
        setResult(RESULT_OK, data);
        destroyed = true;
        finish();
    }

    /** 调用方取退出进度，没有则返回 -1。 */
    public static int readPosition(Intent data) {
        if (data == null) return -1;
        return data.getIntExtra(RESULT_POSITION, -1);
    }

    static String formatTime(int ms) {
        if (ms < 0) ms = 0;
        int total = ms / 1000;
        int hours = total / 3600;
        int minutes = (total % 3600) / 60;
        int seconds = total % 60;
        if (hours > 0) return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
    }

    private boolean isRoundScreen() {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                WindowInsets insets = getWindow().getDecorView().getRootWindowInsets();
                if (insets != null) return insets.isRound();
            } catch (Throwable ignored) {
            }
        }
        DisplayMetrics dm = getResources().getDisplayMetrics();
        float ratio = (float) dm.widthPixels / (float) dm.heightPixels;
        return ratio >= 0.95f && ratio <= 1.05f;
    }

    private void hideSystemUi() {
        if (Build.VERSION.SDK_INT < 16) return;
        int flags = View.SYSTEM_UI_FLAG_FULLSCREEN;
        if (Build.VERSION.SDK_INT >= 19) {
            flags |= View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void cancelProgressTimer() {
        if (progressTimer != null) {
            progressTimer.cancel();
            progressTimer = null;
        }
    }

    private void cancelAllTimers() {
        cancelProgressTimer();
    }
}
