package io.github.gohoski.notpipe.ui.watch;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

import org.uikit.UikitTabView;

/**
 * 分页条：本身只是一层壳，真正的控件是手表 UI 库的 {@link UikitTabView}。
 *
 * <p>原来这套药丸页签是自己画的（圆角底 + 手写选中态），现在直接把 uikit 的分页条
 * 塞进来——选中态、触感、切换动画都跟设置页/选择器一致，业务侧不用改调用方式：
 * 仍然是 {@code setTabs(String[])}、{@code setCurrentTab(int)}、{@code getCurrentTab()}。
 */
public class WatchTabStrip extends LinearLayout {

    public interface OnTabChangedListener {
        void onTabChanged(int index);
    }

    private UikitTabView tabView;
    private int currentIndex = 0;
    private OnTabChangedListener listener;

    public WatchTabStrip(Context context) {
        super(context);
        init();
    }

    public WatchTabStrip(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        setOrientation(HORIZONTAL);
    }

    /**
     * 铺页签。每次调用都重建一份 uikit 分页条（uikit 的页签文案在构造时给定）。
     */
    public void setTabs(String[] tabs) {
        removeAllViews();
        tabView = null;
        currentIndex = 0;
        if (tabs == null || tabs.length == 0) return;

        tabView = new UikitTabView(getContext(), tabs);
        tabView.setCurrentTab(0);
        tabView.setOnTabChangeListener(new UikitTabView.OnTabChangeListener() {
            @Override
            public void onTabChanged(int index) {
                if (index == currentIndex) return;
                currentIndex = index;
                if (listener != null) listener.onTabChanged(index);
            }
        });
        addView(tabView, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
    }

    public void setCurrentTab(int index) {
        if (tabView == null) return;
        if (index < 0) return;
        boolean changed = index != currentIndex;
        currentIndex = index;
        tabView.setCurrentTab(index);
        if (changed && listener != null) listener.onTabChanged(index);
    }

    public int getCurrentTab() {
        return currentIndex;
    }

    public void setOnTabChangedListener(OnTabChangedListener l) {
        listener = l;
    }
}
