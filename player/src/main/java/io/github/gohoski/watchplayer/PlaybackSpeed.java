package io.github.gohoski.watchplayer;

import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.os.Build;

/**
 * 倍速播放的兼容层。
 *
 * <p>单独成类的原因：{@link PlaybackParams} 是 API 23 才有的类，
 * 如果直接写在 {@link PlayerControls} 方法体里，跑在 Android 5.x 及更早的
 * 手表上可能在校验阶段就抛 VerifyError。放进独立类后，只有真正调用时
 * 才会加载这个类，14–22 的机器永远走不到这里。
 */
final class PlaybackSpeed {

    private PlaybackSpeed() {
    }

    static boolean supported() {
        return Build.VERSION.SDK_INT >= 23;
    }

    static void apply(MediaPlayer player, float speed) {
        if (player == null || !supported()) return;
        try {
            PlaybackParams params = player.getPlaybackParams();
            params.setSpeed(speed);
            player.setPlaybackParams(params);
        } catch (Exception ignored) {
            // 部分机型 / 部分流不支持变速，保持原速即可
        }
    }
}
