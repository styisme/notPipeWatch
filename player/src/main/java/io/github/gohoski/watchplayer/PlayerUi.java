package io.github.gohoski.watchplayer;

/**
 * 宿主向播放器传"界面参数"的通道。
 *
 * <p>播放器是独立分发库，不读宿主的偏好设置；宿主在 startActivity 之前把当前的界面缩放
 * （densityDpi，-1 表示用系统默认）放进来，播放器的 attachBaseContext 会据此重建 Context，
 * 这样设置页里调的"界面缩放"才能连播放页一起生效。
 *
 * <p>进程内静态字段足够：播放器总是在同一进程里由宿主拉起，且写读都在主线程。
 */
public final class PlayerUi {

    private static int densityDpi = -1;

    private PlayerUi() {
    }

    /** 设置播放器要用的 densityDpi；小于 72 视为不缩放。 */
    public static void setDensityDpi(int dpi) {
        densityDpi = dpi;
    }

    public static int getDensityDpi() {
        return densityDpi;
    }
}
