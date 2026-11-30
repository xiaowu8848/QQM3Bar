package io.github.xiaowu8848.qqm3bar;

import android.content.Context;
import android.graphics.Color;

/**
 * M3 色调工具：把宿主主题的一个种子色（QQ 的 accent）展开成一套 M3 色彩角色。
 *
 * <p>为什么不用 android.R.color.system_accent1_* 判断动态取色：
 * 那批系统色资源从 Android 12（API 31）才有，而 QQ 的 minSdk 是 23，
 * 本机测试机是 API 28，取不到就只能回落到 baseline。
 * 所以这里统一用「种子色 + 色调插值」实现，任何 API 等级都成立。
 */
final class M3Tones {

    private M3Tones() {
    }

    static int clamp(int v) {
        return v < 0 ? 0 : (v > 255 ? 255 : v);
    }

    /** 把 c 混向 white，amount=0 返回 c，amount=1 返回白。 */
    static int tint(int c, int white, float amount) {
        amount = Math.max(0f, Math.min(1f, amount));
        int r = clamp(Math.round(Color.red(c) + (255 - Color.red(c)) * amount * (white / 255f)));
        int g = clamp(Math.round(Color.green(c) + (255 - Color.green(c)) * amount * (white / 255f)));
        int b = clamp(Math.round(Color.blue(c) + (255 - Color.blue(c)) * amount * (white / 255f)));
        return Color.argb(255, r, g, b);
    }

    /** 把 c 混向 black。 */
    static int shade(int c, float amount) {
        amount = Math.max(0f, Math.min(1f, amount));
        return Color.argb(255,
                clamp(Math.round(Color.red(c) * (1f - amount))),
                clamp(Math.round(Color.green(c) * (1f - amount))),
                clamp(Math.round(Color.blue(c) * (1f - amount))));
    }

    /**
     * 近似 M3 色调：tone 0=纯黑, 50=原色, 100=纯白。
     * 用于把一个品牌色映射到 indicator/强调色所需的明度。
     */
    static int tone(int c, int tone) {
        if (tone >= 50) {
            return tint(c, 255, (tone - 50) / 50f * 0.92f);
        }
        return shade(c, (50 - tone) / 50f * 0.9f);
    }

    static float luminance(int color) {
        return (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f;
    }

    static boolean isLight(int color) {
        return luminance(color) >= 0.5f;
    }
}
