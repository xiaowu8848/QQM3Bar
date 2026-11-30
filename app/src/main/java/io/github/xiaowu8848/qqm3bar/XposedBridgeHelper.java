package io.github.xiaowu8848.qqm3bar;

import java.lang.reflect.Method;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;

/** 对宿主类对象装 hook 的小封装（这类 hook 不经过 XposedHelpers 的类加载器校验）。 */
final class XposedBridgeHelper {

    private XposedBridgeHelper() {
    }

    static void hookAfter(final Method method, final XC_MethodHook callback) {
        if (method == null) {
            return;
        }
        try {
            method.setAccessible(true);
        } catch (Throwable ignored) {
        }
        XposedBridge.hookMethod(method, callback);
    }
}
