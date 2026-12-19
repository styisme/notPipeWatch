package io.github.gohoski.notpipe.util;

/**
 * 数字 → 中文单位的纯计算部分（不依赖 Android，方便单独编译验证）。
 *
 * <p>中文里 10^4 是「万」、10^8 是「亿」，没有 K/M/B 这种叫法：14000 应该念「1.4 万」，
 * 而不是「14K」。这里只做换算，语言判断与资源文案在 {@link NumberText} 里。
 *
 * <p>取整规则：保留一位小数，四舍五入。四舍五入可能把 9999.96 万推到 10000 万，
 * 这种情况自动进位成「1 亿」，不会出现「10000 万」。
 */
public final class NumberTextCore {

    private static final long WAN = 10000L;
    private static final long YI = 100000000L;

    private NumberTextCore() {
    }

    /**
     * 按中文习惯压缩数字。
     *
     * @param number      原始数值，可为负
     * @param traditional true 用繁体字形「萬 / 億」，false 用「万 / 亿」
     */
    public static String chinese(long number, boolean traditional) {
        String sign = number < 0 ? "-" : "";
        long abs = Math.abs(number);
        if (abs < WAN) return String.valueOf(number);

        String wan = traditional ? "萬" : "万";
        String yi = traditional ? "億" : "亿";

        // 先按「万」折算，足够小就用万
        long tenthsOfWan = Math.round(abs * 10.0 / (double) WAN);
        if (abs < YI && tenthsOfWan < 100000L) {
            return sign + tenths(tenthsOfWan) + wan;
        }

        long tenthsOfYi = Math.round(abs * 10.0 / (double) YI);
        return sign + tenths(tenthsOfYi) + yi;
    }

    /** 把「角」为单位的值还原成一位小数的字符串：123 → "12.3"，120 → "12"。 */
    private static String tenths(long value) {
        long whole = value / 10;
        long frac = value % 10;
        if (frac == 0) return String.valueOf(whole);
        return whole + "." + frac;
    }

    /**
     * 反向换算：把「1.4万」「12K」「2.4M」这类文本还原成数字。
     * 认不出来时返回 {@code fallback}。
     */
    public static long parse(String text, long fallback) {
        if (text == null) return fallback;
        String value = text.trim();
        if (value.length() == 0) return fallback;

        double multiplier = 1d;
        if (value.endsWith("万") || value.endsWith("萬")) {
            multiplier = WAN;
            value = value.substring(0, value.length() - 1);
        } else if (value.endsWith("亿") || value.endsWith("億")) {
            multiplier = YI;
            value = value.substring(0, value.length() - 1);
        } else if (value.endsWith("K") || value.endsWith("k")) {
            multiplier = 1000d;
            value = value.substring(0, value.length() - 1);
        } else if (value.endsWith("M") || value.endsWith("m")) {
            multiplier = 1000000d;
            value = value.substring(0, value.length() - 1);
        } else if (value.endsWith("B") || value.endsWith("b")) {
            multiplier = 1000000000d;
            value = value.substring(0, value.length() - 1);
        }

        value = value.trim().replace(",", "").replace(" ", "");
        try {
            return Math.round(Double.parseDouble(value) * multiplier);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
