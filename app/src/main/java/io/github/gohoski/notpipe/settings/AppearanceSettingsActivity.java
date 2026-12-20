package io.github.gohoski.notpipe.settings;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.CompoundButton;

import io.github.gohoski.notpipe.MainActivity;
import io.github.gohoski.notpipe.R;
import io.github.gohoski.notpipe.watch.WatchLocale;
import io.github.gohoski.notpipe.watch.WatchPrefs;

/**
 * 外观与语言：界面语言、界面缩放、横向留白、表冠灵敏度、圆屏模式。
 *
 * <p>照哔哩终端「设置 → 界面」的层级：这一页只放"改完立刻能感觉到"的项，
 * 选中即写偏好，提示"重新进入生效"的项统一用一条 toast 说明。
 */
public class AppearanceSettingsActivity extends SettingsListPage {

    private static final int[] DENSITIES = new int[] { -1, 160, 200, 240, 280 };
    private static final int[] PADDINGS = new int[] { 0, 3, 5, 8 };
    private static final float[] ROTARY = new float[] { 0f, 2f, 3f, 5f };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        bindTopBar(R.id.topbar, R.string.settings_ui);
    }

    @Override
    protected void build() {
        addSection(getString(R.string.settings_group_ui));

        // 语言：跟随系统 / 简中 / 繁中 / English / Español / Русский
        String[] langLabels = new String[WatchLocale.LABELS.length];
        for (int i = 0; i < langLabels.length; i++) langLabels[i] = getString(WatchLocale.LABELS[i]);
        addChoice(getString(R.string.settings_language), langLabels, WatchLocale.currentIndex(),
                new OnChoiceListener() {
                    @Override
                    public void onChoice(int index) {
                        WatchLocale.select(WatchLocale.TAGS[index]);
                        // 语言切换会重建整棵视图，重新拉起自己保证文案全部刷新
                        recreate();
                    }
                });

        // 界面缩放：写 densityDpi，全应用（含播放器）跟着变
        final String[] densityLabels = new String[] {
                getString(R.string.watch_ui_auto), "160", "200", "240", "280"
        };
        int dpi = WatchPrefs.getInt(WatchPrefs.KEY_DENSITY, -1);
        int dpiIndex = 0;
        for (int i = 0; i < DENSITIES.length; i++) if (DENSITIES[i] == dpi) dpiIndex = i;
        addChoice(getString(R.string.watch_ui_scale), densityLabels, dpiIndex,
                new OnChoiceListener() {
                    @Override
                    public void onChoice(int index) {
                        WatchPrefs.setInt(WatchPrefs.KEY_DENSITY, DENSITIES[index]);
                        toast(R.string.watch_ui_restart);
                        recreate();
                    }
                });

        // 横向留白：在 UI 库给的基准上再叠百分比
        final String[] paddingLabels = new String[] { "0%", "3%", "5%", "8%" };
        int pad = WatchPrefs.getInt(WatchPrefs.KEY_PADDING_X, 0);
        int padIndex = 0;
        for (int i = 0; i < PADDINGS.length; i++) if (PADDINGS[i] == pad) padIndex = i;
        addChoice(getString(R.string.settings_padding), paddingLabels, padIndex,
                new OnChoiceListener() {
                    @Override
                    public void onChoice(int index) {
                        WatchPrefs.setInt(WatchPrefs.KEY_PADDING_X, PADDINGS[index]);
                        WatchPrefs.setInt(WatchPrefs.KEY_PADDING_Y, PADDINGS[index] / 2);
                        toast(R.string.watch_ui_restart);
                        recreate();
                    }
                });

        // 表冠灵敏度：关 / 2x / 3x / 5x
        final String[] rotaryLabels = new String[] {
                getString(R.string.watch_ui_off), "2x", "3x", "5x"
        };
        float step = WatchPrefs.crownStep();
        int rotaryIndex = 2;
        for (int i = 0; i < ROTARY.length; i++) {
            if (Math.abs(ROTARY[i] - step) < 0.01f) rotaryIndex = i;
        }
        addChoice(getString(R.string.settings_crown), rotaryLabels, rotaryIndex,
                new OnChoiceListener() {
                    @Override
                    public void onChoice(int index) {
                        WatchPrefs.setFloat(WatchPrefs.KEY_CROWN_STEP, ROTARY[index]);
                        toast(R.string.settings_saved);
                    }
                });

        // 圆屏模式：同步给 UI 库的屏幕形状与下巴留白
        addSwitch(getString(R.string.settings_round_screen),
                getString(R.string.settings_round_screen_desc),
                WatchPrefs.isRoundScreen(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        WatchPrefs.setBool(WatchPrefs.KEY_ROUND, isChecked);
                        org.uikit.UikitConfig.setScreenShape(AppearanceSettingsActivity.this,
                                isChecked ? org.uikit.UikitConfig.SHAPE_ROUND
                                        : org.uikit.UikitConfig.SHAPE_AUTO);
                        org.uikit.UikitConfig.setChinPaddingEnabled(AppearanceSettingsActivity.this, isChecked);
                        toast(R.string.watch_ui_restart);
                    }
                });

        addAction(getString(R.string.settings_preview), getString(R.string.settings_preview_desc),
                new Runnable() {
                    @Override
                    public void run() {
                        // 回主页看一眼当前效果
                        startActivity(new Intent(AppearanceSettingsActivity.this, MainActivity.class));
                        finish();
                    }
                });
    }
}
