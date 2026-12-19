package io.github.gohoski.notpipe.ui.watch;

import android.content.Context;
import android.os.Build;
import android.util.AttributeSet;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.ListView;

import androidx.core.view.ViewConfigurationCompat;

import io.github.gohoski.notpipe.watch.WatchPrefs;

/**
 * 表冠滚动的列表：思路来自哔哩终端的 RotaryScrollView / RotaryRecyclerView，
 * 这里落到 ListView 上（notPipe 的适配器都是 ListAdapter）。
 *
 * <p>滚轮效果与触感走手表 UI 库（{@code org.uikit}）：
 * 缩放/透明度曲线见 {@link WatchWheel}（与 {@code UikitUi.applyWheelEffect} 同一组常量），
 * 表冠每一格给一次轻震，节流 50ms，与 {@code WearHardwareUtils.bindRotaryEncoder} 一致。
 */
public class WatchList extends ListView {

    /** 上一次轻震的时间，和库里的节流保持一致。 */
    private static long sLastHapticTime = 0L;

    public WatchList(Context context) {
        super(context);
        init();
    }

    public WatchList(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        setVerticalScrollBarEnabled(false);
        setClipToPadding(false);
        setSelector(new android.graphics.drawable.ColorDrawable(0x00000000));
        setDivider(null);
        setDividerHeight(0);
        post(new Runnable() {
            @Override
            public void run() {
                WatchWheel.apply(WatchList.this);
            }
        });
    }

    @Override
    public boolean onGenericMotionEvent(MotionEvent event) {
        if (Build.VERSION.SDK_INT >= 18 && event.getAction() == MotionEvent.ACTION_SCROLL) {
            boolean fromRotary = false;
            try {
                fromRotary = event.isFromSource(InputDevice.SOURCE_ROTARY_ENCODER);
            } catch (Exception ignored) {
            }
            if (fromRotary) {
                float multiple = WatchPrefs.crownStep();
                if (multiple <= 0f) multiple = 3f;
                float axis = event.getAxisValue(MotionEvent.AXIS_SCROLL);
                int distance = Math.round(-axis
                        * ViewConfigurationCompat.getScaledVerticalScrollFactor(
                        ViewConfiguration.get(getContext()), getContext()) * multiple);
                if (distance != 0) {
                    smoothScrollBy(distance, 80);
                    hapticTick();
                    return true;
                }
            }
        }
        return super.onGenericMotionEvent(event);
    }

    @Override
    protected void onScrollChanged(int l, int t, int oldl, int oldt) {
        super.onScrollChanged(l, t, oldl, oldt);
        WatchWheel.apply(this);
    }

    /** 表冠每格一次轻震（库的 HAPTIC_LIGHT），50ms 内不重复触发。 */
    private void hapticTick() {
        long now = System.currentTimeMillis();
        if (now - sLastHapticTime < 50) return;
        sLastHapticTime = now;
        try {
            org.uikit.WearHardwareUtils.vibrate(getContext(),
                    org.uikit.WearHardwareUtils.HAPTIC_LIGHT);
        } catch (Throwable ignored) {
        }
    }
}
