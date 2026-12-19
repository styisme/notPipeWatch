package io.github.gohoski.notpipe.ui.watch;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.AbsListView;
import android.widget.LinearLayout;
import android.widget.ListView;

import io.github.gohoski.notpipe.R;
import io.github.gohoski.notpipe.watch.WatchPrefs;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 哔哩终端那套视觉规则的最小实现：6dp 页边距、6dp 圆角卡片、圆屏多留一点边。
 * 这里不引第三方 UI 库，颜色/尺寸全部取自 values 里的哔哩终端配色。
 */
public final class WatchUi {

    private WatchUi() {
    }

    public static int dp(Context ctx, float value) {
        return (int) (value * ctx.getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * 是否圆屏：先看设置里的强制开关，再按宽高比判断（0.95~1.05 视为圆屏）。
     */
    public static boolean isRound(Context ctx) {
        if (WatchPrefs.isRoundScreen()) return true;
        Configuration c = ctx.getResources().getConfiguration();
        if (c.screenWidthDp <= 0 || c.screenHeightDp <= 0) return false;
        float ratio = (float) c.screenWidthDp / (float) c.screenHeightDp;
        return ratio > 0.95f && ratio < 1.05f;
    }

    public static boolean isRound(View view) {
        return view != null && isRound(view.getContext());
    }

    public static int listPaddingHorizontal(Context ctx) {
        return dp(ctx, isRound(ctx) ? 12f : 6f);
    }

    /**
     * 列表留白交给 padding 而不是 item margin，滚动时卡片能滑到屏幕边缘。
     */
    public static void applyListInsets(AbsListView list, int extraTop, int extraBottom) {
        if (list == null) return;
        Context ctx = list.getContext();
        int h = listPaddingHorizontal(ctx);
        list.setClipToPadding(false);
        list.setPadding(h, dp(ctx, 2) + extraTop, h, dp(ctx, 8) + extraBottom);
        list.setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);
        list.setVerticalScrollBarEnabled(false);
        if (list instanceof ListView) {
            ((ListView) list).setDivider(null);
            ((ListView) list).setDividerHeight(0);
        }
        list.setSelector(new android.graphics.drawable.ColorDrawable(0x00000000));
    }

    public static GradientDrawable cardBackground(Context ctx) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(ctx, 6f));
        bg.setColor(ctx.getResources().getColor(R.color.card));
        return bg;
    }

    public static GradientDrawable accentBackground(Context ctx, float radiusDp) {
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(dp(ctx, radiusDp));
        bg.setColor(ctx.getResources().getColor(R.color.accent));
        return bg;
    }

    public static int textPrimary(Context ctx) {
        return ctx.getResources().getColor(R.color.text_primary);
    }

    public static int textSecondary(Context ctx) {
        return ctx.getResources().getColor(R.color.text_secondary);
    }

    public static LinearLayout cardLayout(Context ctx) {
        LinearLayout layout = new LinearLayout(ctx);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setBackgroundDrawable(cardBackground(ctx));
        int p = dp(ctx, 6f);
        layout.setPadding(p, p, p, p);
        return layout;
    }

    public static String formatClock() {
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
    }
}
