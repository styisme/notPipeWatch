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
