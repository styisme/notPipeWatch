package io.github.gohoski.notpipe.watch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.view.View;

import java.util.Calendar;

/**
 * 顶栏上的小字时钟：只画 HH:mm，整分钟刷新一次。
 *
 * <p>不用 TextClock 是为了两件事：老系统（API 14）也能跑，
 * 以及在白色文字下自己控制字号与字间距。
 */
public class WatchClockView extends View {

    private static final long TICK_MS = 30_000L;

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private String current = "";

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            refresh();
            ticker.postDelayed(this, TICK_MS);
        }
    };

    public WatchClockView(Context context) {
        this(context, null);
    }

    public WatchClockView(Context context, AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public WatchClockView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        textPaint.setColor(0xFFEBE0E2);
        textPaint.setTextSize(spToPx(12f));
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setFakeBoldText(false);
        current = formatNow();
    }

    private float spToPx(float sp) {
        return sp * getResources().getDisplayMetrics().scaledDensity;
    }

    private static String formatNow() {
        Calendar now = Calendar.getInstance();
        int hour = now.get(Calendar.HOUR_OF_DAY);
        int minute = now.get(Calendar.MINUTE);
        StringBuilder sb = new StringBuilder(5);
        if (hour < 10) sb.append('0');
        sb.append(hour).append(':');
        if (minute < 10) sb.append('0');
        sb.append(minute);
        return sb.toString();
    }

    private void refresh() {
        String next = formatNow();
        if (!next.equals(current)) {
            current = next;
            requestLayout();
            invalidate();
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        current = formatNow();
        ticker.removeCallbacks(tick);
        ticker.postDelayed(tick, TICK_MS);
    }

    @Override
    protected void onDetachedFromWindow() {
        ticker.removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        float width = textPaint.measureText("00:00");
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        int height = (int) Math.ceil(fm.descent - fm.ascent);
        setMeasuredDimension(
                resolveSize((int) Math.ceil(width) + getPaddingLeft() + getPaddingRight(), widthMeasureSpec),
                resolveSize(height + getPaddingTop() + getPaddingBottom(), heightMeasureSpec));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        float baseline = getHeight() / 2f - (fm.ascent + fm.descent) / 2f;
        canvas.drawText(current, getWidth() - getPaddingRight(), baseline, textPaint);
    }
}
