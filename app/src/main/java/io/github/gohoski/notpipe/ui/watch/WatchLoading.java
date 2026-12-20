package io.github.gohoski.notpipe.ui.watch;

import android.content.Context;
import android.util.AttributeSet;

import org.uikit.UikitLoadingView;

/**
 * 加载动画：UI 库的 {@link UikitLoadingView} 只提供了 {@code (Context)} 一个构造，
 * 直接在布局里写 {@code <org.uikit.UikitLoadingView>} 会让 LayoutInflater 找不到
 * {@code (Context, AttributeSet)} 而抛 InflateException（一进页面就闪退）。
 *
 * <p>这里补上两参构造当壳，其余行为与库里的完全一致（动画在 attach 时自动开）。
 */
public class WatchLoading extends UikitLoadingView {

    public WatchLoading(Context context) {
        super(context);
    }

    public WatchLoading(Context context, AttributeSet attrs) {
        super(context);
    }

    public WatchLoading(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context);
    }
}
