package io.github.xiaowu8848.qqm3bar;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/**
 * 兜底图标：读不到 QQ 原生图标时用简单几何图形顶上，
 * 形状按 tab 的 frame 类名猜（会话=气泡 / 联系人=人形 / 频道=罗盘 / 动态=网格）。
 * 目标不是好看，是不让底栏出现空白格子。
 */
final class FallbackIcons {

    private FallbackIcons() {
    }

    static Drawable forTag(String tag) {
        String lower = tag == null ? "" : tag.toLowerCase();
        if (lower.contains("conversation")) {
            return new ShapeIcon(ShapeIcon.CHAT);
        }
        if (lower.contains("contacts")) {
            return new ShapeIcon(ShapeIcon.PERSON);
        }
        if (lower.contains("guild")) {
            return new ShapeIcon(ShapeIcon.COMPASS);
        }
        if (lower.contains("leba") || lower.contains("qzone")) {
            return new ShapeIcon(ShapeIcon.GRID);
        }
        return new ShapeIcon(ShapeIcon.DOT);
    }

    static final class ShapeIcon extends Drawable {

        static final int CHAT = 1;
        static final int PERSON = 2;
        static final int COMPASS = 3;
        static final int GRID = 4;
        static final int DOT = 5;

        private final int shape;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ShapeIcon(int shape) {
            this.shape = shape;
            paint.setColor(0xFF000000);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float w = b.width();
            float h = b.height();
            float cx = b.centerX();
            float cy = b.centerY();
            path.reset();
            switch (shape) {
                case CHAT: {
                    float r = w * 0.22f;
                    path.addRoundRect(cx - w * 0.45f, cy - h * 0.38f, cx + w * 0.45f,
                            cy + h * 0.3f, r, r, Path.Direction.CW);
                    // 气泡小尾巴
                    path.moveTo(cx - w * 0.18f, cy + h * 0.3f);
                    path.lineTo(cx - w * 0.02f, cy + h * 0.3f);
                    path.lineTo(cx - w * 0.16f, cy + h * 0.46f);
                    path.close();
                    canvas.drawPath(path, paint);
                    break;
                }
                case PERSON: {
                    canvas.drawCircle(cx, cy - h * 0.2f, w * 0.2f, paint);
                    path.addRoundRect(cx - w * 0.32f, cy + h * 0.08f, cx + w * 0.32f,
                            cy + h * 0.42f, w * 0.3f, w * 0.3f, Path.Direction.CW);
                    canvas.drawPath(path, paint);
                    break;
                }
                case COMPASS: {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(w * 0.09f);
                    canvas.drawCircle(cx, cy, w * 0.4f, paint);
                    paint.setStyle(Paint.Style.FILL);
                    path.moveTo(cx, cy - h * 0.28f);
                    path.lineTo(cx + w * 0.16f, cy);
                    path.lineTo(cx, cy + h * 0.28f);
                    path.lineTo(cx - w * 0.16f, cy);
                    path.close();
                    canvas.drawPath(path, paint);
                    break;
                }
                case GRID: {
                    float s = w * 0.19f;
                    float g = w * 0.08f;
                    for (int i = 0; i < 2; i++) {
                        for (int j = 0; j < 2; j++) {
                            float left = cx - s - g / 2 + i * (s + g);
                            float top = cy - s - g / 2 + j * (s + g);
                            path.addRoundRect(left, top, left + s, top + s,
                                    w * 0.06f, w * 0.06f, Path.Direction.CW);
                        }
                    }
                    canvas.drawPath(path, paint);
                    break;
                }
                default: {
                    canvas.drawCircle(cx, cy, w * 0.28f, paint);
                    break;
                }
            }
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
