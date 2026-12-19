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
 */
public class WatchList extends ListView {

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
                    return true;
                }
            }
        }
        return super.onGenericMotionEvent(event);
    }
}
