package io.github.gohoski.notpipe.watch;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import org.uikit.UikitBottomSheet;
import org.uikit.UikitListItem;
import org.uikit.UikitLinearList;

/**
 * 顶栏菜单，落到手表 UI 库的底部弹层（{@code UikitBottomSheet}）上。
 *
 * <p>哔哩终端在手表上把主功能收进顶栏菜单，而不是铺一排 Tab；这里沿用同一思路，
 * 但浮层本身不再自绘——圆角、遮罩、进出动画与收起手势都交给 UI 库，
 * 保证跟设置页、选择器这些 uikit 页面是同一套观感。
 *
 * <p>调用方仍在用老签名（{@code showIn(...)} / {@code show(host, ...)}），
 * 所以这个类保留成一层薄包装：内部把 items 铺成 {@link UikitListItem} 列表，
 * 点中哪条就把 index 回给回调，然后关掉弹层。
 */
public final class WatchMenuView {

    /** 选中回调，index 与传入的 items 一一对应。 */
    public interface OnMenuSelectedListener {
        void onMenuSelected(int index);
    }

    private UikitBottomSheet sheet;

    private WatchMenuView() {
    }

    /**
     * 在宿主上显示一份菜单。
     *
     * @param context  宿主，通常是 Activity（也接受它的 content 容器所在的 Context）
     * @param title    弹层顶部标题，可为 null
     * @param items    菜单项文案
     * @param checked  当前项下标，负值表示不高亮
     * @param listener 选中回调
     */
    public static WatchMenuView showIn(Context context, CharSequence title, String[] items,
                                       int checked, final OnMenuSelectedListener listener) {
        if (context == null || items == null || items.length == 0) return null;

        final WatchMenuView menu = new WatchMenuView();

        UikitLinearList list = new UikitLinearList(context);
        for (int i = 0; i < items.length; i++) {
            final int index = i;
            // 列表项只有标题、副标题两个槽；当前项用副标题里的圆点当"选中"标记
            String subtitle = (index == checked) ? "·" : null;
            UikitListItem item = new UikitListItem(context, items[i], subtitle);
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    menu.dismiss();
                    if (listener != null) listener.onMenuSelected(index);
                }
            });
            // 最后一项后面不画分隔线
            list.addItem(item, index != items.length - 1);
        }

        menu.sheet = new UikitBottomSheet(context, title == null ? null : title.toString(), list);
        menu.sheet.show();
        return menu;
    }

    /** 兼容旧调用：原来传的是 content 容器，这里取它的 Context 即可。 */
    public static WatchMenuView show(ViewGroup host, CharSequence title, String[] items,
                                     int checked, OnMenuSelectedListener listener) {
        if (host == null) return null;
        return showIn(host.getContext(), title, items, checked, listener);
    }

    /** Activity 版本。 */
    public static WatchMenuView show(Activity activity, CharSequence title, String[] items,
                                     int checked, OnMenuSelectedListener listener) {
        return showIn(activity, title, items, checked, listener);
    }

    /** 关掉弹层；页面退出时顺手调一下，避免残留窗口。 */
    public void dismiss() {
        if (sheet == null) return;
        try {
            sheet.dismiss();
        } catch (Throwable ignored) {
        }
    }
}
