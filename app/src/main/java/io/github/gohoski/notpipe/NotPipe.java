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
        installCrashLog();
    }

    /**
     * 未捕获异常的兜底：把堆栈写到 {@code files/last_crash.txt}，再交回系统默认处理。
     *
     * <p>手表上不方便连 logcat，闪退之后把这份文件拿出来就能定位是哪一步崩的。
     * 这里只写文件，不吞异常、不改变崩溃行为。
     */
    private void installCrashLog() {
        final Thread.UncaughtExceptionHandler fallback = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                try {
                    java.io.File dir = getFilesDir();
                    java.io.File out = new java.io.File(dir, "last_crash.txt");
                    java.io.PrintWriter writer = new java.io.PrintWriter(
                            new java.io.OutputStreamWriter(
                                    new java.io.FileOutputStream(out, false), "UTF-8"));
                    writer.println("time=" + new java.util.Date().toString());
                    writer.println("app=" + BuildConfig.VERSION_NAME);
                    writer.println("sdk=" + Build.VERSION.SDK_INT + " device=" + Build.MODEL);
                    error.printStackTrace(writer);
                    writer.flush();
                    writer.close();
                } catch (Throwable ignored) {
                }
                if (fallback != null) fallback.uncaughtException(thread, error);
            }
        });
    }

    public static Context getAppContext() {
        return appContext;
    }

    /**
     * 把一段诊断信息追加到 {@code files/last_crash.txt}。
     *
     * <p>用于"已经被 catch 住、但需要留证据"的异常：手表上连不上 logcat，
     * 主页菜单里的「崩溃日志」能直接把这文件摊在屏幕上。
     */
    public static void appendDiag(String tag, Throwable error) {
        appendDiag(tag, error == null ? null : error.toString());
    }

    public static void appendDiag(String tag, String text) {
        try {
            if (appContext == null) return;
            java.io.File out = new java.io.File(appContext.getFilesDir(), "last_crash.txt");
            java.io.PrintWriter writer = new java.io.PrintWriter(
                    new java.io.OutputStreamWriter(
                            new java.io.FileOutputStream(out, true), "UTF-8"));
            writer.println("---- " + new java.util.Date().toString() + " [" + tag + "]");
            if (text != null) writer.println(text);
            writer.flush();
            writer.close();
        } catch (Throwable ignored) {
        }
    }
}
