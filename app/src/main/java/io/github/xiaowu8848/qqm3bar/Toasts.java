package io.github.xiaowu8848.qqm3bar;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.widget.Toast;

/** 极简 Toast 封装，用于「模块到底有没有加载」的心跳提示。 */
final class Toasts {

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static long sLastShown;

    private Toasts() {
    }

    static void show(final Context context, final String text) {
        if (context == null) {
            return;
        }
        // 简单节流，避免反复安装时刷屏
        long now = System.currentTimeMillis();
        if (now - sLastShown < 1200) {
            return;
        }
        sLastShown = now;
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                try {
                    Toast.makeText(context.getApplicationContext(), text, Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {
                }
            }
        });
    }
}
