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
                java.io.StringWriter buffer = new java.io.StringWriter();
                java.io.PrintWriter text = new java.io.PrintWriter(buffer);
                text.println("time=" + new java.util.Date().toString());
                text.println("app=" + BuildConfig.VERSION_NAME);
                text.println("sdk=" + Build.VERSION.SDK_INT + " device=" + Build.MODEL);
                text.println("thread=" + (thread == null ? "?" : thread.getName()));
                error.printStackTrace(text);
                text.flush();
                writeEverywhere(buffer.toString(), false);
                if (fallback != null) fallback.uncaughtException(thread, error);
            }
        });
    }

    /** 崩溃/诊断日志的文件名，外部目录里也用这个名字，方便直接找。 */
    private static final String CRASH_FILE = "last_crash.txt";

    /**
     * 日志要落的所有位置。
     *
     * <p>原生鸿蒙（卓易通）这类环境开不了 ADB，`files/` 又取不出来，
     * 所以除了应用私有目录，再往"外部存储里看得见"的地方放一份：
     * <ol>
     *     <li>{@code files/last_crash.txt}：应用私有，应用内「崩溃日志」读它；</li>
     *     <li>{@code Android/data/<包名>/files/last_crash.txt}：不需要权限，文件管理器里能翻到；</li>
     *     <li>{@code Download/notPipeWatch/last_crash.txt}：公共目录，任何文件管理器都能直接打开；
     *         这条要写权限，没有权限就跳过，不影响前两条。</li>
     * </ol>
     */
    private static java.io.File[] crashTargets() {
        java.util.ArrayList<java.io.File> list = new java.util.ArrayList<java.io.File>();
        try {
            list.add(new java.io.File(appContext.getFilesDir(), CRASH_FILE));
        } catch (Throwable ignored) {
        }
        try {
            java.io.File ext = appContext.getExternalFilesDir(null);
            if (ext != null) list.add(new java.io.File(ext, CRASH_FILE));
        } catch (Throwable ignored) {
        }
        try {
            java.io.File downloads = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS);
            java.io.File dir = new java.io.File(downloads, "notPipeWatch");
            if (dir.isDirectory() || dir.mkdirs()) {
                list.add(new java.io.File(dir, CRASH_FILE));
            }
        } catch (Throwable ignored) {
        }
        return list.toArray(new java.io.File[0]);
    }

    /**
     * 把同一份文本写到所有可写位置。
     *
     * @param append true 追加，false 覆盖（崩溃现场要覆盖，否则越积越长）
     */
    private static void writeEverywhere(String content, boolean append) {
        for (java.io.File out : crashTargets()) {
            try {
                java.io.PrintWriter writer = new java.io.PrintWriter(
                        new java.io.OutputStreamWriter(
                                new java.io.FileOutputStream(out, append), "UTF-8"));
                writer.print(content);
                writer.flush();
                writer.close();
            } catch (Throwable ignored) {
                // 某个位置不可写（没授权/只读）就算了，其它位置继续
            }
        }
    }

    /**
     * 读出日志：按"公共目录 → 外部私有 → 应用私有"的顺序取第一份存在的。
     *
     * <p>这样应用内看到的内容，和从文件管理器打开的那份是同一份。
     */
    public static String readCrashLog() {
        java.io.File[] targets = crashTargets();
        for (int i = targets.length - 1; i >= 0; i--) {
            java.io.File file = targets[i];
            if (file == null || !file.isFile() || file.length() == 0) continue;
            try {
                java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(new java.io.FileInputStream(file), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                int lines = 0;
                while ((line = reader.readLine()) != null && lines < 400) {
                    sb.append(line).append('\n');
                    lines++;
                }
                reader.close();
                if (sb.length() > 0) return sb.toString();
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    /**
     * 读一份放在 {@code files/} 下的诊断文本（播放器的 {@code player_diag.txt} 走这条）。
     *
     * <p>先看应用私有目录，再退到 {@code Android/data} 那份；都没有就返回空串。
     */
    public static String readDiag(String name) {
        if (name == null || name.length() == 0 || appContext == null) return "";
        java.io.File[] candidates = new java.io.File[] {
                new java.io.File(appContext.getFilesDir(), name),
                appContext.getExternalFilesDir(null) == null ? null
                        : new java.io.File(appContext.getExternalFilesDir(null), name)
        };
        for (int i = candidates.length - 1; i >= 0; i--) {
            java.io.File file = candidates[i];
            if (file == null || !file.isFile() || file.length() == 0) continue;
            try {
                java.io.BufferedReader reader = new java.io.BufferedReader(
                        new java.io.InputStreamReader(new java.io.FileInputStream(file), "UTF-8"));
                StringBuilder sb = new StringBuilder();
                String line;
                int lines = 0;
                while ((line = reader.readLine()) != null && lines < 400) {
                    sb.append(line).append('\n');
                    lines++;
                }
                reader.close();
                if (sb.length() > 0) return sb.toString();
            } catch (Throwable ignored) {
            }
        }
        return "";
    }

    /**
     * 用户刚授予存储权限时调用：把现有日志补写到公共目录。
     *
     * <p>崩溃发生时往往还没授权，公共目录那条写失败被跳过；
     * 授权之后补一次，文件管理器里就能看到完整现场。
     */
    public static boolean syncToPublic() {
        if (appContext == null) return false;
        try {
            String text = readCrashLog();
            if (text == null || text.length() == 0) return false;
            java.io.File downloads = android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_DOWNLOADS);
            java.io.File dir = new java.io.File(downloads, "notPipeWatch");
            if (!dir.isDirectory() && !dir.mkdirs()) return false;
            java.io.PrintWriter writer = new java.io.PrintWriter(
                    new java.io.OutputStreamWriter(
                            new java.io.FileOutputStream(new java.io.File(dir, CRASH_FILE), false), "UTF-8"));
            writer.print(text);
            writer.flush();
            writer.close();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    /** 日志放在哪些路径上（给界面显示用）。 */
    public static String describeCrashTargets() {
        StringBuilder sb = new StringBuilder();
        for (java.io.File file : crashTargets()) {
            sb.append(file.getAbsolutePath()).append('\n');
        }
        return sb.toString();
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
        if (appContext == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("---- ").append(new java.util.Date().toString()).append(" [").append(tag).append("]\n");
        if (text != null) sb.append(text).append('\n');
        writeEverywhere(sb.toString(), true);
    }
}
