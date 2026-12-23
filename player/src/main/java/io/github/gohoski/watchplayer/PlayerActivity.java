package io.github.gohoski.watchplayer;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.SurfaceTexture;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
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

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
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
 * <p><b>与上游的差异</b>：上游只跑 ijk 一条路，这里多了一条<b>系统解码兜底</b>——
 * ijk 解不开（缺 TLS、403、容器不支持等）时自动切到 framework 的 {@link MediaPlayer}，
 * 保证视频能放出来，而不是直接报"无法播放"。
 */
public class PlayerActivity extends Activity implements IjkMediaPlayer.OnPreparedListener {

    private static final String TAG = "WatchPlayer";

    /** 要播放的地址。 */
    public static final String EXTRA_URL = "io.github.gohoski.watchplayer.URL";
    /** 调用方自己的视频标识，可选，本页不解析，只用它做日志。 */
    public static final String EXTRA_ID = "io.github.gohoski.watchplayer.ID";
    /** 标题，可选。 */
    public static final String EXTRA_TITLE = "io.github.gohoski.watchplayer.TITLE";
    /** 起始进度（毫秒），可选。 */
    public static final String EXTRA_POSITION = "io.github.gohoski.watchplayer.POSITION";
    /** 返回给调用方的退出进度（毫秒）。 */
    public static final String RESULT_POSITION = "io.github.gohoski.watchplayer.RESULT_POSITION";
    /**
     * 听视频：true 时只要声音——不占屏幕、不阻止熄屏，切到后台/熄屏继续放。
     * 对应 BiliClient 播放页里"听视频"那套逻辑。
     */
    public static final String EXTRA_AUDIO_ONLY = "io.github.gohoski.watchplayer.AUDIO_ONLY";
    /**
     * HTTP 代理地址，形如 {@code 127.0.0.1:7890}，可选。
     * 传了就通过 ijk 的 {@code http_proxy} 走代理拉流；不传直连。
     */
    public static final String EXTRA_PROXY = "io.github.gohoski.watchplayer.PROXY";

    /** 表冠一格跳多少毫秒。 */
    private static final int CROWN_STEP_MS = 5000;
    /** 控制条 4 秒后自动隐藏（与 BiliClient 的 hidecon 一致）。 */
    private static final long HIDE_DELAY_MS = 4000L;
    /**
     * ijk 不带 UA 时，googlevideo / 多数 CDN 会直接 403；BiliClient 也传这条。
     * 用一个桌面 Chrome UA，兼容面最广。
     */
    private static final String HTTP_UA =
            "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "Chrome/120.0.0.0 Mobile Safari/537.36";

    private static boolean sLibsLoaded = false;
    private boolean destroyed = false;

    private IjkMediaPlayer ijkPlayer;
    private MediaPlayer sysPlayer;

    private SurfaceView surfaceView;
    private TextureView textureView;
    private SurfaceTexture mSurfaceTexture;

    private RelativeLayout root_layout, layout_control, layout_top, layout_video;
    private LinearLayout bottom_control, loading_info, layout_speed;
    private RelativeLayout bottom_buttons;

    private ImageView button_video, button_sound_cut, button_sound_add;
    private ImageView btn_back, btn_audio_only, btn_rotate, btn_loop, btn_speed;
    private LinearLayout right_control;
    private SeekBar seekbar_progress, seekbar_speed;
    private TextView text_title, text_progress, text_speed, text_newspeed, text_volume,
            loading_text0, loading_text1, text_loop;
    private ProgressBar loading_progress;

    private Timer progressTimer;
    private Handler mainHandler;

    private String video_url;
    private boolean isPlaying, isPrepared, isSeeking, loop_enabled = false;

    // 下面几项来自 PlayerPrefs（移植自哔哩终端「设置 → 播放器」），进页面时读一次
    private boolean hardwareDecode = true;
    private boolean audioCodec = false;
    private boolean longClickSpeed = true;
    private boolean scaleEnabled = true;
    private boolean doubleMoveEnabled = true;
    private boolean backgroundPlay = false;
    private String displayMode = PlayerPrefs.DISPLAY_AUTO;
    /** 流地址要不要经代理拉，空 = 直连。 */
    private String proxyAddress;
    private boolean gesture_moved, gesture_scaled, gesture_click_disabled;
    private boolean onLongClick = false;

    /** 已切到系统解码。 */
    private boolean usingSystem = false;
    /** 已经尝试过一次兜底，避免 ijk 与系统解码来回切。 */
    private boolean triedFallback = false;
    /** 进度条 / 倍速面板是否已经绑过监听（两条内核共用同一套 UI）。 */
    private boolean uiBound = false;
    /** 兜底后要跳到的位置。 */
    private int pendingSeek = 0;

    /** 卡在"缓冲中"的看门狗：记录开始时刻与已执行到第几级自愈。 */
    private long bufferingSince = 0L;
    private int watchdogStage = 0;
    private int watchdogLastPos = -1;
    /** 换内核重来之后要回到的位置。 */
    private int resumeAt = 0;
    private static final String DIAG_FILE = "player_diag.txt";

    private int video_all, video_now, video_now_last;
    private int screen_width, screen_height, video_width, video_height;
    private float video_origX, video_origY, previousX, previousY;
    private long timestamp_click;
    private int startPosition;

    private AudioManager audioManager;
    private ScaleGestureDetector scaleGestureDetector;
    private ViewScaleGestureListener scaleGestureListener;

    /** 是否"听视频"模式。 */
    private boolean audioOnly = false;
    /** 听视频时的部分唤醒锁：熄屏后 CPU 还要能继续喂数据给解码器。 */
    private PowerManager.WakeLock audioWakeLock;
    private View layout_audio;
    private TextView audio_time;
    private TextView audio_title;

    private final float[] speed_values = {0.5F, 0.75F, 1.0F, 1.25F, 1.5F, 1.75F, 2.0F, 3.0F};
    private final String[] speed_strs = {"x 0.5", "x 0.75", "x 1.0", "x 1.25", "x 1.5", "x 1.75", "x 2.0", "x 3.0"};
    private int speed_index = 2;

    // ------------------------------------------------------------------ 生命周期

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(rescale(base));
    }

    /**
     * 按宿主设置的界面缩放重建 Context。
     *
     * <p>播放器是独立库，不读宿主偏好；宿主在拉起前用 {@link PlayerUi#setDensityDpi(int)} 告知
     * 当前缩放档位（-1 / 160 / 200 / 240 / 280 这种 densityDpi）。
     */
    private static Context rescale(Context base) {
        if (Build.VERSION.SDK_INT < 17) return base;
        int dpi = PlayerUi.getDensityDpi();
        if (dpi < 72) return base;
        try {
            Configuration conf = base.getResources().getConfiguration();
            if (conf.densityDpi == dpi) return base;
            Configuration copy = new Configuration(conf);
            copy.densityDpi = dpi;
            copy.fontScale = 1f;
            return base.createConfigurationContext(copy);
        } catch (Throwable t) {
            return base;
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // 播放器设置（移植自哔哩终端）：进页面读一次，本页所有行为都按它走
        hardwareDecode = PlayerPrefs.isHardwareDecode(this);
        audioCodec = PlayerPrefs.isAudioCodecEnabled(this);
        displayMode = PlayerPrefs.getDisplayMode(this);
        longClickSpeed = PlayerPrefs.isLongClickSpeed(this);
        scaleEnabled = PlayerPrefs.isScaleEnabled(this);
        doubleMoveEnabled = PlayerPrefs.isDoubleMoveEnabled(this);
        backgroundPlay = PlayerPrefs.isBackgroundPlay(this);
        loop_enabled = PlayerPrefs.isLoopEnabled(this);

        // 听视频：调用方显式指定优先，否则跟随设置里的默认值
        audioOnly = getIntent().getBooleanExtra(EXTRA_AUDIO_ONLY, false)
                || PlayerPrefs.isAudioOnlyDefault(this);
        if (!audioOnly) {
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);

        setContentView(R.layout.watch_player);
        findview();

        proxyAddress = getIntent().getStringExtra(EXTRA_PROXY);
        video_url = getIntent().getStringExtra(EXTRA_URL);
        startPosition = getIntent().getIntExtra(EXTRA_POSITION, 0);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (video_url == null || video_url.length() == 0) {
            finish();
            return;
        }
        text_title.setText(title == null ? "" : title);
        Log.i(TAG, "open url=" + mask(video_url) + (audioOnly ? " (audio only)" : ""));
        diag("=== open " + mask(video_url) + " audioOnly=" + audioOnly
                + " hw=" + hardwareDecode + " proxy=" + (proxyAddress == null ? "none" : proxyAddress)
                + " display=" + displayMode);

        audioManager = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
        mainHandler = new Handler(Looper.getMainLooper());

        initUI();
        setVideoGestures();
        hideSystemUi();
        if (audioOnly) applyAudioOnly(title);
        else if (backgroundPlay) acquirePartialWakeLock();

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
        button_sound_cut = findViewById(R.id.button_sound_cut);
        button_sound_add = findViewById(R.id.button_sound_add);
        btn_back = findViewById(R.id.btn_back);
        btn_audio_only = findViewById(R.id.btn_audio_only);
        btn_rotate = findViewById(R.id.btn_rotate);
        btn_loop = findViewById(R.id.btn_loop);
        btn_speed = findViewById(R.id.btn_speed);
        right_control = findViewById(R.id.right_control);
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
        layout_audio = findViewById(R.id.layout_audio);
        audio_time = findViewById(R.id.audio_time);
        audio_title = findViewById(R.id.audio_title);
    }

    /**
     * 切到"听视频"外观：藏起视频画面，换成大字时间与标题，并拿一把部分唤醒锁。
     *
     * <p>部分唤醒锁只保证 CPU 不休眠，屏幕该熄就熄——这正是"听"要的效果；
     * 没有它，很多手表熄屏后解码器拿不到数据，声音几十秒就断。
     */
    @SuppressLint("WakelockTimeout")
    private void applyAudioOnly(String title) {
        if (layout_video != null) layout_video.setVisibility(View.INVISIBLE);
        if (text_volume != null) text_volume.setVisibility(View.GONE);
        if (layout_audio != null) layout_audio.setVisibility(View.VISIBLE);
        if (audio_title != null) audio_title.setText(title == null ? "" : title);
        if (audio_time != null) audio_time.setText(formatTime(startPosition) + " / --:--");

        acquirePartialWakeLock();
    }

    /** 拿一把部分唤醒锁：熄屏后 CPU 还要继续喂数据给解码器。 */
    private void acquirePartialWakeLock() {
        try {
            PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
            if (pm != null) {
                audioWakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "notpipe:playback");
                audioWakeLock.setReferenceCounted(false);
                audioWakeLock.acquire();
            }
        } catch (Throwable t) {
            Log.w(TAG, "wake lock failed: " + t.getClass().getSimpleName());
        }
    }

    private void releaseAudioOnly() {
        if (audioWakeLock != null) {
            try {
                if (audioWakeLock.isHeld()) audioWakeLock.release();
            } catch (Throwable ignored) {
            }
            audioWakeLock = null;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        // 听视频、或设置里开了"熄屏继续播放"：不进后台就停，熄屏/切走都继续放
        if (!audioOnly && !backgroundPlay && isPrepared && isPlaying) playerPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        destroyed = true;
        stopBufferWatchdog();
        cancelAllTimers();
        releaseAudioOnly();
        releasePlayers();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        hideSystemUi();
    }

    private void releasePlayers() {
        if (ijkPlayer != null) {
            try {
                ijkPlayer.stop();
                ijkPlayer.release();
            } catch (Throwable ignored) {
            }
            ijkPlayer = null;
        }
        if (sysPlayer != null) {
            try {
                sysPlayer.reset();
                sysPlayer.release();
            } catch (Throwable ignored) {
            }
            sysPlayer = null;
        }
    }

    // ------------------------------------------------------------------ 播放内核（改编自 BiliClient）

    /**
     * ijk 的选项整块照抄 BiliClient（听视频、直播、弹幕相关的那几条已删），
     * 另外补了 UA：缺 UA 时多数 CDN 直接 403，这也是"点了就报无法播放"的常见原因。
     *
     * <p>抽成方法是为了"卡住就换个内核重来"——自愈重试时要把同一套选项
     * 重新灌进新建的 {@link IjkMediaPlayer}。
     */
    private void setupIjkOptions() {
        if (ijkPlayer == null) return;
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "user_agent", HTTP_UA);
        // 代理：ffmpeg 的 http 协议自己会为 https 目标打 CONNECT 隧道
        if (proxyAddress != null && proxyAddress.length() > 0) {
            String proxyUrl = proxyAddress.startsWith("http") ? proxyAddress : "http://" + proxyAddress;
            ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "http_proxy", proxyUrl);
            Log.i(TAG, "using proxy " + proxyUrl);
        }
        if (audioOnly) {
            // 听视频：直接关掉视频轨，省掉整条解码链（BiliClient 同样这么干）
            ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "vn", 1);
            ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_frame", 48);
            ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_loop_filter", 48);
        } else {
            // 解码方式：硬件（MediaCodec）还是软件（FFmpeg）
            ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec", hardwareDecode ? 1 : 0);
            ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_CODEC, "skip_loop_filter", 48);
        }
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "opensles", audioCodec ? 1 : 0);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-auto-rotate", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "mediacodec-handle-resolution-change", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "framedrop", 4);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "start-on-prepared", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "analyzeduration", 300);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "soundtouch", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "dns_cache_clear", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "fflags", "flush_packets");
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "reconnect", 1);
        // 断流自己重连：目标是 googlevideo 这类会中途掐连接的分片服务
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "reconnect_streamed", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "reconnect_delay_max", 5);
        // 单次读超时（微秒）：默认是无限等，掐了流就永远"缓冲中"
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_FORMAT, "rw_timeout", 15000000);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "packet-buffering", 1);
        ijkPlayer.setOption(IjkMediaPlayer.OPT_CATEGORY_PLAYER, "max-buffer-size", 15 * 1024 * 1024);
    }

    private void setDisplay() {
        DisplayMetrics displayMetrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);
        screen_width = displayMetrics.widthPixels;
        screen_height = displayMetrics.heightPixels;

        root_layout.setBackgroundColor(0xFF000000);

        setupIjkOptions();

        // Texture 还是 Surface：和 BiliClient 一样给个设置项，默认按 SDK 版本自动选
        // （SDK<26 用 Texture，其余 Surface）。
        boolean useTexture;
        if (PlayerPrefs.DISPLAY_TEXTURE.equals(displayMode)) useTexture = true;
        else if (PlayerPrefs.DISPLAY_SURFACE.equals(displayMode)) useTexture = false;
        else useTexture = Build.VERSION.SDK_INT < 26;

        if (useTexture) {
            textureView = new TextureView(this);
            textureView.setSurfaceTextureListener(new TextureView.SurfaceTextureListener() {
                @Override
                public void onSurfaceTextureAvailable(SurfaceTexture surfaceTexture, int i, int i1) {
                    mSurfaceTexture = surfaceTexture;
                    if (!destroyed && ijkPlayer != null && !usingSystem) {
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
                    if (destroyed || usingSystem) return;
                    SurfaceView sv = surfaceView;
                    if (sv == null || sv != surfaceView) return;
                    if (ijkPlayer != null) {
                        ijkPlayer.setDisplay(surfaceHolder);
                        if (!isPrepared) MPPrepare(video_url);
                        else ijkPlayer.seekTo(seekbar_progress.getProgress());
                    }
                }

                @Override
                public void surfaceChanged(SurfaceHolder surfaceHolder, int i, int i1, int i2) {
                }

                @Override
                public void surfaceDestroyed(SurfaceHolder surfaceHolder) {
                    if (ijkPlayer != null && isPrepared && !destroyed && !usingSystem) {
                        ijkPlayer.setDisplay(null);
                    }
                }
            });
            if (holder.getSurface() != null && holder.getSurface().isValid()) {
                ijkPlayer.setDisplay(holder);
                MPPrepare(video_url);
            }
        }
    }

    // ------------------------------------------------------------------ 卡缓冲自愈

    /**
     * "缓冲中"如果一直不结束，说明流已经断了，但 ijk 默认会无限等下去。
     *
     * <p>看门狗每 2 秒看一眼：只要播放位置还在推进就当作误报收工；连续 8 秒不动就升级处置——
     * 先关硬解换软解，再原地重连，最后交给系统解码，全套走完还不行才报错退出。
     * 这样用户不用自己去设置里一个个试。
     */
    private void scheduleBufferWatchdog() {
        if (mainHandler == null) return;
        mainHandler.removeCallbacks(bufferWatchdog);
        mainHandler.postDelayed(bufferWatchdog, 2000L);
    }

    private void stopBufferWatchdog() {
        bufferingSince = 0L;
        if (mainHandler != null) mainHandler.removeCallbacks(bufferWatchdog);
    }

    private final Runnable bufferWatchdog = new Runnable() {
        @Override
        public void run() {
            if (destroyed || usingSystem || bufferingSince == 0L) return;
            // 位置还在走 = 只是回调不准，收工
            if (video_now > watchdogLastPos + 300) {
                watchdogLastPos = video_now;
                bufferingSince = 0L;
                return;
            }
            long stalled = SystemClock.elapsedRealtime() - bufferingSince;
            if (stalled < 8000L) {
                mainHandler.postDelayed(this, 2000L);
                return;
            }
            watchdogStage++;
            bufferingSince = SystemClock.elapsedRealtime();
            diag("stalled " + stalled + "ms, stage=" + watchdogStage
                    + " pos=" + video_now + " hw=" + hardwareDecode);
            if (watchdogStage == 1 && hardwareDecode && !audioOnly) {
                // 手表硬解经常解不了 VP9 / AV1，第一步先退软解
                setLoadingHint(getString(R.string.wp_retry_software));
                retryIjk(false);
                mainHandler.postDelayed(this, 3000L);
            } else if (watchdogStage <= 2) {
                setLoadingHint(getString(R.string.wp_retry_reconnect));
                resumeAt = video_now;
                if (ijkPlayer != null) {
                    try {
                        ijkPlayer.seekTo(video_now + 1000);
                    } catch (Throwable ignored) {
                    }
                }
                mainHandler.postDelayed(this, 3000L);
            } else if (watchdogStage == 3) {
                setLoadingHint(getString(R.string.wp_retry_system));
                stopBufferWatchdog();
                fallbackToSystem("buffering stalled");
            } else {
                stopBufferWatchdog();
                showFatalError("stream stalled");
            }
        }
    };

    private void setLoadingHint(String text) {
        runOnUiThread(() -> {
            loading_info.setVisibility(View.VISIBLE);
            loading_text0.setText(getString(R.string.wp_buffering));
            loading_text1.setText(text == null ? "" : text);
        });
    }

    /**
     * 换一个 ijk 内核重来，Surface 沿用旧的，画面不会黑一下。
     *
     * @param hardware true = MediaCodec，false = FFmpeg 软解
     */
    private void retryIjk(boolean hardware) {
        if (destroyed || usingSystem) return;
        hardwareDecode = hardware;
        resumeAt = Math.max(resumeAt, video_now);
        isPrepared = false;
        isPlaying = false;
        if (ijkPlayer != null) {
            try {
                ijkPlayer.setDisplay(null);
            } catch (Throwable ignored) {
            }
            try {
                ijkPlayer.setSurface(null);
            } catch (Throwable ignored) {
            }
            try {
                ijkPlayer.stop();
            } catch (Throwable ignored) {
            }
            try {
                ijkPlayer.release();
            } catch (Throwable ignored) {
            }
            ijkPlayer = null;
        }
        ijkPlayer = new IjkMediaPlayer();
        setupIjkOptions();
        try {
            if (surfaceView != null) {
                ijkPlayer.setDisplay(surfaceView.getHolder());
            } else if (textureView != null && mSurfaceTexture != null) {
                ijkPlayer.setSurface(new Surface(mSurfaceTexture));
            }
        } catch (Throwable t) {
            diag("retry attach failed " + t.getClass().getSimpleName());
        }
        MPPrepare(video_url);
    }

    // ------------------------------------------------------------------ 诊断

    /**
     * 把播放关键事件写到 {@code files/player_diag.txt}（私有目录 + Android/data 各一份）。
     *
     * <p>手表上没有 logcat 可用，卡住/闪退之后用户把这个文件取出来就能定位，
     * 和主工程的崩溃日志走同一条路（系统「打开文件」→ notPipeWatch 数据目录 → files）。
     * 地址里的签名参数一律打码。
     */
    private void diag(String line) {
        Log.i(TAG, line);
        String text = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date())
                + "  " + line + "\n";
        try {
            byte[] bytes = text.getBytes("UTF-8");
            File f = new File(getFilesDir(), DIAG_FILE);
            if (f.length() > 64 * 1024) f.delete();
            FileOutputStream out = new FileOutputStream(f, true);
            try {
                out.write(bytes);
            } finally {
                out.close();
            }
            File extDir = getExternalFilesDir(null);
            if (extDir != null) {
                File ef = new File(extDir, DIAG_FILE);
                if (ef.length() > 64 * 1024) ef.delete();
                FileOutputStream out2 = new FileOutputStream(ef, true);
                try {
                    out2.write(bytes);
                } finally {
                    out2.close();
                }
            }
        } catch (Throwable ignored) {
        }
    }

    /** 只有目标域名是 B 站时才带 Referer，别的站点带上反而可能 403。 */
    private Map<String, String> httpHeaders() {
        Map<String, String> headers = new HashMap<String, String>();
        String host = "";
        try {
            host = Uri.parse(video_url).getHost();
        } catch (Throwable ignored) {
        }
        if (host != null && host.contains("bili")) {
            headers.put("Referer", "https://www.bilibili.com/");
        }
        headers.put("User-Agent", HTTP_UA);
        return headers;
    }

    private void MPPrepare(final String nowurl) {
        if (ijkPlayer == null || destroyed || usingSystem) return;
        ijkPlayer.setOnPreparedListener(this);
        runOnUiThread(() -> loading_text0.setText(getString(R.string.wp_loading_video)));

        try {
            if (nowurl.contains("http")) {
                ijkPlayer.setDataSource(nowurl, httpHeaders());
            } else {
                ijkPlayer.setDataSource(nowurl);
            }
        } catch (IOException e) {
            Log.e(TAG, "setDataSource failed: " + e);
            // 连数据源都设不进去，直接走系统解码，别让用户干等
            fallbackToSystem("setDataSource: " + e.getClass().getSimpleName());
            return;
        }

        ijkPlayer.setOnCompletionListener(iMediaPlayer -> onPlaybackCompleted());
        ijkPlayer.setOnErrorListener((iMediaPlayer, what, extra) -> {
            Log.e(TAG, "ijk error what=" + what + " extra=" + extra);
            onPlaybackError(what, extra);
            return true;
        });

        ijkPlayer.setOnBufferingUpdateListener((mp, percent) ->
                seekbar_progress.setSecondaryProgress(percent * video_all / 100));

        ijkPlayer.setOnInfoListener((mp, what, extra) -> {
            if (what == IMediaPlayer.MEDIA_INFO_BUFFERING_START) {
                diag("buffering start @" + video_now + "ms");
                bufferingSince = SystemClock.elapsedRealtime();
                runOnUiThread(() -> {
                    loading_info.setVisibility(View.VISIBLE);
                    loading_text0.setText(getString(R.string.wp_buffering));
                    loading_text1.setText("");
                });
                scheduleBufferWatchdog();
            } else if (what == IMediaPlayer.MEDIA_INFO_BUFFERING_END) {
                diag("buffering end @" + video_now + "ms");
                bufferingSince = 0L;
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
        if (destroyed || usingSystem) {
            if (ijkPlayer != null) ijkPlayer.release();
            return;
        }
        isPrepared = true;
        video_all = (int) ijkPlayer.getDuration();
        changeVideoSize();
        bindUI();
        diag("prepared duration=" + video_all + "ms");
        if (resumeAt > 0) {
            // 换内核自愈过：回到卡住的位置继续，而不是从头放
            ijkPlayer.seekTo(resumeAt);
            resumeAt = 0;
        } else if (startPosition > 5000) {
            ijkPlayer.seekTo(startPosition);
            Toast.makeText(this, R.string.wp_resume_from_last, Toast.LENGTH_SHORT).show();
        }
        startPosition = 0;
        loading_info.setVisibility(View.GONE);
        isPlaying = true;
        button_video.setImageDrawable(PlayerIcons.create(PlayerIcons.PAUSE, 0xFFFFFFFF));
        progressChange();
        ijkPlayer.start();
    }

    // ------------------------------------------------------------------ 系统解码兜底

    /**
     * ijk 解不开时切到 framework 的 MediaPlayer。
     *
     * <p>触发场景：ijk 这套原生库没编 TLS、服务端 403、或者容器/编码不被 ffmpeg 支持。
     * 系统解码能放的格式反而更多（HLS、mp4），所以兜底之后通常就正常了。
     */
    private void fallbackToSystem(String reason) {
        if (usingSystem || destroyed || triedFallback) {
            showFatalError(reason);
            return;
        }
        triedFallback = true;
        usingSystem = true;
        Log.w(TAG, "fallback to system MediaPlayer, reason=" + reason);

        cancelAllTimers();
        video_now = Math.max(video_now, startPosition > 5000 ? startPosition : 0);
        pendingSeek = video_now;

        if (ijkPlayer != null) {
            try {
                ijkPlayer.stop();
            } catch (Throwable ignored) {
            }
            try {
                ijkPlayer.release();
            } catch (Throwable ignored) {
            }
            ijkPlayer = null;
        }
        if (textureView != null) {
            layout_video.removeView(textureView);
            textureView = null;
            mSurfaceTexture = null;
        }
        if (surfaceView != null) {
            layout_video.removeView(surfaceView);
            surfaceView = null;
        }

        isPrepared = false;
        isPlaying = false;

        SurfaceView sv = new SurfaceView(this);
        surfaceView = sv;
        layout_video.addView(sv, new RelativeLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        sv.getHolder().addCallback(new SurfaceHolder.Callback() {
            @Override
            public void surfaceCreated(SurfaceHolder holder) {
                attachSysPlayer(holder);
            }

            @Override
            public void surfaceChanged(SurfaceHolder holder, int i, int i1, int i2) {
                attachSysPlayer(holder);
            }

            @Override
            public void surfaceDestroyed(SurfaceHolder holder) {
                if (sysPlayer != null) {
                    try {
                        sysPlayer.setDisplay(null);
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
        if (sv.getHolder().getSurface() != null && sv.getHolder().getSurface().isValid()) {
            attachSysPlayer(sv.getHolder());
        }
    }

    @SuppressLint("SetTextI18n")
    private void attachSysPlayer(SurfaceHolder holder) {
        if (destroyed || sysPlayer != null) {
            if (sysPlayer != null && holder != null) {
                try {
                    sysPlayer.setDisplay(holder);
                } catch (Throwable ignored) {
                }
            }
            return;
        }
        runOnUiThread(() -> {
            loading_info.setVisibility(View.VISIBLE);
            loading_text0.setText(getString(R.string.wp_loading_video));
            loading_text1.setText(getString(R.string.wp_sys_decoder));
        });

        MediaPlayer mp = new MediaPlayer();
        sysPlayer = mp;
        mp.setAudioStreamType(AudioManager.STREAM_MUSIC);
        if (holder != null) mp.setDisplay(holder);

        try {
            if (video_url.startsWith("http")) {
                mp.setDataSource(this, Uri.parse(video_url), httpHeaders());
            } else if (video_url.startsWith("content://")) {
                mp.setDataSource(this, Uri.parse(video_url));
            } else {
                mp.setDataSource(video_url);
            }
        } catch (Throwable t) {
            Log.e(TAG, "sys setDataSource failed: " + t);
            showFatalError("sys setDataSource");
            return;
        }

        mp.setOnPreparedListener(player -> {
            if (destroyed) return;
            isPrepared = true;
            video_all = player.getDuration() > 0 ? player.getDuration() : 0;
            changeVideoSize();
            bindUI();
            if (pendingSeek > 3000) {
                player.seekTo(pendingSeek);
            }
            player.start();
            isPlaying = true;
            loading_info.setVisibility(View.GONE);
            button_video.setImageDrawable(PlayerIcons.create(PlayerIcons.PAUSE, 0xFFFFFFFF));
            progressChange();
        });

        mp.setOnCompletionListener(player -> onPlaybackCompleted());

        mp.setOnErrorListener((player, what, extra) -> {
            Log.e(TAG, "sys error what=" + what + " extra=" + extra);
            showFatalError("sys " + what + "/" + extra);
            return true;
        });

        mp.setOnVideoSizeChangedListener((player, w, h) -> changeVideoSize());

        mp.setOnBufferingUpdateListener((player, percent) -> {
            if (video_all > 0) seekbar_progress.setSecondaryProgress(percent * video_all / 100);
        });

        mp.prepareAsync();
    }

    private void onPlaybackError(int what, int extra) {
        if (!triedFallback) {
            fallbackToSystem("ijk " + what + "/" + extra);
        } else {
            showFatalError("ijk " + what + "/" + extra);
        }
    }

    private void showFatalError(String reason) {
        Log.e(TAG, "give up: " + reason);
        String code = reason == null ? "" : reason;
        runOnUiThread(() -> Toast.makeText(PlayerActivity.this,
                getString(R.string.wp_error) + " (" + code + ")", Toast.LENGTH_LONG).show());
        finishWithPosition(0);
    }

    private void onPlaybackCompleted() {
        if (destroyed) return;
        if (loop_enabled) {
            seekToPosition(0);
            playerResume();
            return;
        }
        isPlaying = false;
        finishWithPosition(durationMs() > 0 ? durationMs() : video_all);
    }

    // ------------------------------------------------------------------ 两条内核的统一入口

    private int positionMs() {
        if (usingSystem) {
            if (sysPlayer == null) return video_now;
            try {
                return sysPlayer.getCurrentPosition();
            } catch (Throwable t) {
                return video_now;
            }
        }
        return ijkPlayer == null ? video_now : (int) ijkPlayer.getCurrentPosition();
    }

    private int durationMs() {
        if (usingSystem) {
            if (sysPlayer == null) return video_all;
            try {
                return sysPlayer.getDuration();
            } catch (Throwable t) {
                return video_all;
            }
        }
        return ijkPlayer == null ? video_all : (int) ijkPlayer.getDuration();
    }

    private void doSeek(int ms) {
        if (usingSystem) {
            if (sysPlayer != null) {
                try {
                    sysPlayer.seekTo(ms);
                } catch (Throwable ignored) {
                }
            }
        } else if (ijkPlayer != null) {
            ijkPlayer.seekTo(ms);
        }
    }

    private void doStart() {
        if (usingSystem) {
            if (sysPlayer != null) {
                try {
                    sysPlayer.start();
                } catch (Throwable ignored) {
                }
            }
        } else if (ijkPlayer != null) {
            ijkPlayer.start();
        }
    }

    private void doPause() {
        if (usingSystem) {
            if (sysPlayer != null) {
                try {
                    sysPlayer.pause();
                } catch (Throwable ignored) {
                }
            }
        } else if (ijkPlayer != null) {
            ijkPlayer.pause();
        }
    }

    private void doSpeed(float speed) {
        if (usingSystem) {
            if (!SpeedCompat.apply(sysPlayer, speed)) {
                Toast.makeText(this, R.string.wp_speed_unsupported, Toast.LENGTH_SHORT).show();
            }
        } else if (ijkPlayer != null) {
            ijkPlayer.setSpeed(speed);
        }
    }

    private int videoWidth() {
        if (usingSystem) return sysPlayer == null ? 0 : sysPlayer.getVideoWidth();
        return ijkPlayer == null ? 0 : ijkPlayer.getVideoWidth();
    }

    private int videoHeight() {
        if (usingSystem) return sysPlayer == null ? 0 : sysPlayer.getVideoHeight();
        return ijkPlayer == null ? 0 : ijkPlayer.getVideoHeight();
    }

    // ------------------------------------------------------------------ 控制层

    /** 进度条与倍速面板只绑一次，ijk / 系统解码共用。 */
    private void bindUI() {
        if (uiBound) {
            seekbar_progress.setMax(Math.max(video_all, 1));
            return;
        }
        uiBound = true;

        seekbar_progress.setMax(Math.max(video_all, 1));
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
                doSeek(seekBar.getProgress());
                autohideReset();
            }
        });

        seekbar_speed.setProgress(speed_index);
        seekbar_speed.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                speed_index = progress;
                doSpeed(speed_values[progress]);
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

        // ---- 哔哩终端那套控制按钮，YouTube 侧用得上的一列
        if (btn_back != null) {
            btn_back.setImageDrawable(PlayerIcons.create(PlayerIcons.BACK, 0xFFFFFFFF));
            btn_back.setOnClickListener(view -> {
                libHaptic();
                finishWithPosition(video_now);
            });
        }
        if (button_sound_cut != null) {
            button_sound_cut.setImageDrawable(PlayerIcons.create(PlayerIcons.VOL_DOWN, 0xFFFFFFFF));
            button_sound_cut.setOnClickListener(view -> changeVolume(false));
        }
        if (button_sound_add != null) {
            button_sound_add.setImageDrawable(PlayerIcons.create(PlayerIcons.VOL_UP, 0xFFFFFFFF));
            button_sound_add.setOnClickListener(view -> changeVolume(true));
        }
        if (btn_audio_only != null) {
            btn_audio_only.setOnClickListener(view -> {
                libHaptic();
                toggleAudioOnly();
            });
        }
        if (btn_rotate != null) {
            btn_rotate.setImageDrawable(PlayerIcons.create(PlayerIcons.ROTATE, 0xFFFFFFFF));
            btn_rotate.setOnClickListener(view -> {
                libHaptic();
                softwareRotate();
            });
        }
        if (btn_loop != null) {
            btn_loop.setOnClickListener(view -> {
                libHaptic();
                loop_enabled = !loop_enabled;
                updateLoopLabel();
                syncIconTint();
                autohideReset();
            });
        }
        if (btn_speed != null) {
            btn_speed.setImageDrawable(PlayerIcons.create(PlayerIcons.SPEED, 0xFFFFFFFF));
            btn_speed.setOnClickListener(view -> layout_speed.setVisibility(View.VISIBLE));
        }
        syncIconTint();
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
        if (!isPrepared) return;
        int width = videoWidth();
        int height = videoHeight();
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
        if (video_width <= 0 || video_height <= 0) return;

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
                if (!isPrepared || !isPlaying || isSeeking || destroyed) return;
                video_now = positionMs();
                if (video_now_last != video_now) {
                    video_now_last = video_now;
                    runOnUiThread(() -> {
                        int max = Math.max(video_all, 1);
                        if (video_now <= max) seekbar_progress.setProgress(video_now);
                        text_progress.setText(formatTime(video_now) + " / " + formatTime(video_all));
                        if (audioOnly && audio_time != null) {
                            audio_time.setText(formatTime(video_now) + " / " + formatTime(video_all));
                        }
                    });
                }
            }
        }, 0, 250);
    }

    private void initUI() {
        DisplayMetrics displayMetrics = new DisplayMetrics();
        getWindowManager().getDefaultDisplay().getMetrics(displayMetrics);
        screen_width = displayMetrics.widthPixels;
        screen_height = displayMetrics.heightPixels;

        // 圆屏留白：优先用 UI 库的规矩（圆屏左右 24dp / 方屏 12dp），宿主没带库时退回老算法
        boolean libPadded = applyLibRoundPadding();
        if (!libPadded && isRoundScreen()) {
            int padding = (int) (screen_width * 0.03);
            bottom_buttons.setPadding(padding * 2, 0, padding * 2, padding);
            layout_top.setPadding(padding * 6, padding, padding * 6, 0);
        }
        // 顶栏与底部控制条套上 UI 库的胶囊底，和主界面观感一致
        applyLibPill(layout_top);
        applyLibPill(bottom_buttons);
        applyLibPill(layout_audio);

        layout_top.setOnClickListener(view -> finishWithPosition(video_now));
        button_video.setImageDrawable(PlayerIcons.create(PlayerIcons.PLAY, 0xFFFFFFFF));

        showcon();
        hidecon.run();
    }

    /** 调 UI 库的圆屏留白；宿主没带 wear-uikit 时返回 false。 */
    private boolean applyLibRoundPadding() {
        try {
            org.uikit.UikitUi.applyRoundPadding(this, getWindow().getDecorView().getRootView());
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 把控件底换成 UI 库的胶囊底（深色半透明圆角），失败就保留原样式。 */
    private void applyLibPill(View view) {
        if (view == null) return;
        try {
            view.setBackground(org.uikit.UikitUi.getPillBackground(this));
        } catch (Throwable ignored) {
            // 宿主没带 UI 库：保持布局里写死的底
        }
    }

    private void libHaptic() {
        try {
            org.uikit.WearHardwareUtils.vibrate(this, org.uikit.WearHardwareUtils.HAPTIC_LIGHT);
        } catch (Throwable ignored) {
        }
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

            // 设置里关了"视频可缩放"就不把事件交给缩放识别器
            if (scaleEnabled) scaleGestureDetector.onTouchEvent(event);
            boolean gesture_scaling = scaleGestureListener.scaling;
            if (!gesture_scaled && gesture_scaling) gesture_scaled = true;

            switch (action) {
                case MotionEvent.ACTION_MOVE:
                    if (singleTouch) {
                        if (gesture_scaling) {
                            videoMoveBy(0, 0); // 防止单指缩放出框
                        } else if (!gesture_scaled && scaleEnabled && doubleMoveEnabled) {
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
                    if (doubleTouch && scaleEnabled && doubleMoveEnabled) {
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
                        doSpeed(speed_values[speed_index]);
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
            if (!longClickSpeed) return false;
            if (isPlaying) {
                if (!onLongClick && !gesture_click_disabled) {
                    hidecon.run();
                    doSpeed(3.0F);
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
        if (right_control != null) right_control.setVisibility(View.VISIBLE);
        seekbar_progress.setVisibility(View.VISIBLE);
        seekbar_progress.setEnabled(false);
        seekbar_progress.postDelayed(progressbarEnable, 200);
        autohideReset();
    }

    private final Runnable progressbarEnable = () -> seekbar_progress.setEnabled(true);

    private final Runnable hidecon = () -> {
        layout_top.setVisibility(View.GONE);
        bottom_control.setVisibility(View.GONE);
        if (right_control != null) right_control.setVisibility(View.GONE);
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
            if (video_all > 0 && video_now >= video_all - 250) {
                doSeek(0);
            }
            playerResume();
        }
        autohideReset();
    }

    private void playerPause() {
        isPlaying = false;
        if (isPrepared) doPause();
        if (button_video != null) {
            button_video.setImageDrawable(PlayerIcons.create(PlayerIcons.PLAY, 0xFFFFFFFF));
        }
    }

    private void playerResume() {
        isPlaying = true;
        if (isPrepared) doStart();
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
            if (rotary && isPrepared) {
                float axis = event.getAxisValue(MotionEvent.AXIS_SCROLL);
                if (axis != 0f) {
                    libHaptic();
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
        doSeek((int) position);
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

    // ------------------------------------------------------------------ 右侧按钮列

    /** 听视频 / 循环这两个开关按状态着色：开着是蓝的，和哔哩终端的选中态一致。 */
    private void syncIconTint() {
        int on = 0xFF3D9BFF;
        int off = 0xFFFFFFFF;
        if (btn_audio_only != null) {
            btn_audio_only.setImageDrawable(
                    PlayerIcons.create(PlayerIcons.AUDIO, audioOnly ? on : off));
        }
        if (btn_loop != null) {
            btn_loop.setImageDrawable(
                    PlayerIcons.create(PlayerIcons.LOOP, loop_enabled ? on : off));
        }
    }

    /**
     * 听视频 / 看视频 之间来回切（哔哩终端的 audio_only_btn 行为）。
     *
     * <p>切到听视频：画面收起来、换大字时间面板、拿部分唤醒锁、放开"保持亮屏"。
     * 切回看视频：恢复画面、释放锁、重新适配尺寸。
     */
    private void toggleAudioOnly() {
        audioOnly = !audioOnly;
        if (audioOnly) {
            applyAudioOnly(text_title == null ? "" : text_title.getText().toString());
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            if (audio_time != null) {
                audio_time.setText(formatTime(video_now) + " / " + formatTime(video_all));
            }
        } else {
            if (layout_video != null) layout_video.setVisibility(View.VISIBLE);
            if (layout_audio != null) layout_audio.setVisibility(View.GONE);
            releaseAudioOnly();
            if (!backgroundPlay) {
                getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            }
            changeVideoSize();
        }
        syncIconTint();
        autohideReset();
    }

    /** 画面转 90°：与哔哩终端的 softwareRotate 同一套做法（转整块布局再重算画面尺寸）。 */
    private void softwareRotate() {
        if (root_layout == null) return;
        boolean landscape = root_layout.getRotation() == 0f;
        int w = screen_width;
        int h = screen_height;
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                landscape ? h : w, landscape ? w : h);
        root_layout.setLayoutParams(params);
        root_layout.setPivotX(0);
        root_layout.setPivotY(0);
        root_layout.setX(landscape ? h : 0);
        root_layout.setRotation(landscape ? 90f : 0f);
        changeVideoSize();
        autohideReset();
    }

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

    /** 日志里只留 scheme + host，别把签名参数打出去。 */
    private static String mask(String url) {
        try {
            Uri u = Uri.parse(url);
            String host = u.getHost();
            return u.getScheme() + "://" + (host == null ? "?" : host) + "/…（" + url.length() + " 字符）";
        } catch (Throwable t) {
            return "?";
        }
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
