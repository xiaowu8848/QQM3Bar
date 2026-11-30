package io.github.xiaowu8848.qqm3bar;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.util.TypedValue;

/**
 * 一套 M3 色彩角色。字段命名对齐 M3 官方 token（surfaceContainer / secondaryContainer …），
 * 但全部由宿主种子色运行时推导，不读任何 style 属性 —— QQ 的 resources.arsc 里没有
 * M3 的属性表（已实测 Widget.Material3 计数为 0），读取必然失败。
 */
final class M3Scheme {

    /** M3 baseline 紫色，作为最后兜底。 */
    static final int FALLBACK_SEED = 0xFF6750A4;

    final int seed;
    final boolean dark;

    final int surfaceContainer;
    final int onSurface;
    final int onSurfaceVariant;
    final int secondaryContainer;
    final int onSecondaryContainer;
    final int outlineVariant;

    private M3Scheme(int seed, boolean dark) {
        this.seed = seed;
        this.dark = dark;
        if (dark) {
            surfaceContainer = M3Tones.shade(M3Tones.tone(seed, 82), 0.90f);
            onSurface = 0xFFE6E0E9;
            onSurfaceVariant = 0xFFCAC4D0;
            secondaryContainer = M3Tones.tone(seed, 30);
            onSecondaryContainer = M3Tones.tint(seed, 255, 0.80f);
            outlineVariant = 0xFF49454F;
        } else {
            surfaceContainer = M3Tones.tint(M3Tones.tone(seed, 80), 255, 0.90f);
            onSurface = 0xFF1D1B20;
            onSurfaceVariant = 0xFF49454F;
            secondaryContainer = M3Tones.tone(seed, 90);
            onSecondaryContainer = M3Tones.tone(seed, 25);
            outlineVariant = 0xFFCAC4D0;
        }
    }

    static M3Scheme forContext(Context ctx) {
        return new M3Scheme(seedOf(ctx), isDarkTheme(ctx));
    }

    /** 取宿主主题 accent；取不到再退 colorPrimary；仍取不到用 M3 baseline。 */
    private static int seedOf(Context ctx) {
        for (int attr : new int[]{android.R.attr.colorAccent, android.R.attr.colorPrimary}) {
            try {
                TypedValue tv = new TypedValue();
                if (ctx.getTheme().resolveAttribute(attr, tv, true)) {
                    int color = tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                            && tv.type <= TypedValue.TYPE_LAST_COLOR_INT
                            ? tv.data : 0;
                    if (color == 0 && tv.resourceId != 0) {
                        color = ctx.getResources().getColor(tv.resourceId);
                    }
                    if (Color.alpha(color) != 0) {
                        return color;
                    }
                }
            } catch (Throwable ignored) {
                // 主题里没有这个属性，继续下一个
            }
        }
        return FALLBACK_SEED;
    }

    private static boolean isDarkTheme(Context ctx) {
        int mode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        if (mode == Configuration.UI_MODE_NIGHT_YES) {
            return true;
        }
        if (mode == Configuration.UI_MODE_NIGHT_NO) {
            return false;
        }
        // 宿主没声明 night 时按背景亮度判断
        try {
            TypedValue tv = new TypedValue();
            if (ctx.getTheme().resolveAttribute(android.R.attr.windowBackground, tv, true)
                    && tv.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && tv.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return !M3Tones.isLight(tv.data);
            }
        } catch (Throwable ignored) {
        }
        return false;
    }
}
