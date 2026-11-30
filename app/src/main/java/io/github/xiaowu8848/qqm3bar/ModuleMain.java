package io.github.xiaowu8848.qqm3bar;

import android.app.Application;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/**
 * 模块入口。LSPatch / LSPosed 通过 assets/xposed_init 找到本类。
 */
public final class ModuleMain implements IXposedHookLoadPackage, IXposedHookZygoteInit {

    private static final String PKG_QQ = "com.tencent.mobileqq";
    private static final String PKG_TIM = "com.tencent.tim";

    @Override
    public void initZygote(StartupParam startupParam) {
        log("initZygote, modulePath=" + startupParam.modulePath);
    }

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if (lpparam == null || lpparam.packageName == null) {
            return;
        }
        boolean target = PKG_QQ.equals(lpparam.packageName) || PKG_TIM.equals(lpparam.packageName);
        if (!target) {
            return;
        }
        // 首页只在主进程渲染
        boolean mainProcess = lpparam.packageName.equals(lpparam.processName);
        log("handleLoadPackage pkg=" + lpparam.packageName + " process=" + lpparam.processName
                + " main=" + mainProcess);
        if (!mainProcess) {
            return;
        }
        try {
            TabBarHook.install(lpparam.classLoader);
        } catch (Throwable t) {
            log("install 抛出异常: " + t);
        }
    }

    private static void log(String message) {
        try {
            XposedBridge.log("[QQM3Bar] " + message);
        } catch (Throwable ignored) {
        }
    }

    @SuppressWarnings("unused")
    private static void unused(Application app) {
    }
}
