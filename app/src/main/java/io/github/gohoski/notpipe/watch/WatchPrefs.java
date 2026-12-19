package io.github.gohoski.notpipe.watch;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 手表设置的统一读写入口。
 *
 * <p>全部设置落在同一个偏好文件里，键名与取值语义：
 * <ul>
 *     <li>{@code density}：应用内 DPI，-1 表示跟随系统；</li>
 *     <li>{@code padding_x_percent} / {@code padding_y_percent}：页面四周留白百分比；</li>
 *     <li>{@code crown_step}：表冠一格滚动多少倍行高，0 表示关闭表冠；</li>
 *     <li>{@code round_screen}：圆屏适配开关；</li>
 *     <li>{@code language}：界面语言标签，空表示跟随系统。</li>
 * </ul>
 *
 * <p>为什么不直接用 Context.getSharedPreferences：页面会在 {@code attachBaseContext}
 * 阶段就需要密度设置，那时 Activity 还没完全可用，因此把实例提前放在这里，
 * 由 Application 启动时注入。
 */
public final class WatchPrefs {

    /** 偏好文件名。 */
    public static final String FILE_NAME = "notpipe_watch";

    public static final String KEY_DENSITY = "density";
    public static final String KEY_PADDING_X = "padding_x_percent";
    public static final String KEY_PADDING_Y = "padding_y_percent";
    public static final String KEY_CROWN_STEP = "crown_step";
    public static final String KEY_ROUND = "round_screen";
    /** 界面语言标签，空串表示跟随系统。 */
    public static final String KEY_LANGUAGE = "language";

    /** 由 Application 启动时注入；未注入时所有读取返回默认值。 */
    private static SharedPreferences store;

    private WatchPrefs() {
    }

    /** Application 里调用一次。 */
    public static void bind(Context context) {
        store = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE);
    }

    public static boolean ready() {
        return store != null;
    }

    public static int getInt(String key, int fallback) {
        return store == null ? fallback : store.getInt(key, fallback);
    }

    public static void setInt(String key, int value) {
        if (store != null) store.edit().putInt(key, value).apply();
    }

    public static float getFloat(String key, float fallback) {
        return store == null ? fallback : store.getFloat(key, fallback);
    }

    public static void setFloat(String key, float value) {
        if (store != null) store.edit().putFloat(key, value).apply();
    }

    public static boolean getBool(String key, boolean fallback) {
        return store == null ? fallback : store.getBoolean(key, fallback);
    }

    public static void setBool(String key, boolean value) {
        if (store != null) store.edit().putBoolean(key, value).apply();
    }

    public static String getString(String key, String fallback) {
        return store == null ? fallback : store.getString(key, fallback);
    }

    public static void setString(String key, String value) {
        if (store != null) store.edit().putString(key, value).apply();
    }

    /** 当前是否启用圆屏适配。 */
    public static boolean isRoundScreen() {
        return getBool(KEY_ROUND, false);
    }

    /** 当前表冠倍率，0 表示关闭。 */
    public static float crownStep() {
        return getFloat(KEY_CROWN_STEP, 3f);
    }
}
