package io.github.xiaowu8848.qqm3bar;

import android.util.Log;

import de.robv.android.xposed.XposedBridge;

/** 同时写 XposedBridge（LSPosed 日志）与 logcat，方便排查。 */
final class Logger {

    private static final String TAG = "QQM3Bar";

    private Logger() {
    }

    static void i(String message) {
        try {
            XposedBridge.log("[" + TAG + "] " + message);
        } catch (Throwable ignored) {
        }
        Log.i(TAG, message == null ? "null" : message);
    }

    static void e(String message, Throwable t) {
        String full = message + ": " + t;
        try {
            XposedBridge.log("[" + TAG + "] " + full);
            XposedBridge.log(t);
        } catch (Throwable ignored) {
        }
        Log.e(TAG, full, t);
    }
}
