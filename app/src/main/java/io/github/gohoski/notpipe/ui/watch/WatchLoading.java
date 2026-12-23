package io.github.gohoski.notpipe.ui.watch;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

import org.uikit.UikitLoadingView;

/**
 * 加载动画：UI 库的 {@link UikitLoadingView} 只提供了 {@code (Context)} 一个构造，
 * 直接在布局里写 {@code <org.uikit.UikitLoadingView>} 会让 LayoutInflater 找不到
 * {@code (Context, AttributeSet)} 而抛 InflateException（一进页面就闪退）。
 *
 * <p>这里补上两参构造当壳。注意壳不能把 attrs 丢掉：{@code android:id} 是
 * {@code View(Context, AttributeSet)} 解析的，如果只调 {@code super(context)}，
 * 布局里写的 {@code @+id/loading} 就永远不会被设置，控件照样画出来但
 * {@code findViewById(R.id.loading)} 返回 null —— 这是 0.18.3 搜索闪退的直接原因。
 * 所以下面把 id / visibility / alpha / background 自己按 attrs 应用一遍。
 */
public class WatchLoading extends UikitLoadingView {

    private static final int[] ATTRS = {
            android.R.attr.id,
            android.R.attr.visibility,
            android.R.attr.alpha,
            android.R.attr.background
    };

    public WatchLoading(Context context) {
        super(context);
    }

    public WatchLoading(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public WatchLoading(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context);
        applyLayoutAttrs(context, attrs, defStyleAttr);
    }

    private void applyLayoutAttrs(Context context, AttributeSet attrs, int defStyleAttr) {
        if (attrs == null) return;
        TypedArray a = null;
        try {
            a = context.obtainStyledAttributes(attrs, ATTRS, defStyleAttr, 0);
            int id = a.getResourceId(0, View.NO_ID);
            if (id != View.NO_ID) setId(id);
            if (a.hasValue(1)) setVisibility(a.getInt(1, View.VISIBLE));
            if (a.hasValue(2)) setAlpha(a.getFloat(2, 1f));
            Drawable bg = a.getDrawable(3);
            if (bg != null) setBackgroundDrawable(bg);
        } catch (Throwable ignored) {
            // 属性解析失败不该拦住整页 inflate
        } finally {
            if (a != null) a.recycle();
        }
    }
}
