package io.github.gohoski.watchplayer;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 播放器的偏好项（键名沿用哔哩终端 {@code player_*} 那一套，方便和上游对照）。
 *
 * <p>这些开关由宿主 App 的设置页写入、由 {@link PlayerActivity} 读取；播放器自身不提供设置界面，
 * 这样同一个库既能被 notPipeWatch 用，也能被别的表盘项目直接接入。
 *
 * <p>对应的上游项（BiliClient → 设置 → 播放器）：
 * <ul>
 *   <li>{@code player_codec} 解码方式（硬件 / 软件）</li>
 *   <li>{@code player_audio} 音频输出（OpenSL ES 硬解）</li>
 *   <li>{@code player_display} 显示方式（Texture / Surface）</li>
 *   <li>{@code player_longclick} 长按倍速</li>
 *   <li>{@code player_scale} 视频可缩放</li>
 *   <li>{@code player_doublemove} 缩放时可移动</li>
 *   <li>{@code player_loop} 洗脑循环</li>
 *   <li>{@code player_background} 熄屏 / 后台继续播放</li>
 *   <li>{@code player_audio_only} 听视频模式</li>
 * </ul>
 * 弹幕、字幕、分P、清晰度按钮这些上游项手表版没有对应控件，未移植。
 */
public final class PlayerPrefs {

    /** 偏好文件名。 */
    public static final String PREFS = "watchplayer";

    public static final String KEY_CODEC = "player_codec";
    public static final String KEY_AUDIO_CODEC = "player_audio";
    public static final String KEY_DISPLAY = "player_display";
    public static final String KEY_LONG_CLICK = "player_longclick";
    public static final String KEY_SCALE = "player_scale";
    public static final String KEY_DOUBLE_MOVE = "player_doublemove";
    public static final String KEY_LOOP = "player_loop";
    public static final String KEY_BACKGROUND = "player_background";
    public static final String KEY_AUDIO_ONLY = "player_audio_only";

    /** 显示方式取值。 */
    public static final String DISPLAY_AUTO = "auto";
    public static final String DISPLAY_TEXTURE = "texture";
    public static final String DISPLAY_SURFACE = "surface";

    private PlayerPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- 解码

    /** 视频用 MediaCodec 硬解（关掉则走 FFmpeg 软解）。默认开。 */
    public static boolean isHardwareDecode(Context context) {
        return prefs(context).getBoolean(KEY_CODEC, true);
    }

    public static void setHardwareDecode(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_CODEC, value).apply();
    }

    /** 音频走 OpenSL ES。默认关（多数手表上更稳）。 */
    public static boolean isAudioCodecEnabled(Context context) {
        return prefs(context).getBoolean(KEY_AUDIO_CODEC, false);
    }

    public static void setAudioCodecEnabled(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_AUDIO_CODEC, value).apply();
    }

    // ---------------------------------------------------------------- 显示

    /** {@link #DISPLAY_AUTO} / {@link #DISPLAY_TEXTURE} / {@link #DISPLAY_SURFACE}。 */
    public static String getDisplayMode(Context context) {
        String mode = prefs(context).getString(KEY_DISPLAY, DISPLAY_AUTO);
        if (DISPLAY_TEXTURE.equals(mode) || DISPLAY_SURFACE.equals(mode)) return mode;
        return DISPLAY_AUTO;
    }

    public static void setDisplayMode(Context context, String mode) {
        if (!DISPLAY_TEXTURE.equals(mode) && !DISPLAY_SURFACE.equals(mode)) mode = DISPLAY_AUTO;
        prefs(context).edit().putString(KEY_DISPLAY, mode).apply();
    }

    // ---------------------------------------------------------------- 手势

    /** 长按临时 3× 加速。默认开。 */
    public static boolean isLongClickSpeed(Context context) {
        return prefs(context).getBoolean(KEY_LONG_CLICK, true);
    }

    public static void setLongClickSpeed(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_LONG_CLICK, value).apply();
    }

    /** 双指缩放画面。默认开。 */
    public static boolean isScaleEnabled(Context context) {
        return prefs(context).getBoolean(KEY_SCALE, true);
    }

    public static void setScaleEnabled(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_SCALE, value).apply();
    }

    /** 缩放后可以拖动画面。默认开。 */
    public static boolean isDoubleMoveEnabled(Context context) {
        return prefs(context).getBoolean(KEY_DOUBLE_MOVE, true);
    }

    public static void setDoubleMoveEnabled(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_DOUBLE_MOVE, value).apply();
    }

    // ---------------------------------------------------------------- 播放

    /** 循环播放（单曲循环同一路地址）。默认关。 */
    public static boolean isLoopEnabled(Context context) {
        return prefs(context).getBoolean(KEY_LOOP, false);
    }

    public static void setLoopEnabled(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_LOOP, value).apply();
    }

    /**
     * 熄屏 / 切到后台后继续出声。默认关。
     *
     * <p>和"听视频"的区别：这个只管生命周期，画面照旧；听视频还会把画面换成音频面板并跳过视频解码。
     */
    public static boolean isBackgroundPlay(Context context) {
        return prefs(context).getBoolean(KEY_BACKGROUND, false);
    }

    public static void setBackgroundPlay(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_BACKGROUND, value).apply();
    }

    /** 默认按听视频模式打开。默认关。 */
    public static boolean isAudioOnlyDefault(Context context) {
        return prefs(context).getBoolean(KEY_AUDIO_ONLY, false);
    }

    public static void setAudioOnlyDefault(Context context, boolean value) {
        prefs(context).edit().putBoolean(KEY_AUDIO_ONLY, value).apply();
    }
}
