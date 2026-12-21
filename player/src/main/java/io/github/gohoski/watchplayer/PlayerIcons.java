package io.github.gohoski.watchplayer;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * 播放器用的几个小图标，全部用 Path 现画，不引矢量库也不带 png。
 *
 * <p>这样这个模块对 minSdk 14 也成立：framework 的 VectorDrawable 要 API 21，
 * 引 appcompat 又会让模块多一层依赖。
 */
final class PlayerIcons {

    static final int PLAY = 0;
    static final int PAUSE = 1;
    static final int CLOSE = 2;
    /** 返回：哔哩终端顶部那枚左箭头。 */
    static final int BACK = 3;
    /** 画面旋转 90°。 */
    static final int ROTATE = 4;
    /** 听视频（耳机）。 */
    static final int AUDIO = 5;
    /** 单个视频循环。 */
    static final int LOOP = 6;
    /** 倍速。 */
    static final int SPEED = 7;
    /** 音量加。 */
    static final int VOL_UP = 8;
    /** 音量减。 */
    static final int VOL_DOWN = 9;

    private PlayerIcons() {
    }

    static Drawable create(int kind, int color) {
        return new IconDrawable(kind, color);
    }

    private static final class IconDrawable extends Drawable {

        private final int kind;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        IconDrawable(int kind, int color) {
            this.kind = kind;
            fill.setStyle(Paint.Style.FILL);
            fill.setColor(color);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(2.4f);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setColor(color);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds == null || bounds.width() <= 0) return;

            canvas.save();
            float scale = Math.min(bounds.width(), bounds.height()) / 24f;
            canvas.translate(bounds.exactCenterX() - 12f * scale,
                    bounds.exactCenterY() - 12f * scale);
            canvas.scale(scale, scale);

            path.reset();
            switch (kind) {
                case PLAY:
                    path.moveTo(8.5f, 5.2f);
                    path.lineTo(19f, 12f);
                    path.lineTo(8.5f, 18.8f);
                    path.close();
                    canvas.drawPath(path, fill);
                    break;
                case PAUSE:
                    canvas.drawRect(8.2f, 5.2f, 11.3f, 18.8f, fill);
                    canvas.drawRect(12.7f, 5.2f, 15.8f, 18.8f, fill);
                    break;
                case CLOSE:
                    canvas.drawLine(6.5f, 6.5f, 17.5f, 17.5f, stroke);
                    canvas.drawLine(17.5f, 6.5f, 6.5f, 17.5f, stroke);
                    break;
                case BACK:
                    path.moveTo(14.5f, 5.5f);
                    path.lineTo(7.5f, 12f);
                    path.lineTo(14.5f, 18.5f);
                    canvas.drawPath(path, stroke);
                    break;
                case ROTATE:
                    // 一圈两三点的开口圆环 + 箭头，和哔哩终端"旋转"按钮同一个意思
                    path.addArc(5.5f, 5.5f, 18.5f, 18.5f, -60f, 280f);
                    canvas.drawPath(path, stroke);
                    path.reset();
                    path.moveTo(16.8f, 4.2f);
                    path.lineTo(18.9f, 7.6f);
                    path.lineTo(15.1f, 8.4f);
                    path.close();
                    canvas.drawPath(path, fill);
                    break;
                case AUDIO:
                    // 耳机：头梁 + 两只耳罩
                    path.addArc(4.8f, 5.2f, 19.2f, 17.2f, 190f, 160f);
                    canvas.drawPath(path, stroke);
                    canvas.drawRoundRect(4.8f, 12.2f, 8f, 18.4f, 1.6f, 1.6f, fill);
                    canvas.drawRoundRect(16f, 12.2f, 19.2f, 18.4f, 1.6f, 1.6f, fill);
                    break;
                case LOOP:
                    path.addArc(5.2f, 5.2f, 18.8f, 18.8f, 40f, 280f);
                    canvas.drawPath(path, stroke);
                    path.reset();
                    path.moveTo(16.6f, 3.9f);
                    path.lineTo(18.7f, 7.2f);
                    path.lineTo(14.9f, 8f);
                    path.close();
                    canvas.drawPath(path, fill);
                    break;
                case SPEED:
                    path.moveTo(5.5f, 6f);
                    path.lineTo(12.5f, 12f);
                    path.lineTo(5.5f, 18f);
                    path.close();
                    canvas.drawPath(path, fill);
                    path.reset();
                    path.moveTo(12.5f, 6f);
                    path.lineTo(19.5f, 12f);
                    path.lineTo(12.5f, 18f);
                    path.close();
                    canvas.drawPath(path, fill);
                    break;
                case VOL_UP:
                case VOL_DOWN:
                    // 喇叭本体
                    path.moveTo(5f, 9.4f);
                    path.lineTo(8.4f, 9.4f);
                    path.lineTo(12.4f, 5.6f);
                    path.lineTo(12.4f, 18.4f);
                    path.lineTo(8.4f, 14.6f);
                    path.lineTo(5f, 14.6f);
                    path.close();
                    canvas.drawPath(path, fill);
                    canvas.drawLine(15.2f, 12f, 19.4f, 12f, stroke);
                    if (kind == VOL_UP) {
                        canvas.drawLine(17.3f, 9.9f, 17.3f, 14.1f, stroke);
                    }
                    break;
                default:
                    break;
            }
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            fill.setAlpha(alpha);
            stroke.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            fill.setColorFilter(colorFilter);
            stroke.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
