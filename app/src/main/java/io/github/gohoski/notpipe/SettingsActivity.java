package io.github.gohoski.notpipe;

import android.content.DialogInterface;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;

import io.github.gohoski.notpipe.http.ProxyManager;
import io.github.gohoski.notpipe.settings.AppearanceSettingsActivity;
import io.github.gohoski.notpipe.settings.PlayerSettingsActivity;
import io.github.gohoski.notpipe.settings.ProxySettingsActivity;
import io.github.gohoski.notpipe.settings.SettingsListPage;
import io.github.gohoski.notpipe.settings.StreamSettingsActivity;
import io.github.gohoski.notpipe.util.LegacyTask;
import io.github.gohoski.notpipe.watch.WatchLocale;
import io.github.gohoski.watchplayer.PlayerPrefs;

/**
 * 设置首页：只列条目，点进去才是具体选项——这是哔哩终端「设置」的组织方式。
 *
 * <p>原来这一页把语言、缩放、播放器、代理、实例、缓存二十多项全塞在同一根滚动条里，
 * 手表屏幕小、表冠要滚很久才找得到东西。现在拆成：
 * 外观与语言 / 播放器 / 取流与实例 / 代理 四个子页，缓存清理与关于留在一级。
 * 每一项的右侧直接显示当前值，不点进去也知道现在是什么设定。
 */
public class SettingsActivity extends SettingsListPage {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        bindTopBar(R.id.topbar, R.string.settings);
    }

    @Override
    protected void build() {
        addSection(getString(R.string.settings_group_general));

        // 外观与语言
        addAction(getString(R.string.settings_ui),
                getString(WatchLocale.LABELS[WatchLocale.currentIndex()]) + " · "
                        + densityLabel(),
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(SettingsActivity.this, AppearanceSettingsActivity.class));
                    }
                });

        // 播放器
        addAction(getString(R.string.player_section),
                getString(PlayerPrefs.isHardwareDecode(SettingsActivity.this)
                        ? R.string.player_decode_hw : R.string.player_decode_sw),
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(SettingsActivity.this, PlayerSettingsActivity.class));
                    }
                });

        // 取流与实例
        addAction(getString(R.string.settings_stream),
                io.github.gohoski.notpipe.config.ConfigManager.getInstance()
                        .getConfig().getPreferredQuality() + "p",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(SettingsActivity.this, StreamSettingsActivity.class));
                    }
                });

        // 代理
        addAction(getString(R.string.proxy_section), proxyLabel(), new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(SettingsActivity.this, ProxySettingsActivity.class));
            }
        });

        // 账号
        addAction(getString(R.string.settings_account), accountLabel(), new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(SettingsActivity.this, LoginActivity.class));
            }
        });

        addSection(getString(R.string.settings_group_storage));

        // 清理视频缓存
        long used = VideoStorage.getUsedBytes(this);
        addAction(getString(R.string.clear_video_cache), formatSize(used), new Runnable() {
            @Override
            public void run() {
                confirmClearCache();
            }
        });

        addSection(getString(R.string.settings_group_about));

        addAction(getString(R.string.settings_about), "v" + BuildConfig.VERSION_NAME, new Runnable() {
            @Override
            public void run() {
                showAbout();
            }
        });
    }

    private String densityLabel() {
        int dpi = io.github.gohoski.notpipe.watch.WatchPrefs.getInt(
                io.github.gohoski.notpipe.watch.WatchPrefs.KEY_DENSITY, -1);
        return dpi < 72 ? getString(R.string.watch_ui_auto) : String.valueOf(dpi);
    }

    private String proxyLabel() {
        if (!ProxyManager.isEnabled(this)) return getString(R.string.watch_ui_off);
        String host = ProxyManager.getRawHost(this);
        if (host == null || host.length() == 0) host = "?";
        return host + ":" + ProxyManager.getPort(this);
    }

    private String accountLabel() {
        try {
            io.github.gohoski.notpipe.data.Account account =
                    io.github.gohoski.notpipe.auth.AuthManager.getInstance().getAccount();
            if (account != null && account.type != null && account.type.length() > 0) {
                // Account 里没有昵称字段，只能显示登录方式与实例
                String url = account.instanceUrl;
                return account.type + (url == null || url.length() == 0 ? "" : " · " + url);
            }
        } catch (Throwable ignored) {
        }
        return getString(R.string.settings_account_none);
    }

    /** 清缓存：uikit 的确认弹窗，确认后后台清并回到本页。 */
    private void confirmClearCache() {
        long used = VideoStorage.getUsedBytes(this);
        if (used <= 0) {
            toast(R.string.clear_cache_empty);
            return;
        }
        try {
            org.uikit.UikitUi.showConfirm(this, getString(R.string.clear_video_cache),
                    getString(R.string.clear_cache_confirm, formatSize(used)),
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            clearVideoCache();
                        }
                    });
        } catch (Throwable t) {
            clearVideoCache();
        }
    }

    private void clearVideoCache() {
        new LegacyTask<Void, Void, Long>() {
            @Override
            protected Long doInBackground(Void... params) {
                try {
                    return VideoStorage.clearAll(SettingsActivity.this);
                } catch (Throwable t) {
                    // 目录被占用/无权限时按"没清掉东西"处理
                    return 0L;
                }
            }

            @Override
            protected void onPostExecute(Long freed) {
                long bytes = freed != null ? freed : 0;
                if (bytes <= 0) toast(R.string.clear_cache_empty);
                else toast(getString(R.string.clear_cache_done, formatSize(bytes)));
                recreate();
            }
        }.execute();
    }

    /** 关于：直接用 UI 库的全屏文本页，不额外占一个 Activity。 */
    private void showAbout() {
        String text = "notPipeWatch v" + BuildConfig.VERSION_NAME
                + "\n\n"
                + "以 notPipe 为底，界面按哔哩终端（BiliClient）的手表范式实现；播放器 player/ 是 BiliClient 播放器的移植，"
                + "因此整个应用按 GPL-3.0 分发。\n\n"
                + "致谢：huanli233（哔哩终端）、RobinNotBad、cc.nnproject（json）、styisme/wear-uikit（手表 UI 库）\n\n"
                + "https://github.com/styisme/notPipeWatch";
        try {
            org.uikit.UikitFullTextActivity.show(this, getString(R.string.settings_about), text, null, 0);
        } catch (Throwable t) {
            toast(text);
        }
    }

    private String formatSize(long bytes) {
        if (bytes >= 1024L * 1024L) {
            return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        }
        return String.format("%d KB", bytes / 1024L);
    }
}
