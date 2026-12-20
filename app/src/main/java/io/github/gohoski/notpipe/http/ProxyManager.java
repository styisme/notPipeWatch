package io.github.gohoski.notpipe.http;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;

import io.github.gohoski.notpipe.NotPipe;

/**
 * 全局 HTTP 代理：所有出站请求先经过它。
 *
 * <p>覆盖三处网络：API 请求与下载（{@link HttpClient}）、封面图（{@code ImageLoader}）、
 * 播放器的流（通过 Intent 把地址传给播放库，由 ijk 的 {@code http_proxy} 选项生效）。
 *
 * <p>只支持 HTTP 代理：HTTPS 目标由 Java 与 ffmpeg 各自用 CONNECT 打隧道，常见的手表代理
 * （v2ray、clash 的 http 入站、局域网里的中转）都是这个形态。SOCKS 需要额外的握手实现，
 * 两套栈（Java / ffmpeg）都得改，暂不引入。
 *
 * <p>配置每读一次都直接问 SharedPreferences——它本身就有内存缓存，这点开销可以忽略，
 * 但换来的是"改完立刻生效"，不用重启应用，也不用维护一份可能过期的静态副本。
 */
public final class ProxyManager {

    /** 偏好文件名。 */
    public static final String PREFS = "notpipe_proxy";
    private static final String KEY_ENABLED = "proxy_enabled";
    private static final String KEY_HOST = "proxy_host";
    private static final String KEY_PORT = "proxy_port";

    /** 默认端口：跟常见 HTTP 代理一致。 */
    public static final int DEFAULT_PORT = 7890;

    private ProxyManager() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    // ---------------------------------------------------------------- 读写配置

    public static boolean isEnabled(Context context) {
        return prefs(context).getBoolean(KEY_ENABLED, false);
    }

    public static void setEnabled(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
    }

    /** 用户填的服务器地址，可能带了 {@code http://} 前缀或 {@code host:port}。 */
    public static String getRawHost(Context context) {
        return prefs(context).getString(KEY_HOST, "");
    }

    public static void setHost(Context context, String host) {
        prefs(context).edit().putString(KEY_HOST, host == null ? "" : host.trim()).apply();
    }

    public static int getPort(Context context) {
        return prefs(context).getInt(KEY_PORT, DEFAULT_PORT);
    }

    public static void setPort(Context context, int port) {
        if (port <= 0 || port > 65535) port = DEFAULT_PORT;
        prefs(context).edit().putInt(KEY_PORT, port).apply();
    }

    /** 存一行 "服务器 / 端口"，设置页一次写两项。 */
    public static void save(Context context, boolean enabled, String rawHost, int port) {
        if (port <= 0 || port > 65535) port = DEFAULT_PORT;
        prefs(context).edit()
                .putBoolean(KEY_ENABLED, enabled)
                .putString(KEY_HOST, rawHost == null ? "" : rawHost.trim())
                .putInt(KEY_PORT, port)
                .apply();
    }

    // ---------------------------------------------------------------- 解析

    /**
     * 把用户输入整理成纯主机名。
     *
     * <p>接受这几种写法：{@code 127.0.0.1}、{@code http://127.0.0.1}、{@code 127.0.0.1:7890}
     * （带端口时端口会被 {@link #resolvePort} 用上）。
     */
    public static String resolveHost(Context context) {
        String raw = getRawHost(context);
        if (TextUtils.isEmpty(raw)) return null;
        String host = raw.trim();
        int scheme = host.indexOf("://");
        if (scheme >= 0) host = host.substring(scheme + 3);
        int slash = host.indexOf('/');
        if (slash >= 0) host = host.substring(0, slash);
        int colon = host.lastIndexOf(':');
        if (colon > 0 && host.indexOf('[') < 0) host = host.substring(0, colon);
        host = host.trim();
        return host.length() == 0 ? null : host;
    }

    /** 端口优先取输入里写的，其次取设置项，最后用默认值。 */
    public static int resolvePort(Context context) {
        String raw = getRawHost(context);
        if (!TextUtils.isEmpty(raw)) {
            String host = raw.trim();
            int scheme = host.indexOf("://");
            if (scheme >= 0) host = host.substring(scheme + 3);
            int slash = host.indexOf('/');
            if (slash >= 0) host = host.substring(0, slash);
            int colon = host.lastIndexOf(':');
            if (colon > 0 && host.indexOf('[') < 0) {
                try {
                    int port = Integer.parseInt(host.substring(colon + 1).trim());
                    if (port > 0 && port <= 65535) return port;
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return getPort(context);
    }

    /** 代理能不能用：开了 + 填了主机。 */
    public static boolean isUsable(Context context) {
        return isEnabled(context) && resolveHost(context) != null;
    }

    /** 给 {@link URL#openConnection(Proxy)} 用的代理对象；没配或没开则返回 null（= 直连）。 */
    public static Proxy asJavaProxy(Context context) {
        if (!isUsable(context)) return null;
        try {
            return new Proxy(Proxy.Type.HTTP,
                    new InetSocketAddress(resolveHost(context), resolvePort(context)));
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 打开连接：配了代理就走代理，否则直连。
     *
     * <p>统一从这里开连接，是为了不让某条漏网请求绕过代理（这也是"先经过代理"的全部意思）。
     */
    public static URLConnection open(URL url) throws IOException {
        android.content.Context ctx = NotPipe.getAppContext();
        Proxy proxy = ctx != null ? asJavaProxy(ctx) : null;
        return proxy != null ? url.openConnection(proxy) : url.openConnection();
    }

    /** 给播放器传的地址，形如 {@code 127.0.0.1:7890}；没配返回 null。 */
    public static String playerProxyAddress(Context context) {
        if (!isUsable(context)) return null;
        return resolveHost(context) + ":" + resolvePort(context);
    }
}
