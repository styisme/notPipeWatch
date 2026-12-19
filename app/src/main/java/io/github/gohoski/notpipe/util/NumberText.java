package io.github.gohoski.notpipe.util;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.os.LocaleList;

import java.text.NumberFormat;
import java.util.Locale;

import io.github.gohoski.notpipe.R;

/**
 * 数字显示的统一出口：同一份数值，按当前界面语言换成当地习惯的写法。
 *
 * <ul>
 *     <li><b>中文</b>：10000 起用「万 / 亿」，例如 {@code 14999 -> 1.5万}、{@code 123456789 -> 1.2亿}；</li>
 *     <li><b>其它语言</b>：沿用 K / M / B 后缀（俄语是 тыс. / млн / млрд）。</li>
 * </ul>
 *
 * <p>语言取的是当前资源的 Configuration，而不是 {@link Locale#getDefault()}——
 * 应用内手动切过语言之后，系统默认语言并不会跟着变，只有资源里的 locale 是对的。
 */
public final class NumberText {

    private NumberText() {
    }

    /** 紧凑写法：列表、按钮、统计行统一用它。 */
    public static String compact(Context context, long number) {
        if (context == null) return String.valueOf(number);
        return compact(context, number, localeOf(context));
    }

    public static String compact(Context context, long number, Locale locale) {
        if (isChinese(locale)) {
            return NumberTextCore.chinese(number, isTraditional(locale));
        }
        Resources res = context.getResources();
        long abs = Math.abs(number);
        if (abs < 1000L) return String.valueOf(number);

        long divisor;
        int suffixResId;
        if (abs >= 1000000000L) {
            divisor = 1000000000L;
            suffixResId = R.string.billions_suffix;
        } else if (abs >= 1000000L) {
            divisor = 1000000L;
            suffixResId = R.string.millions_suffix;
        } else {
            divisor = 1000L;
            suffixResId = R.string.thousands_suffix;
        }

        StringBuilder sb = new StringBuilder();
        if (number < 0) sb.append('-');
        long whole = abs / divisor;
        sb.append(whole);
        if (whole < 10) {
            // 与改动前保持一致：整数位不足两位时补最多两位小数（1.29K）
            int frac = (int) (abs / (divisor / 100) % 100);
            if (frac > 0) {
                sb.append(res.getString(R.string.decimal_separator)).append(frac / 10);
                if (frac % 10 != 0) sb.append(frac % 10);
            }
        }
        return sb.append(res.getString(suffixResId)).toString();
    }

    /** 完整写法：带千分位的原值，用于详情弹窗这类需要精确数字的地方。 */
    public static String full(Context context, long number) {
        Locale locale = context == null ? Locale.getDefault() : localeOf(context);
        return NumberFormat.getIntegerInstance(locale).format(number);
    }

    /** 解析外部文本里的计数（1.4万 / 12K / 1,234），认不出返回 fallback。 */
    public static long parse(String text, long fallback) {
        return NumberTextCore.parse(text, fallback);
    }

    public static Locale localeOf(Context context) {
        Resources res = context.getResources();
        Configuration conf = res.getConfiguration();
        if (Build.VERSION.SDK_INT >= 24) {
            LocaleList list = conf.getLocales();
            if (list != null && !list.isEmpty()) return trim(list.get(0));
        }
        Locale locale = conf.locale;
        return trim(locale != null ? locale : Locale.getDefault());
    }

    public static boolean isChinese(Locale locale) {
        return locale != null && "zh".equals(locale.getLanguage());
    }

    /** 繁体：TW / HK / MO，或显式 Hant（Locale#getScript 要 API 21）。 */
    public static boolean isTraditional(Locale locale) {
        if (locale == null) return false;
        if (Build.VERSION.SDK_INT >= 21) {
            String script = locale.getScript();
            if (script != null && script.length() > 0) return "Hant".equalsIgnoreCase(script);
        }
        String country = locale.getCountry();
        return "TW".equalsIgnoreCase(country) || "HK".equalsIgnoreCase(country) || "MO".equalsIgnoreCase(country);
    }

    /** 归一化 locale：把文字（Hant/Hans）与地区分开，避免不同 ROM 拼出来的怪组合。 */
    private static Locale trim(Locale locale) {
        if (locale == null) return Locale.getDefault();
        String language = locale.getLanguage() == null ? "" : locale.getLanguage();
        String script = Build.VERSION.SDK_INT >= 21 && locale.getScript() != null
                ? locale.getScript() : "";
        String country = locale.getCountry() == null ? "" : locale.getCountry();
        // Locale.Builder / getScript 都要 API 21，低版本只带语言和地区
        if (script.length() > 0 && Build.VERSION.SDK_INT >= 21) {
            return new Locale.Builder().setLanguage(language).setScript(script).setRegion(country).build();
        }
        return new Locale(language, country);
    }
}
