package io.github.gohoski.notpipe.offline;

import android.content.Context;
import android.os.Build;
import android.os.StatFs;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import cc.nnproject.json.JSON;
import cc.nnproject.json.JSONArray;
import cc.nnproject.json.JSONObject;
import io.github.gohoski.notpipe.api.Manager;
import io.github.gohoski.notpipe.api.VideoStream;
import io.github.gohoski.notpipe.config.Config;
import io.github.gohoski.notpipe.config.ConfigManager;
import io.github.gohoski.notpipe.http.HttpClient;

/**
 * 离线缓存：把一路视频下载到应用私有目录，之后完全不联网也能看。
 *
 * <p>和播放时那份缓存（{@code VideoStorage}）刻意分开：那个目录会被"清理缓存"和自动清理一键删掉，
 * 而用户主动缓存的视频不该被顺手清空，所以这里单独放 {@code files/offline/}，只有本页的删除动作会动它。
 *
 * <p>索引是一个小 JSON（{@code index.json}），每次增删整体重写——条目数量级是几十到几百，
 * 比每次解析数据库省事，也不会因为手改文件之外的意外留下半条记录。读取时会校验文件是否还在，
 * 文件被系统或用户删掉就顺手把索引里的死条目清掉。
 */
public final class OfflineCache {

    private static final String TAG = "OfflineCache";

    /** 私有目录名。 */
    private static final String DIR = "offline";
    /** 索引文件名。 */
    private static final String INDEX = "index.json";

    /** 下载前要求的最小剩余空间，太小的话传一半就写失败了。 */
    private static final long MIN_FREE_BYTES = 48L * 1024L * 1024L;

    /** 正在下载的任务，用来支持"取消"。 */
    private static final Set<String> CANCELLED = Collections.synchronizedSet(new HashSet<String>());
    /** 正在下载的任务 id，避免同一个视频被点两次起两路下载。 */
    private static final Set<String> RUNNING = Collections.synchronizedSet(new HashSet<String>());

    private OfflineCache() {
    }

    /** 下载进度回调；{@code total} 为 -1 表示服务端没给长度。 */
    public interface ProgressListener {
        void onProgress(long done, long total);
    }

    // ---------------------------------------------------------------- 目录与索引

    private static File dir(Context context) {
        File d = new File(context.getFilesDir(), DIR);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    /** 某个视频对应的本地文件（可能还不存在）。 */
    public static File fileFor(Context context, String id) {
        return new File(dir(context), id + ".mp4");
    }

    /** 是否已经有完整可用的离线文件。 */
    public static boolean has(Context context, String id) {
        if (id == null) return false;
        File f = fileFor(context, id);
        return f.exists() && f.length() > 0;
    }

    private static File indexFile(Context context) {
        return new File(dir(context), INDEX);
    }

    /** 当前所有离线条目，按缓存时间从新到旧。 */
    public static List<OfflineItem> list(Context context) {
        List<OfflineItem> out = new ArrayList<OfflineItem>();
        File index = indexFile(context);
        if (!index.exists()) return out;

        String text = readAll(index);
        if (text == null || text.length() == 0) return out;

        boolean dirty = false;
        try {
            JSONArray array = JSON.getArray(text);
            for (int i = 0; i < array.size(); i++) {
                JSONObject o = array.getObject(i);
                if (o == null) continue;
                String id = o.getString("id", null);
                if (id == null || id.length() == 0) continue;
                File f = fileFor(context, id);
                if (!f.exists() || f.length() == 0) {
                    // 文件没了，索引里的这条也没意义，读的时候就顺手清掉
                    dirty = true;
                    continue;
                }
                out.add(new OfflineItem(id,
                        o.getString("title", ""),
                        o.getString("channel", ""),
                        o.getLong("size", f.length()),
                        o.getInt("length", 0),
                        o.getLong("at", f.lastModified())));
            }
        } catch (Throwable t) {
            Log.w(TAG, "index broken, ignored: " + t.getClass().getSimpleName());
            return out;
        }
        if (dirty) save(context, out);
        sortNewestFirst(out);
        return out;
    }

    private static void sortNewestFirst(List<OfflineItem> items) {
        Collections.sort(items, new Comparator<OfflineItem>() {
            @Override
            public int compare(OfflineItem a, OfflineItem b) {
                if (a.addedAt == b.addedAt) return 0;
                return a.addedAt > b.addedAt ? -1 : 1;
            }
        });
    }

    private static void save(Context context, List<OfflineItem> items) {
        JSONArray array = new JSONArray();
        for (OfflineItem item : items) {
            JSONObject o = new JSONObject();
            o.put("id", item.id);
            o.put("title", item.title);
            o.put("channel", item.channel);
            o.put("size", item.size);
            o.put("length", item.lengthMs);
            o.put("at", item.addedAt);
            array.add(o);
        }
        writeAll(indexFile(context), array.build());
    }

    private static void add(Context context, OfflineItem item) {
        List<OfflineItem> items = list(context);
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).id.equals(item.id)) items.remove(i);
        }
        items.add(item);
        save(context, items);
    }

    /** 删掉一条（含文件）。返回删掉的字节数。 */
    public static long remove(Context context, String id) {
        if (id == null) return 0L;
        long freed = 0L;
        File f = fileFor(context, id);
        if (f.exists()) {
            freed = f.length();
            if (!f.delete()) Log.w(TAG, "delete failed: " + f.getName());
        }
        List<OfflineItem> items = list(context);
        for (int i = items.size() - 1; i >= 0; i--) {
            if (items.get(i).id.equals(id)) items.remove(i);
        }
        save(context, items);
        return freed;
    }

    /** 全部删掉，返回释放的字节数。 */
    public static long removeAll(Context context) {
        List<OfflineItem> items = list(context);
        long freed = 0L;
        for (OfflineItem item : items) freed += remove(context, item.id);
        // 索引之外可能还有 .part 残留
        File d = dir(context);
        File[] left = d.listFiles();
        if (left != null) {
            for (File f : left) {
                if (f.getName().endsWith(".part")) f.delete();
            }
        }
        return freed;
    }

    /** 已占用空间。 */
    public static long usedBytes(Context context) {
        long total = 0L;
        for (OfflineItem item : list(context)) total += item.size;
        return total;
    }

    // ---------------------------------------------------------------- 下载

    public static boolean isRunning(String id) {
        return id != null && RUNNING.contains(id);
    }

    /** 取消某个正在下载的任务（下载线程会在下一个进度回调里退出并清掉半截文件）。 */
    public static void cancel(String id) {
        if (id != null) CANCELLED.add(id);
    }

    /** 剩余空间够不够再放一个 {@code expectedBytes} 大小的文件。 */
    public static boolean hasFreeSpace(Context context, long expectedBytes) {
        long available = availableBytes(context);
        long need = Math.max(MIN_FREE_BYTES, expectedBytes > 0 ? expectedBytes + MIN_FREE_BYTES : 0L);
        return available <= 0 || available > need;
    }

    private static long availableBytes(Context context) {
        try {
            StatFs stat = new StatFs(dir(context).getAbsolutePath());
            if (Build.VERSION.SDK_INT >= 18) return stat.getAvailableBytes();
            return (long) stat.getAvailableBlocks() * (long) stat.getBlockSize();
        } catch (Throwable t) {
            return -1L;
        }
    }

    /**
     * 解析出可下载地址并落盘，成功后写进索引。
     *
     * <p>先写 {@code .part}，完成后再改名，这样中途断网/退出不会留下一个"看起来能播"的坏文件。
     *
     * @throws IOException 解析地址失败、空间不足或写文件失败
     */
    public static File download(Context context, String id, String title, String channel,
                                int lengthMs, ProgressListener listener) throws IOException {
        if (id == null || id.length() == 0) throw new IOException("empty id");
        if (RUNNING.contains(id)) throw new IOException("already running");

        File target = fileFor(context, id);
        if (target.exists() && target.length() > 0) {
            return target;
        }

        if (!hasFreeSpace(context, 0L)) {
            throw new IOException("no space");
        }

        RUNNING.add(id);
        CANCELLED.remove(id);
        File part = new File(target.getAbsolutePath() + ".part");
        if (part.exists()) part.delete();

        try {
            Config config = ConfigManager.getInstance().getConfig();
            String quality = config.getPreferredQuality();
            if (quality == null || quality.length() == 0) quality = "360";

            int timeout = lengthMs > 0 && lengthMs < 1800 ? 180000 : 600000;
            String url;
            try {
                url = Manager.getInstance().getVideoUrl(id, quality, timeout, new VideoStream[1]);
            } catch (IOException e) {
                throw e;
            } catch (Throwable t) {
                throw new IOException("resolve stream: " + t.getClass().getSimpleName());
            }
            if (url == null || url.length() == 0) throw new IOException("no stream url");

            final ProgressListener ui = listener;
            HttpClient.downloadToFile(url, part.getAbsolutePath(), timeout,
                    new HttpClient.DownloadProgressListener() {
                        @Override
                        public boolean onProgress(long bytesDownloaded, long totalBytes) {
                            if (CANCELLED.contains(id)) return false;
                            if (ui != null) ui.onProgress(bytesDownloaded, totalBytes);
                            return true;
                        }
                    });

            if (CANCELLED.contains(id)) {
                part.delete();
                throw new IOException("cancelled");
            }
            if (!part.exists() || part.length() == 0) {
                part.delete();
                throw new IOException("empty file");
            }
            if (target.exists()) target.delete();
            if (!part.renameTo(target)) {
                // 某些文件系统上跨目录改名会失败，退化成拷贝
                copy(part, target);
                part.delete();
            }

            add(context, new OfflineItem(id, title, channel, target.length(), lengthMs,
                    System.currentTimeMillis()));
            Log.i(TAG, "cached " + id + " (" + target.length() + " bytes)");
            return target;
        } finally {
            RUNNING.remove(id);
            CANCELLED.remove(id);
        }
    }

    // ---------------------------------------------------------------- 小工具

    private static void copy(File from, File to) throws IOException {
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(from);
            out = new FileOutputStream(to);
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        } finally {
            closeQuietly(in);
            closeQuietly(out);
        }
    }

    private static String readAll(File file) {
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        } catch (Throwable t) {
            return null;
        } finally {
            closeQuietly(in);
        }
    }

    private static void writeAll(File file, String text) {
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(file);
            out.write(text.getBytes("UTF-8"));
            out.flush();
        } catch (Throwable t) {
            Log.w(TAG, "write index failed: " + t.getClass().getSimpleName());
        } finally {
            closeQuietly(out);
        }
    }

    private static void closeQuietly(java.io.Closeable c) {
        if (c == null) return;
        try {
            c.close();
        } catch (Throwable ignored) {
        }
    }
}
