package io.github.gohoski.notpipe.watch;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.gohoski.notpipe.R;
import io.github.gohoski.notpipe.ui.watch.WatchUi;

/**
 * 右上角菜单的浮层：半透明遮罩 + 圆角卡片 + 若干行。
 *
 * <p>哔哩终端在手表上把主功能收进顶栏菜单，而不是铺一排 Tab；这里按同样思路实现：
 * 页面外再压一页不占常驻布局的东西，点空白处关掉。
 */
public final class WatchMenuView extends FrameLayout {

    /** 选中回调，index 与传入的 items 一一对应。 */
    public interface OnMenuSelectedListener {
        void onMenuSelected(int index);
    }

    private WatchMenuView(Context context) {
        super(context);
    }

    /**
     * 在 host 上显示一份菜单。
     *
     * @param host     通常传 {@code findViewById(android.R.id.content)}
     * @param title    卡片顶部小标题，可为 null
     * @param items    菜单项文案
     * @param checked  当前项下标，负值表示不高亮
     * @param listener 选中回调
     */
    public static WatchMenuView show(ViewGroup host, CharSequence title, String[] items,
                                     int checked, final OnMenuSelectedListener listener) {
        if (host == null || items == null || items.length == 0) return null;
        Context ctx = host.getContext();
        final WatchMenuView menu = new WatchMenuView(ctx);
        menu.setBackgroundColor(0xB3000000);
        menu.setClickable(true);
        menu.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
                menu.dismiss();
            }
        });

        ScrollView scroll = new ScrollView(ctx);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout card = new LinearLayout(ctx);
        card.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setShape(GradientDrawable.RECTANGLE);
        bg.setCornerRadius(WatchUi.dp(ctx, 8f));
        bg.setColor(ctx.getResources().getColor(R.color.card));
        card.setBackgroundDrawable(bg);
        int pad = WatchUi.dp(ctx, 8f);
        card.setPadding(pad, WatchUi.dp(ctx, 6f), pad, WatchUi.dp(ctx, 6f));
        card.setClickable(true);
        // 卡片自身吃掉点击，避免点菜单内容时把菜单关掉
        card.setOnClickListener(new OnClickListener() {
            @Override
            public void onClick(View v) {
            }
        });

        if (title != null && title.length() > 0) {
            TextView head = new TextView(ctx);
            head.setText(title);
            head.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            head.setTextColor(WatchUi.textSecondary(ctx));
            head.setGravity(Gravity.CENTER_VERTICAL);
            head.setPadding(WatchUi.dp(ctx, 4f), 0, WatchUi.dp(ctx, 4f), WatchUi.dp(ctx, 4f));
            card.addView(head);
        }

        for (int i = 0; i < items.length; i++) {
            final int index = i;
            TextView row = new TextView(ctx);
            row.setText(items[i]);
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
            row.setSingleLine(true);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(WatchUi.dp(ctx, 6f), WatchUi.dp(ctx, 7f),
                    WatchUi.dp(ctx, 6f), WatchUi.dp(ctx, 7f));
            if (i == checked) {
                row.setTextColor(ctx.getResources().getColor(R.color.accent));
                row.getPaint().setFakeBoldText(true);
            } else {
                row.setTextColor(WatchUi.textPrimary(ctx));
            }
            row.setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    menu.dismiss();
                    if (listener != null) listener.onMenuSelected(index);
                }
            });
            card.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        scroll.addView(card, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        FrameLayout.LayoutParams scrollLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        scrollLp.gravity = Gravity.CENTER;
        int margin = WatchUi.dp(ctx, 14f);
        scrollLp.setMargins(margin, margin, margin, margin);
        menu.addView(scroll, scrollLp);

        host.addView(menu, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return menu;
    }

    /** 关掉菜单并从父容器移除。 */
    public void dismiss() {
        ViewGroup parent = (ViewGroup) getParent();
        if (parent != null) parent.removeView(this);
    }

    /** 在 Activity 的 content 根容器上显示菜单。 */
    public static WatchMenuView showIn(Activity activity, CharSequence title, String[] items,
                                       int checked, OnMenuSelectedListener listener) {
        View root = activity.findViewById(android.R.id.content);
        if (!(root instanceof ViewGroup)) return null;
        return show((ViewGroup) root, title, items, checked, listener);
    }
}
