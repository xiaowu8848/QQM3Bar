package io.github.xiaowu8848.qqm3bar;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

import java.util.ArrayList;
import java.util.List;

/**
 * 自绘 Material Design 3 导航栏（Navigation bar）。
 *
 * <p>为什么不用 {@code BottomNavigationView}：QQ 的 resources.arsc 里查不到
 * {@code Widget.Material3.BottomNavigationView} / {@code bottomNavigationStyle} /
 * {@code colorSurfaceContainer} 任何一个名字（实测计数均为 0），Material 的样式表在宿主里
 * 已被裁剪或改名，构造该控件会落到 ThemeEnforcement 的「缺少必需 attr」异常路径。
 * 自绘没有这些问题，并且能精确对齐 M3 规格里的数值。
 *
 * <p>尺寸全部取自 M3 官方 token（material-components-android 1.14.0）：
 * 容器 80dp / 图标 24dp / 激活指示器 64x32dp（全圆角，水平外边距 4dp）/
 * 指示器与标签间距 4dp / 标签 12sp。
 */
final class M3NavBarView extends View {

    interface OnItemSelectedListener {
        void onItemSelected(int index);

        /** 返回 true 表示已消费；false 时仍会触发 {@link #onItemSelected}。 */
        boolean onItemReselected(int index);
    }

    // ── M3 token ──
    private static final float CONTAINER_HEIGHT_DP = 80f;
    private static final float ICON_SIZE_DP = 24f;
    private static final float INDICATOR_WIDTH_DP = 64f;
    private static final float INDICATOR_HEIGHT_DP = 32f;
    private static final float INDICATOR_LABEL_GAP_DP = 4f;
    private static final float LABEL_SIZE_SP = 12f;
    private static final float BADGE_SIZE_DP = 16f;
    private static final float BADGE_TEXT_SP = 10f;

    private final List<Item> items = new ArrayList<>();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Rect iconRect = new Rect();
    private final int touchSlop;
    private final float density;

    private M3Scheme scheme;
    private int selectedIndex;
    private float downX;
    private float downY;
    private boolean pressed;
    private OnItemSelectedListener listener;

    static final class Item {
        final String label;
        final Drawable icon;
        int badgeCount;

        Item(String label, Drawable icon) {
            this.label = label == null ? "" : label;
            this.icon = icon;
        }
    }

    M3NavBarView(Context context) {
        super(context);
        density = getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        setClickable(true);
        textPaint.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        textPaint.setTextSize(LABEL_SIZE_SP * getResources().getDisplayMetrics().scaledDensity);
        scheme = M3Scheme.forContext(context);
    }

    // ── 对外 API ──

    void applyScheme(M3Scheme newScheme) {
        if (newScheme == null) {
            return;
        }
        scheme = newScheme;
        invalidate();
    }

    void setOnItemSelectedListener(OnItemSelectedListener l) {
        listener = l;
    }

    int getItemCount() {
        return items.size();
    }

    String getLabel(int index) {
        return index >= 0 && index < items.size() ? items.get(index).label : "";
    }

    Drawable getIcon(int index) {
        return index >= 0 && index < items.size() ? items.get(index).icon : null;
    }

    int getSelectedIndex() {
        return selectedIndex;
    }

    void setItems(List<Item> newItems) {
        items.clear();
        if (newItems != null) {
            items.addAll(newItems);
        }
        requestLayout();
        invalidate();
    }

    void setBadgeCount(int index, int count) {
        if (index >= 0 && index < items.size()) {
            items.get(index).badgeCount = count;
            invalidate();
        }
    }

    /** 不回调监听器地设置选中项（用于从宿主同步选中态）。 */
    void setSelectedIndexSilently(int index) {
        if (index < 0 || index >= items.size() || selectedIndex == index) {
            return;
        }
        selectedIndex = index;
        invalidate();
    }

    boolean isItemEnabled(int index) {
        return index >= 0 && index < items.size();
    }

    /** 把当前选中项交给回调（通常紧跟在 {@link #setSelectedIndexSilently} 之后）。 */
    void dispatchSelection(int index) {
        if (listener != null && isItemEnabled(index)) {
            listener.onItemSelected(index);
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = resolveSize(getSuggestedMinimumWidth(), widthMeasureSpec);
        int height = resolveSize((int) dp(CONTAINER_HEIGHT_DP), heightMeasureSpec);
        setMeasuredDimension(width, height);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (scheme == null) {
            scheme = M3Scheme.forContext(getContext());
        }
        drawContainer(canvas);

        int count = items.size();
        if (count == 0) {
            return;
        }
        float itemWidth = getWidth() / (float) count;
        float iconSize = dp(ICON_SIZE_DP);
        float indicatorW = Math.min(dp(INDICATOR_WIDTH_DP), itemWidth - dp(INDICATOR_WIDTH_DP) * 0f);
        float indicatorH = dp(INDICATOR_HEIGHT_DP);
        float radius = indicatorH / 2f;
        float labelHeight = textPaint.getFontMetrics().descent - textPaint.getFontMetrics().ascent;
        float contentHeight = indicatorH + dp(INDICATOR_LABEL_GAP_DP) + labelHeight;
        float top = Math.max(0f, (getHeight() - contentHeight) / 2f);

        for (int i = 0; i < count; i++) {
            Item item = items.get(i);
            boolean active = i == selectedIndex;
            float cx = itemWidth * i + itemWidth / 2f;

            // 激活指示器：64x32 全圆角，颜色 secondaryContainer
            if (active) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(scheme.secondaryContainer);
                rect.set(cx - indicatorW / 2f, top, cx + indicatorW / 2f, top + indicatorH);
                canvas.drawRoundRect(rect, radius, radius, paint);
            }

            // 图标：选中 onSecondaryContainer，未选中 onSurfaceVariant
            if (item.icon != null) {
                float iconLeft = cx - iconSize / 2f;
                float iconTop = top + (indicatorH - iconSize) / 2f;
                iconRect.set(Math.round(iconLeft), Math.round(iconTop),
                        Math.round(iconLeft + iconSize), Math.round(iconTop + iconSize));
                int tint = active ? scheme.onSecondaryContainer : scheme.onSurfaceVariant;
                if (pressed && active) {
                    tint = M3Tones.tint(tint, 255, 0.25f);
                }
                item.icon.setColorFilter(new PorterDuffColorFilter(tint, PorterDuff.Mode.SRC_IN));
                item.icon.setBounds(iconRect);
                item.icon.draw(canvas);
            }

            // 标签
            float labelTop = top + indicatorH + dp(INDICATOR_LABEL_GAP_DP);
            textPaint.setColor(active ? scheme.onSurface : scheme.onSurfaceVariant);
            textPaint.setTextAlign(Paint.Align.CENTER);
            float baseline = labelTop - textPaint.getFontMetrics().ascent;
            canvas.drawText(ellipsize(item.label, itemWidth - dp(8)), cx, baseline, textPaint);

            if (item.badgeCount > 0) {
                drawBadge(canvas, cx + iconSize / 2f, top + (indicatorH - iconSize) / 2f,
                        item.badgeCount);
            }
        }
    }

    private void drawContainer(Canvas canvas) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(scheme.surfaceContainer);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
        // M3 elevation level2；无阴影时用一条极淡的顶边分隔线表达层次
        paint.setColor(scheme.outlineVariant);
        paint.setAlpha(60);
        canvas.drawRect(0, 0, getWidth(), dp(1f), paint);
        paint.setAlpha(255);
    }

    private void drawBadge(Canvas canvas, float iconRight, float iconTop, int count) {
        float size = dp(BADGE_SIZE_DP);
        float cx = iconRight - dp(2f);
        float cy = iconTop + dp(4f);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFB3261E); // M3 error
        canvas.drawCircle(cx, cy, size / 2f, paint);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setTextSize(BADGE_TEXT_SP * getResources().getDisplayMetrics().scaledDensity);
        String txt = count > 99 ? "99+" : String.valueOf(count);
        float baseline = cy - (textPaint.getFontMetrics().ascent + textPaint.getFontMetrics().descent) / 2f;
        canvas.drawText(txt, cx, baseline, textPaint);
        textPaint.setTextSize(LABEL_SIZE_SP * getResources().getDisplayMetrics().scaledDensity);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int count = items.size();
        if (count == 0) {
            return false;
        }
        float itemWidth = getWidth() / (float) count;
        int index = (int) Math.floor(event.getX() / itemWidth);
        if (index < 0) {
            index = 0;
        }
        if (index >= count) {
            index = count - 1;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getX();
                downY = event.getY();
                pressed = true;
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (pressed && (Math.abs(event.getX() - downX) > touchSlop
                        || Math.abs(event.getY() - downY) > touchSlop)) {
                    pressed = false;
                    invalidate();
                }
                return true;
            case MotionEvent.ACTION_UP:
                boolean wasPressed = pressed;
                pressed = false;
                invalidate();
                if (wasPressed) {
                    handleTap(index);
                }
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = false;
                invalidate();
                return true;
            default:
                return super.onTouchEvent(event);
        }
    }

    private void handleTap(int index) {
        if (listener == null) {
            return;
        }
        if (index == selectedIndex) {
            if (!listener.onItemReselected(index)) {
                listener.onItemSelected(index);
            }
            return;
        }
        selectedIndex = index;
        invalidate();
        listener.onItemSelected(index);
    }

    // ── 工具 ──

    private float dp(float value) {
        return value * density;
    }

    private String ellipsize(String text, float maxWidth) {
        if (text == null || text.isEmpty() || maxWidth <= 0) {
            return "";
        }
        if (textPaint.measureText(text) <= maxWidth) {
            return text;
        }
        int lo = 0;
        int hi = text.length();
        while (lo < hi) {
            int mid = (lo + hi + 1) / 2;
            String candidate = text.substring(0, mid) + "…";
            if (textPaint.measureText(candidate) <= maxWidth) {
                lo = mid;
            } else {
                hi = mid - 1;
            }
        }
        return lo <= 0 ? "" : text.substring(0, lo) + "…";
    }
}
