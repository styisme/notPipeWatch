package io.github.gohoski.notpipe.offline;

/**
 * 一条离线缓存记录。
 *
 * <p>视频文件本身按 id 存在私有目录 {@code files/offline/} 下，这个对象只放展示和排序用得上的元数据，
 * 序列化进 {@code index.json}，所以字段改名要同时兼容旧索引（读取时全给了默认值）。
 */
public final class OfflineItem {

    /** 视频 id（YouTube 的 11 位 id）。 */
    public final String id;
    /** 标题。 */
    public final String title;
    /** 频道名。 */
    public final String channel;
    /** 文件大小（字节）。 */
    public final long size;
    /** 时长（毫秒），未知为 0。 */
    public final int lengthMs;
    /** 缓存完成时间。 */
    public final long addedAt;

    public OfflineItem(String id, String title, String channel, long size, int lengthMs, long addedAt) {
        this.id = id;
        this.title = title == null ? "" : title;
        this.channel = channel == null ? "" : channel;
        this.size = size;
        this.lengthMs = lengthMs;
        this.addedAt = addedAt;
    }
}
