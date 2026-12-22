package io.github.gohoski.notpipe.ui.watch;

import android.view.View;
import android.widget.AbsListView;

/**
 * 圆屏列表的"滚轮"观感。
 *
 * <p>曲线直接沿用带 UI 库 {@code org.uikit.UikitUi} 的那套：离屏幕中线越远，缩放越小、越淡——
 * 中线处 1.0 / 1.0，滚出半屏时 0.75 / 0.3。库里的实现只吃 {@code ScrollView + LinearLayout}，
 * 本工程的分页全是 {@code ListView}，所以这里按同一条曲线落到 {@link AbsListView} 上，
 * 常量与 {@code UikitUi.applyWheelEffect} 保持一致。
 */
public final class WatchWheel {

    /** 与 UikitUi 相同的最大缩放衰减。 */
    private static final float SCALE_FALLOFF = 0.25f;
    /** 与 UikitUi 相同的最大透明度衰减。 */
    private static final float ALPHA_FALLOFF = 0.7f;

    private WatchWheel() {
    }

    /** 按当前滚动位置刷新列表子项的缩放与透明度。 */
    public static void apply(AbsListView list) {
        if (list == null) return;
        try {
            applyInner(list);
        } catch (Throwable t) {
            // 这个方法跑在每一次 onScrollChanged 里，漏一个异常就是每帧崩一次
        }
    }

    private static void applyInner(AbsListView list) {
        if (org.uikit.UikitConfig.isLowPerf(list.getContext())) return;

        int centerY = list.getHeight() / 2;
        if (centerY <= 0) return;

        boolean round = WatchUi.isRound(list);
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child == null) continue;
            if (!round) {
                // 方屏不做变形，避免小屏上文字被压扁
                child.setScaleX(1f);
                child.setScaleY(1f);
                child.setAlpha(1f);
                continue;
            }
            int childCenter = child.getTop() + child.getHeight() / 2;
            float frac = Math.abs(centerY - childCenter) / (float) centerY;
            if (frac > 1f) frac = 1f;
            child.setScaleX(1f - SCALE_FALLOFF * frac);
            child.setScaleY(1f - SCALE_FALLOFF * frac);
            child.setAlpha(1f - ALPHA_FALLOFF * frac);
        }
    }

    /** 换页或数据刷新后，先把子项状态清干净。 */
    public static void reset(AbsListView list) {
        if (list == null) return;
        for (int i = 0; i < list.getChildCount(); i++) {
            View child = list.getChildAt(i);
            if (child == null) continue;
            child.setScaleX(1f);
            child.setScaleY(1f);
            child.setAlpha(1f);
        }
    }
}
