package io.github.gohoski.notpipe.watch;

import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.os.LocaleListCompat;

import java.util.Locale;

import io.github.gohoski.notpipe.R;

/**
 * 界面语言：跟随系统，或由用户在设置里锁定某一门语言。
 *
 * <p>实现上走 {@link AppCompatDelegate#setApplicationLocales}：API 33+ 是系统级
 * per-app language，老系统由 appcompat 自己做等价的重建与资源切换，因此从
 * API 14 到最新版本都能用，不必给每个 Activity 手写 attachBaseContext 包 Loceale。
 *
 * <p>要注意的是：老系统的语言选择不会被系统记住，所以这里自己存一份到
 * {@link WatchPrefs}，Application 启动时再套回去。
 */
public final class WatchLocale {

    /** 跟随系统。 */
    public static final String AUTO = "";

    /** 可选语言的 BCP-47 标签，顺序与设置页下拉框一致。 */
    public static final String[] TAGS = {AUTO, "zh-CN", "zh-TW", "en", "es", "ru"};

    /** 下拉框里显示的名字，统一用该语言自己的写法。 */
    public static final int[] LABELS = {
            R.string.lang_auto,
            R.string.lang_zh_cn,
            R.string.lang_zh_tw,
            R.string.lang_en,
            R.string.lang_es,
            R.string.lang_ru
    };

    private WatchLocale() {
    }

    /** 当前设置的语言标签，空串表示跟随系统。 */
    public static String current() {
        String tag = WatchPrefs.getString(WatchPrefs.KEY_LANGUAGE, AUTO);
        return tag == null ? AUTO : tag;
    }

    /** 当前设置在下拉框里的下标。 */
    public static int currentIndex() {
        String cur = current();
        for (int i = 0; i < TAGS.length; i++) {
            if (TAGS[i].equals(cur)) return i;
        }
        return 0;
    }

    public static boolean isAuto() {
        return current().isEmpty();
    }

    /** 系统当前语言，仅用于"跟随系统"时给设置页做提示。 */
    public static String systemTag() {
        Locale locale = Locale.getDefault();
        if (locale == null) return "en";
        String language = locale.getLanguage();
        if (language == null || language.isEmpty()) return "en";
        String country = locale.getCountry();
        return country == null || country.isEmpty() ? language : language + "-" + country;
    }

    /** Application 启动时调用：把上次存的设置套回去。 */
    public static void applyStored() {
        apply(current());
    }

    /** 用户在设置里选了某一门语言：存下来并立即生效（页面会自动重建）。 */
    public static void select(String tag) {
        WatchPrefs.setString(WatchPrefs.KEY_LANGUAGE, tag == null ? AUTO : tag);
        apply(tag);
    }

    private static void apply(String tag) {
        LocaleListCompat locales = (tag == null || tag.isEmpty())
                ? LocaleListCompat.getEmptyLocaleList()
                : LocaleListCompat.forLanguageTags(tag);
        try {
            AppCompatDelegate.setApplicationLocales(locales);
        } catch (Throwable ignored) {
            // 极少数 ROM 上 appcompat 的 per-app 语言通道不可用，
            // 此时界面维持系统语言，不影响其它功能。
        }
    }
}
