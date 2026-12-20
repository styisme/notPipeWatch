package io.github.gohoski.notpipe.settings;

import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.uikit.UikitListItem;
import org.uikit.UikitLinearList;

import io.github.gohoski.notpipe.R;
import io.github.gohoski.notpipe.watch.WatchActivity;

/**
 * 设置类页面的公共骨架：一根滚动条 + 一列 uikit 列表项。
 *
 * <p>照哔哩终端的设置范式：一级只列条目（标题 + 当前值），点进去才是具体选项；
 * 选项不再用 Spinner，而是走 UI 库的全屏选择器 {@code UikitPickerActivity}——
 * 手表上手指粗，一行一项比下拉框好点。
 */
public abstract class SettingsListPage extends WatchActivity {

    /** 单选回调。 */
    public interface OnChoiceListener {
        void onChoice(int index);
    }

    private static final int REQ_PICK = 9001;

    protected ScrollView scroll;
    protected LinearLayout column;
    protected UikitLinearList list;

    /** 挂起的选择回调，选择器返回后调用。 */
    private OnChoiceListener pendingChoice;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        createRoot();
        build();
    }

    /** 子类在这里铺条目。 */
    protected abstract void build();

    private void createRoot() {
        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);

        column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(6f);
        column.setPadding(pad, dp(2f), pad, pad);
        scroll.addView(column, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        list = new UikitLinearList(this);
        column.addView(list, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        // 圆屏留白与表冠滚动都交给 UI 库
        try {
            org.uikit.UikitUi.applyRoundPadding(this, scroll);
            org.uikit.UikitUi.setupWheelScroll(scroll, list);
        } catch (Throwable ignored) {
        }

        setContentView(scroll);
    }

    // ---------------------------------------------------------------- 条目

    /** 分组小标题。 */
    protected void addSection(String title) {
        TextView tv = new TextView(this);
        tv.setText(title);
        tv.setTextSize(11f);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        tv.setTextColor(getResources().getColor(R.color.text_secondary));
        int h = dp(4f);
        tv.setPadding(dp(10f), h * 3, dp(10f), h);
        column.addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
    }

    /** 纯展示行（不可点）。 */
    protected TextView addText(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12f);
        tv.setTextColor(getResources().getColor(R.color.text_secondary));
        int p = dp(8f);
        tv.setPadding(dp(10f), p, dp(10f), p);
        column.addView(tv, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return tv;
    }

    /** 可点行：标题 + 右侧箭头，副标题显示当前值。 */
    protected UikitListItem addAction(String title, String value, final Runnable action) {
        UikitListItem item = new UikitListItem(this, title, value);
        item.setArrow();
        if (action != null) {
            item.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    action.run();
                }
            });
        }
        addItemToColumn(item);
        return item;
    }

    /** 开关行。 */
    protected UikitListItem addSwitch(String title, String subtitle, boolean checked,
                                      CompoundButton.OnCheckedChangeListener listener) {
        UikitListItem item = new UikitListItem(this, title, subtitle);
        item.setSwitch(checked, listener);
        addItemToColumn(item);
        return item;
    }

    /** 选项行：点开全屏选择器，选中后回调下标。 */
    protected UikitListItem addChoice(final String title, final String[] labels, final int current,
                                      final OnChoiceListener listener) {
        String value = (current >= 0 && current < labels.length) ? labels[current] : "";
        UikitListItem item = new UikitListItem(this, title, value);
        item.setArrow();
        item.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestChoice(title, labels, current, listener);
            }
        });
        addItemToColumn(item);
        return item;
    }

    private void addItemToColumn(UikitListItem item) {
        // UikitLinearList 自己会补分隔线；这里直接在列表里追加即可
        list.addItem(item, true);
    }

    protected int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /** 弹全屏选择器，结果在 onActivityResult 里收回。 */
    void requestChoice(String title, String[] labels, int current, OnChoiceListener listener) {
        pendingChoice = listener;
        try {
            org.uikit.UikitPickerActivity.show(this, title, labels, REQ_PICK);
        } catch (Throwable t) {
            pendingChoice = null;
            int idx = Math.min(Math.max(current, 0), labels.length - 1);
            toast(title + " → " + labels[idx]);
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK) return;
        OnChoiceListener listener = pendingChoice;
        pendingChoice = null;
        if (listener == null || data == null) return;
        int index = data.getIntExtra(org.uikit.UikitPickerActivity.EXTRA_RESULT_INDEX, -1);
        if (index >= 0) listener.onChoice(index);
    }
}
