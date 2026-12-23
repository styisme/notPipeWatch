package io.github.gohoski.notpipe.watch;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Point;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import io.github.gohoski.notpipe.R;

/**
 * 所有手表页面的基类：负责四件小屏上必须处理的事。
 *
 * <ol>
 *     <li><b>密度</b>：按设置重设 densityDpi，让整页字号/控件等比缩放；</li>
 *     <li><b>留白</b>：按百分比给根视图加内边距，避免圆表盘切字；</li>
 *     <li><b>顶栏</b>：写页码、点整条顶栏返回；</li>
 *     <li><b>按键</b>：菜单键与表冠主键（KEYCODE 285）直接退出当前页。</li>
 * </ol>
 *
 * <p>圆屏模式下顶栏页码与时钟错开布局：时钟居中、页码两侧各留一段，避免被弧边裁掉。
 */
public abstract class WatchActivity extends AppCompatActivity {

    /** 当前内容区宽度（扣掉左右留白后），单位 px。 */
    protected int contentWidth;
    /** 当前内容区高度（扣掉上下留白后），单位 px。 */
    protected int contentHeight;

    /** UI 库给的基准留白（圆屏 24dp / 方屏 12dp，含下巴），只取一次，避免反复叠加。 */
    private boolean libPaddingMeasured;
    private int libPadLeft;
    private int libPadRight;
    private int libPadBottom;

    /** 顶栏在布局里的 id，子类可在 onCreate 里改。 */
    protected int topBarId = R.id.top;
    /** 页码 TextView 的 id。 */
    protected int pageNameId = R.id.pageName;
    /** 时钟控件的 id。 */
    protected int clockId = R.id.timeText;
    /** 顶栏右上角菜单按钮的 id。 */
    protected int menuButtonId = R.id.menuButton;

    /** 顶栏右上角是否换成了菜单按钮（换成后时钟让位）。 */
    private boolean menuBound;

    // ---------------------------------------------------------------- 生命周期

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(rescale(base));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        measureContentArea();
        // 进场动画也交给 UI 库，翻页时有一点上浮淡入，不是硬切
        try {
            org.uikit.UikitUi.applyEntryAnimation(this);
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // 进来或从设置页返回时都重刷一次，改动即时生效
        View bar = findViewById(topBarId);
        if (bar != null) {
            bar.setOnClickListener(v -> leave());
        }
        applyRoundLayout();
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        // 菜单键，以及许多手表把表冠按下映射成的 KEYCODE_STEM_PRIMARY(285)
        if (keyCode == KeyEvent.KEYCODE_MENU || keyCode == 285) {
            leave();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    // ---------------------------------------------------------------- 密度

    /** 按设置重建一个改了 densityDpi 的 Context；返回 null 表示不改。 */
    private static Context rescale(Context base) {
        if (!WatchPrefs.ready() || Build.VERSION.SDK_INT < 17) return base;
        int dpi = WatchPrefs.getInt(WatchPrefs.KEY_DENSITY, -1);
        if (dpi < 72) return base;

        Resources res = base.getResources();
        Configuration conf = res.getConfiguration();
        if (conf.densityDpi == dpi) return base;

        Configuration copy = new Configuration(conf);
        copy.densityDpi = dpi;
        copy.fontScale = 1f;
        return base.createConfigurationContext(copy);
    }

    // ---------------------------------------------------------------- 留白与尺寸

    private void measureContentArea() {
        Point screen = screenSize();
        android.view.View root = getWindow().getDecorView().getRootView();

        // 圆屏优化交给手表 UI 库：圆屏左右 24dp / 方屏 12dp，开了下巴留白再给底部 32dp
        try {
            org.uikit.UikitUi.applyRoundPadding(this, root);
        } catch (Throwable ignored) {
        }
        // 记下库给的基准，后面叠加用户百分比时不会越叠越宽
        if (!libPaddingMeasured) {
            libPadLeft = root.getPaddingLeft();
            libPadRight = root.getPaddingRight();
            libPadBottom = root.getPaddingBottom();
            libPaddingMeasured = true;
        }

        int pctX = WatchPrefs.getInt(WatchPrefs.KEY_PADDING_X, 0);
        int pctY = WatchPrefs.getInt(WatchPrefs.KEY_PADDING_Y, 0);
        int extraX = screen.x * Math.max(0, pctX) / 100;
        int extraY = screen.y * Math.max(0, pctY) / 100;

        int padLeft = libPadLeft + extraX;
        int padRight = libPadRight + extraX;
        int padTop = extraY;
        int padBottom = libPadBottom + extraY;

        contentWidth = screen.x - padLeft - padRight;
        contentHeight = screen.y - padTop - padBottom;

        root.setPadding(padLeft, padTop, padRight, padBottom);
    }

    private Point screenSize() {
        WindowManager wm = (WindowManager) getSystemService(Context.WINDOW_SERVICE);
        Point out = new Point();
        if (wm == null) {
            out.set(getResources().getDisplayMetrics().widthPixels,
                    getResources().getDisplayMetrics().heightPixels);
            return out;
        }
        if (Build.VERSION.SDK_INT >= 17) {
            wm.getDefaultDisplay().getRealSize(out);
        } else {
            wm.getDefaultDisplay().getSize(out);
        }
        return out;
    }

    // ---------------------------------------------------------------- 顶栏

    /** 设置页码文本。 */
    public void setPageTitle(CharSequence title) {
        TextView label = findViewById(pageNameId);
        if (label != null) label.setText(title == null ? "" : title);
    }

    public void setPageTitle(int titleRes) {
        if (titleRes != 0) setPageTitle(getString(titleRes));
    }

    /**
     * 旧页面代码里的顶栏绑定入口，保留以便业务层不必改动。
     *
     * @param ignoredId 旧的顶栏 id，本实现不再使用（顶栏由 {@code view_top} 提供）
     * @param titleRes  页码要显示的字符串资源
     */
    public void bindTopBar(int ignoredId, int titleRes) {
        bindTopBar(ignoredId, titleRes, true);
    }

    public void bindTopBar(int ignoredId, int titleRes, boolean ignoredBack) {
        setPageTitle(titleRes);
    }

    /** 圆屏下的顶栏排布：页码两侧留白、时钟居中；有菜单时右侧再让一格。 */
    protected void applyRoundLayout() {
        TextView label = findViewById(pageNameId);
        if (label == null) return;
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);

        int menuPad = menuBound ? dp(22) : 0;

        if (!WatchPrefs.isRoundScreen()) {
            label.setPadding(dp(4), label.getPaddingTop(), dp(4) + menuPad, label.getPaddingBottom());
            return;
        }

        int sidePad = (int) (contentWidth * 0.11f);
        int vertPad = (int) (contentWidth * 0.02f);
        label.setPadding(sidePad, vertPad, sidePad + menuPad, 0);

        View clock = findViewById(clockId);
        if (clock != null && !menuBound) {
            RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.addRule(RelativeLayout.CENTER_HORIZONTAL);
            clock.setLayoutParams(lp);
            clock.setAlpha(0.85f);
        }
    }

    private int dp(float value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    /**
     * 把顶栏右上角换成菜单按钮（哔哩终端在主页面就是这么进入功能列表的）。
     *
     * <p>换上之后时钟让位，页码右侧多留一格，避免长标题压住按钮。
     */
    public void bindMenu(View.OnClickListener listener) {
        View button = findViewById(menuButtonId);
        if (button == null || listener == null) return;
        menuBound = true;
        button.setVisibility(View.VISIBLE);
        button.setOnClickListener(listener);
        View clock = findViewById(clockId);
        if (clock != null) clock.setVisibility(View.GONE);
        applyRoundLayout();
    }

    /** 统一走 UI 库的轻提示：圆角、贴底、深色底，比系统 Toast 更像手表该有的样子。 */
    protected void toast(CharSequence text) {
        if (text == null) return;
        try {
            org.uikit.UikitToast.show(this, text.toString());
        } catch (Throwable t) {
            android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    protected void toast(int resId) {
        toast(getString(resId));
    }

    /** 圆屏 + 方屏都适用的轻震（uikit 的 HAPTIC_LIGHT）。 */
    protected void haptic() {
        try {
            org.uikit.WearHardwareUtils.vibrate(this, org.uikit.WearHardwareUtils.HAPTIC_LIGHT);
        } catch (Throwable ignored) {
        }
    }

    /** 在 content 根容器上弹出菜单。 */
    public WatchMenuView showMenu(CharSequence title, String[] items, int checked,
                                  WatchMenuView.OnMenuSelectedListener listener) {
        return WatchMenuView.showIn(this, title, items, checked, listener);
    }

    // ---------------------------------------------------------------- 加载圈

    /**
     * 显示/隐藏主加载圈。取不到就静默跳过。
     *
     * <p>{@code R.id.loading} 挂的是自定义的 {@code WatchLoading}，历史上曾因为壳构造
     * 把 attrs 丢掉导致这个 id 根本没生效、{@code findViewById} 一律返回 null，
     * 于是"点搜索就闪退"。这里统一走空安全入口，控件再丢也不会把进程带走。
     */
    protected void setLoadingVisible(boolean visible) {
        View view = findViewById(R.id.loading);
        if (view == null) return;
        view.setVisibility(visible ? View.VISIBLE : View.GONE);
    }

    // ---------------------------------------------------------------- 退出

    /** 安全退出：页面已销毁时不再重复 finish。 */
    protected void leave() {
        if (Build.VERSION.SDK_INT >= 17 && super.isDestroyed()) return;
        finish();
    }

    // ---------------------------------------------------------------- 兼容层

    /** notPipe 旧代码里的调用，留空即可。 */
    public void applyRoundPagePadding() {
    }

    /** notPipe 旧代码里的调用，本项目没有滑动返回。 */
    public void setSwipeBackEnabled(boolean enabled) {
    }
}
