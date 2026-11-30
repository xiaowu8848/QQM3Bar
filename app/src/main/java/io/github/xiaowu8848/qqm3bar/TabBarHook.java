package io.github.xiaowu8848.qqm3bar;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.WindowInsets;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/**
 * 把 QQ 主界面底部导航栏替换为 M3 导航栏。
 *
 * <p>结构（QQ 9.2.5，实测 {@code r/i/feu.xml}）：
 * <pre>
 * TabFrameLayout
 * └─ DragFrameLayout
 *    ├─ ViewPager2
 *    ├─ QQBlurViewWrapper     (54dp，底栏毛玻璃底板)
 *    └─ QQTabLayout           (原生底栏)
 * </pre>
 *
 * <p>做法参考 QFun 的液态玻璃底栏（同样开源）：
 * <ol>
 *   <li>装 {@code TabFrameLayout} 里唯一的 {@code void xx(int)} 重建方法，切 tab 时回调；</li>
 *   <li>从 adapter 的 bean list 读 tab tag（{@code bean.getTag()} 是 frame 类全名）；</li>
 *   <li>原生 QQTabLayout 和同父的 QQBlurViewWrapper 压成 GONE 并持续压制；</li>
 *   <li>把自绘 M3 栏以 Gravity.BOTTOM 加进 DragFrameLayout；</li>
 *   <li>点击走 {@code QQTabLayout.setCurrentTab(int)}，选中态由
 *       {@code FrameFragment.onTabChanged(String)} 回同步。</li>
 * </ol>
 */
final class TabBarHook {

    private static final String CLS_TAB_FRAME_LAYOUT = "com.tencent.mobileqq.tab.TabFrameLayout";
    private static final String CLS_QQ_TAB_LAYOUT = "com.tencent.mobileqq.widget.QQTabLayout";
    private static final String CLS_BLUR_WRAPPER = "com.tencent.qui.quiblurview.QQBlurViewWrapper";
    private static final String CLS_FRAME_FRAGMENT = "com.tencent.mobileqq.app.FrameFragment";
    private static final String CLS_BASE_ACTIVITY = "com.tencent.mobileqq.app.BaseActivity";

    private static final String VIEW_TAG = "qqm3bar_navigation";

    private static final float BAR_HEIGHT_DP = 80f;

    private static final Map<View, Boolean> GUARDED = new WeakHashMap<>();
    private static final List<String> TAB_TAGS = new ArrayList<>();
    private static final List<View> NATIVE_ITEMS = new ArrayList<>();

    private static WeakReference<M3NavBarView> sBar = new WeakReference<>(null);
    private static WeakReference<ViewGroup> sHost = new WeakReference<>(null);
    private static WeakReference<Object> sTabFrameLayout = new WeakReference<>(null);

    private static ClassLoader sLoader;

    private TabBarHook() {
    }

    static void install(ClassLoader loader) {
        sLoader = loader;
        Logger.i("install");

        hookApplicationCreate();
    }

    /**
     * 只在 Application.onCreate 之后动手：QQ 的进程预热阶段 classloader 还没完全就绪，
     * 太早找类容易拿到 null。
     */
    private static void hookApplicationCreate() {
        try {
            Class<?> appClass = XposedHelpers.findClass("android.app.Application", sLoader);
            XposedHelpers.findAndHookMethod(appClass, "onCreate", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        hookHost(((android.app.Application) param.thisObject).getClassLoader());
                    } catch (Throwable t) {
                        Logger.e("hookHost 失败", t);
                    }
                }
            });
            Logger.i("Application.onCreate hook 已装");
        } catch (Throwable t) {
            Logger.e("hook Application.onCreate 失败", t);
        }
    }

    private static void hookHost(ClassLoader loader) {
        sLoader = loader;
        Class<?> tabFrameLayout = findClass(CLS_TAB_FRAME_LAYOUT);
        if (tabFrameLayout == null) {
            Logger.i(CLS_TAB_FRAME_LAYOUT + " 不存在，可能不是 QQ 主进程");
            return;
        }
        Logger.i("找到 " + CLS_TAB_FRAME_LAYOUT);

        // 1. 底栏重建方法：void + int
        try {
            final Method rebuild = findRebuildMethod(tabFrameLayout);
            if (rebuild == null) {
                Logger.i("TabFrameLayout 的 void(int) 重建方法没找到");
            } else {
                Logger.i("底栏重建方法 = " + rebuild.getName() + "(int)");
                XposedBridgeHelper.hookAfter(rebuild, new XC_MethodHook() {
                    @Override
                    protected void afterHookedMethod(MethodHookParam param) {
                        try {
                            onRebuild(param.thisObject);
                        } catch (Throwable t) {
                            Logger.e("onRebuild", t);
                        }
                    }
                });
            }
        } catch (Throwable t) {
            Logger.e("装底栏重建 hook 失败", t);
        }

        // 2. 切 tab 回调
        try {
            Class<?> fragment = findClass(CLS_FRAME_FRAGMENT);
            if (fragment != null) {
                XposedBridgeHelper.hookAfter(
                        fragment.getDeclaredMethod("onTabChanged", String.class),
                        new XC_MethodHook() {
                            @Override
                            protected void afterHookedMethod(MethodHookParam param) {
                                try {
                                    onTabChanged((String) param.args[0]);
                                } catch (Throwable t) {
                                    Logger.e("onTabChanged", t);
                                }
                            }
                        });
                Logger.i("FrameFragment.onTabChanged hook 已装");
            }
        } catch (Throwable t) {
            Logger.e("装 onTabChanged hook 失败", t);
        }

        // 3. Activity 回到前台时兜底扫描一次（首启时重建方法可能还没被调用）
        try {
            Class<?> baseActivity = findClass(CLS_BASE_ACTIVITY);
            if (baseActivity != null) {
                Method resume = null;
                for (String name : new String[]{"doOnResume", "onResume"}) {
                    try {
                        Method m = baseActivity.getDeclaredMethod(name);
                        if (m != null) {
                            resume = m;
                            break;
                        }
                    } catch (Throwable ignored) {
                    }
                }
                if (resume != null) {
                    Logger.i("Activity resume 入口 = " + resume.getName());
                    XposedBridgeHelper.hookAfter(resume, new XC_MethodHook() {
                        @Override
                        protected void afterHookedMethod(MethodHookParam param) {
                            try {
                                Object root = TabItems.findViewByTypeName(
                                        ((Activity) param.thisObject).getWindow().getDecorView(),
                                        CLS_TAB_FRAME_LAYOUT);
                                if (root instanceof ViewGroup) {
                                    onRebuild(root);
                                }
                            } catch (Throwable t) {
                                Logger.e("resume 扫描", t);
                            }
                        }
                    });
                }
            }
        } catch (Throwable t) {
            Logger.e("装 Activity resume hook 失败", t);
        }
    }

    // ───────────────────────── 回调 ─────────────────────────

    private static void onRebuild(Object tabFrameLayout) {
        sTabFrameLayout = new WeakReference<>(tabFrameLayout);
        if (!(tabFrameLayout instanceof ViewGroup)) {
            return;
        }
        ViewGroup frame = (ViewGroup) tabFrameLayout;
        View tabLayout = TabItems.findViewByTypeName(frame, CLS_QQ_TAB_LAYOUT);
        if (!(tabLayout instanceof ViewGroup)) {
            Logger.i("QQTabLayout 还没就绪");
            return;
        }
        ViewGroup qqTabLayout = (ViewGroup) tabLayout;
        ViewParent parent = qqTabLayout.getParent();
        if (!(parent instanceof ViewGroup)) {
            return;
        }
        ViewGroup host = (ViewGroup) parent;

        // tab tag 列表：优先 adapter，其次 view 树里的文字
        List<String> tags = TabItems.readTagsFromAdapter(tabFrameLayout);
        if (!tags.isEmpty()) {
            TAB_TAGS.clear();
            TAB_TAGS.addAll(tags);
        }

        List<View> items = TabItems.collectTabItems(qqTabLayout);
        NATIVE_ITEMS.clear();
        NATIVE_ITEMS.addAll(items);

        hideNative(qqTabLayout);
        hideBlur(host, qqTabLayout);

        M3NavBarView existing = sBar.get();
        if (existing != null && existing.getParent() == host) {
            rebuildItems(existing);
            return;
        }
        if (existing != null && existing.getParent() instanceof ViewGroup) {
            ((ViewGroup) existing.getParent()).removeView(existing);
        }
        sBar = new WeakReference<>(null);

        M3NavBarView bar = new M3NavBarView(host.getContext());
        bar.setTag(VIEW_TAG);
        rebuildItems(bar);
        bar.setOnItemSelectedListener(new M3NavBarView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(int index) {
                selectTab(index);
            }

            @Override
            public boolean onItemReselected(int index) {
                selectTab(index);
                return true;
            }
        });

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(host.getContext(), BAR_HEIGHT_DP));
        lp.gravity = Gravity.BOTTOM;
        host.addView(bar, lp);
        applyBottomInset(bar, host);

        sBar = new WeakReference<>(bar);
        sHost = new WeakReference<>(host);
        Logger.i("M3 底栏已挂载，tab=" + TAB_TAGS.size() + "，native items=" + items.size());
    }

    private static void rebuildItems(M3NavBarView bar) {
        List<M3NavBarView.Item> out = new ArrayList<>();
        int count = Math.max(TAB_TAGS.size(), NATIVE_ITEMS.size());
        for (int i = 0; i < count; i++) {
            String tag = i < TAB_TAGS.size() ? TAB_TAGS.get(i) : "";
            View nativeItem = i < NATIVE_ITEMS.size() ? NATIVE_ITEMS.get(i) : null;
            String label = nativeItem == null ? "" : TabItems.labelOf(nativeItem);
            if (label.isEmpty()) {
                label = TabItems.labelForTag(tag, sTabFrameLayout.get());
            }
            Drawable icon = nativeItem == null ? null : TabItems.cloneDrawable(TabItems.iconOf(nativeItem));
            if (icon == null) {
                icon = FallbackIcons.forTag(tag);
            }
            out.add(new M3NavBarView.Item(label, icon));
        }
        bar.setItems(out);
        int selected = selectedIndex();
        bar.setSelectedIndexSilently(selected < 0 ? 0 : selected);
    }

    private static void onTabChanged(String tag) {
        M3NavBarView bar = sBar.get();
        if (bar == null || tag == null) {
            return;
        }
        int index = TAB_TAGS.indexOf(tag);
        if (index < 0) {
            for (int i = 0; i < TAB_TAGS.size(); i++) {
                if (TAB_TAGS.get(i).endsWith(tag)) {
                    index = i;
                    break;
                }
            }
        }
        if (index >= 0) {
            bar.setSelectedIndexSilently(index);
        }
    }

    private static int selectedIndex() {
        for (int i = 0; i < NATIVE_ITEMS.size(); i++) {
            if (TabItems.isSelected(NATIVE_ITEMS.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private static void selectTab(int index) {
        ViewGroup host = sHost.get();
        if (host == null) {
            return;
        }
        View tabLayout = TabItems.findViewByTypeName(host, CLS_QQ_TAB_LAYOUT);
        if (tabLayout == null) {
            return;
        }
        for (Method m : tabLayout.getClass().getMethods()) {
            if (!"setCurrentTab".equals(m.getName()) || m.getParameterTypes().length != 1
                    || m.getParameterTypes()[0] != int.class) {
                continue;
            }
            try {
                m.invoke(tabLayout, index);
                return;
            } catch (Throwable t) {
                Logger.e("setCurrentTab(" + index + ") 失败", t);
            }
        }
    }

    // ───────────────────────── 原生视图压制 ─────────────────────────

    private static void hideNative(final View view) {
        view.setVisibility(View.GONE);
        if (GUARDED.containsKey(view)) {
            return;
        }
        GUARDED.put(view, Boolean.TRUE);
        view.getViewTreeObserver().addOnGlobalLayoutListener(
                new android.view.ViewTreeObserver.OnGlobalLayoutListener() {
                    @Override
                    public void onGlobalLayout() {
                        if (view.getVisibility() != View.GONE) {
                            view.setVisibility(View.GONE);
                        }
                    }
                });
    }

    private static void hideBlur(ViewGroup parent, View tabLayout) {
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child == tabLayout) {
                continue;
            }
            String name = child.getClass().getName();
            if (name.endsWith(CLS_BLUR_WRAPPER) || name.contains("Divider")) {
                hideNative(child);
            } else if (child.getClass() == View.class && isThinLines(child)) {
                hideNative(child);
            }
        }
    }

    private static boolean isThinLines(View view) {
        ViewGroup.LayoutParams lp = view.getLayoutParams();
        return lp != null && lp.height > 0 && lp.height <= dp(view.getContext(), 2f)
                && view.getBackground() != null;
    }

    // ───────────────────────── 工具 ─────────────────────────

    private static Method findRebuildMethod(Class<?> clazz) {
        for (Method m : clazz.getDeclaredMethods()) {
            if (m.getReturnType() == void.class && m.getParameterTypes().length == 1
                    && m.getParameterTypes()[0] == int.class) {
                return m;
            }
        }
        return null;
    }

    private static Class<?> findClass(String name) {
        try {
            Class<?> c = XposedHelpers.findClassIfExists(name, sLoader);
            if (c != null) {
                return c;
            }
        } catch (Throwable ignored) {
        }
        try {
            return Class.forName(name, false, sLoader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void applyBottomInset(final M3NavBarView bar, ViewGroup host) {
        if (Build.VERSION.SDK_INT < 20) {
            return;
        }
        bar.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
            @Override
            public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                int bottom;
                if (Build.VERSION.SDK_INT >= 30) {
                    bottom = insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                } else {
                    bottom = insets.getSystemWindowInsetBottom();
                }
                if (v.getPaddingBottom() != bottom) {
                    v.setPadding(0, 0, 0, bottom);
                }
                return insets;
            }
        });
        host.requestApplyInsets();
    }

    static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
