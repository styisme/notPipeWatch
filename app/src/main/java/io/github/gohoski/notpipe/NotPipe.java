package io.github.gohoski.notpipe;

import android.app.Application;
import android.content.Context;
import android.os.Build;

import io.github.gohoski.notpipe.api.Manager;
import io.github.gohoski.notpipe.auth.AuthManager;
import io.github.gohoski.notpipe.config.ConfigManager;
import io.github.gohoski.notpipe.watch.WatchLocale;
import io.github.gohoski.notpipe.watch.WatchPrefs;

/**
 * Created by Gleb on 25.01.2026.
 * here we can also store some useful values that may be reused in the app frequently
 */

public class NotPipe extends Application {
    public static final int SDK = Integer.parseInt(Build.VERSION.SDK);
    private static Context appContext;

    @Override
    public void onCreate() {
        super.onCreate();
        appContext = this;
        // 偏好存储（DPI / 边距 / 圆屏 / 表冠），页面在 attachBaseContext 阶段就要读
        WatchPrefs.bind(this);
        // 语言：跟随系统或用户锁定，必须在任何页面创建之前套用
        WatchLocale.applyStored();
        // Let's initialize our one-time stuffs here :3
        // Initialize ConfigManager first (Manager depends on it)
        ConfigManager.init(this);
        ConfigManager.getInstance().ensureInstancesConfigured();
        AuthManager.init(this);
        Manager.init();
        SSLDisabler.disableSSLCertificateChecking();
        if (NotPipe.SDK < 9) {
            System.setProperty("http.keepAlive", "false");
        }
    }

    public static Context getAppContext() {
        return appContext;
    }
}
