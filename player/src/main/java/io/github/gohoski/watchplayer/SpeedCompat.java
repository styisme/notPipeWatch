package io.github.gohoski.watchplayer;

import android.media.MediaPlayer;
import android.os.Build;

/**
 * 倍速兼容层：{@code PlaybackParams} 是 API 23 才有的类，直接写在别的类里会让
 * 低版本设备在类校验阶段抛 {@code VerifyError}，所以单独放一个类隔离。
 */
final class SpeedCompat {

    private SpeedCompat() {
    }

    /** API 23 以下返回 false，表示系统解码这条路设不了倍速。 */
    static boolean apply(MediaPlayer player, float speed) {
        if (player == null) return false;
        if (Build.VERSION.SDK_INT < 23) return false;
        try {
            player.setPlaybackParams(player.getPlaybackParams().setSpeed(speed));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
