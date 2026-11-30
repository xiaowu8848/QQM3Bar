package io.github.xiaowu8848.qqm3bar;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * 读取 QQ 底栏 tab 的元数据（tag / 标题 / 图标 / 选中态）。
 *
 * <p>数据来源按可靠性排序：
 * <ol>
 *   <li>tab adapter 的 bean list：{@code TabFrameLayout.mViewAdapter2} 是
 *       {@code RecyclerView.Adapter}，实现类 {@code activity.home.impl.e} 有一个
 *       {@code ArrayList<tab.f>}，每个 {@code tab.f} 的 {@code getTag()} 返回
 *       frame 类全名（如 {@code com.tencent.mobileqq.activity.home.Conversation}），
 *       {@code b().k()} 是 frame 类，{@code bean.m()} 是 tab key。</li>
 *   <li>QQTabLayout 的 TabView 自绘内容：{@code TabDragAnimationView}
 *       里存着图标 Drawable 与文字。</li>
 * </ol>
 */
final class TabItems {

    private TabItems() {
    }

    static final class Info {
        final String tag;
        String label;
        Drawable icon;

        Info(String tag) {
            this.tag = tag;
        }
    }

    /**
     * 从 TabFrameLayout 的 adapter 里读 tab tag 列表。
     * 读不到返回空表，由调用方回落到从 View 树里挖。
     */
    @SuppressWarnings("unchecked")
    static List<String> readTagsFromAdapter(Object tabFrameLayout) {
        List<String> out = new ArrayList<>();
        Object adapter = readField(tabFrameLayout, "mViewAdapter2");
        if (adapter == null) {
            // Kotlin 版本字段可能被改名，按类型扫一遍
            adapter = firstFieldOfType(tabFrameLayout, "androidx.recyclerview.widget.RecyclerView$Adapter");
        }
        if (adapter == null) {
            return out;
        }
        Object list = firstFieldOfType(adapter, "java.util.ArrayList");
        if (list instanceof List) {
            for (Object bean : (List<Object>) list) {
                String tag = callStringGetter(bean, "getTag");
                if (tag == null) {
                    tag = callStringGetter(bean, "b");
                }
                if (tag != null && !tag.isEmpty()) {
                    out.add(tag);
                }
            }
        }
        return out;
    }

    /** 把 tag 转成显示名：优先用 QQ 自己的 tab 配置标题，其次按已知类名表，最后取类名尾段。 */
    static String labelForTag(String tag, Object tabFrameLayout) {
        if (tag == null || tag.isEmpty()) {
            return "";
        }
        String fromConfig = titleFromTabConfig(tabFrameLayout, tag);
        if (fromConfig != null && !fromConfig.isEmpty()) {
            return fromConfig;
        }
        String known = knownLabel(tag);
        if (known != null) {
            return known;
        }
        String tail = tag.substring(tag.lastIndexOf('.') + 1);
        return tail.isEmpty() ? tag : tail;
    }

    /** QQ 9.x 的 tab frame 类名 → 中文名。 */
    private static String knownLabel(String tag) {
        if (tag.contains("activity.home.Conversation")) {
            return "消息";
        }
        if (tag.contains("contacts.base.Contacts")) {
            return "联系人";
        }
        if (tag.contains("guild.mainframe")) {
            return "频道";
        }
        if (tag.contains("leba.Leba")) {
            return "动态";
        }
        if (tag.contains("flashshow")) {
            return "小世界";
        }
        if (tag.contains("qcircle")) {
            return "小世界";
        }
        if (tag.contains("QzoneFrame")) {
            return "空间";
        }
        if (tag.contains("kandian") || tag.contains("RIJ")) {
            return "看点";
        }
        return null;
    }

    /** 从 adapter 的 bean 里按 tag 找标题（bean.m() 是 tab key，不是标题；标题要读 k() 的类名映射）。 */
    @SuppressWarnings("unchecked")
    private static String titleFromTabConfig(Object tabFrameLayout, String tag) {
        Object adapter = readField(tabFrameLayout, "mViewAdapter2");
        if (adapter == null) {
            return null;
        }
        Object list = firstFieldOfType(adapter, "java.util.ArrayList");
        if (!(list instanceof List)) {
            return null;
        }
        for (Object beanWrapper : (List<Object>) list) {
            // tab.f#getTag()
            String beanTag = callStringGetter(beanWrapper, "getTag");
            if (beanTag == null || !beanTag.equals(tag)) {
                continue;
            }
            // tab.f#b() -> activity.home.impl.c
            Object bean = callObject(beanWrapper, "b");
            if (bean == null) {
                continue;
            }
            String key = callStringGetter(bean, "m");
            if (key != null && !key.isEmpty()) {
                return null; // key 不是展示名，交给 knownLabel
            }
        }
        return null;
    }

    // ── 从 View 树挖 ──

    /** 在 QQTabLayout 内找承载所有 TabView 的 strip 容器。 */
    static ViewGroup findStrip(ViewGroup tabLayout) {
        ViewGroup best = null;
        int bestCount = 0;
        for (int i = 0; i < tabLayout.getChildCount(); i++) {
            View child = tabLayout.getChildAt(i);
            if (!(child instanceof ViewGroup)) {
                continue;
            }
            int count = countDragViews((ViewGroup) child);
            if (count > bestCount) {
                bestCount = count;
                best = (ViewGroup) child;
            }
        }
        return best;
    }

    private static int countDragViews(View view) {
        int count = view.getClass().getName().endsWith("TabDragAnimationView") ? 1 : 0;
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                count += countDragViews(g.getChildAt(i));
            }
        }
        return count;
    }

    /** strip 里的每个直接子项就是一个完整 tab item。 */
    static List<View> collectTabItems(ViewGroup tabLayout) {
        List<View> out = new ArrayList<>();
        ViewGroup strip = findStrip(tabLayout);
        if (strip == null) {
            return out;
        }
        for (int i = 0; i < strip.getChildCount(); i++) {
            View child = strip.getChildAt(i);
            if (findTabDragView(child) != null || findTextView(child) != null) {
                out.add(child);
            }
        }
        return out;
    }

    static String labelOf(View item) {
        TextView tv = findTextView(item);
        if (tv != null) {
            CharSequence text = tv.getText();
            if (text != null && text.toString().trim().length() > 0) {
                return text.toString().trim();
            }
        }
        CharSequence desc = item.getContentDescription();
        if (desc != null && desc.toString().trim().length() > 0) {
            return desc.toString().trim();
        }
        return "";
    }

    static Drawable iconOf(View item) {
        View drag = findTabDragView(item);
        if (drag != null) {
            Drawable d = readIconDrawable(drag);
            if (d != null) {
                return d;
            }
        }
        android.widget.ImageView iv = findImageView(item);
        return iv == null ? null : iv.getDrawable();
    }

    /** TabDragAnimationView 里的图标 Drawable：先按已知的混淆字段名，再按类型兜底扫。 */
    private static Drawable readIconDrawable(View view) {
        for (String name : new String[]{"f", "h", "i", "F", "G", "H", "I", "q", "r"}) {
            try {
                Field field = view.getClass().getDeclaredField(name);
                field.setAccessible(true);
                Object value = field.get(view);
                if (value instanceof Drawable && usable((Drawable) value)) {
                    return (Drawable) value;
                }
            } catch (Throwable ignored) {
                // 字段不存在
            }
        }
        for (Field field : view.getClass().getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (!Drawable.class.isAssignableFrom(field.getType())) {
                continue;
            }
            try {
                field.setAccessible(true);
                Drawable value = (Drawable) field.get(view);
                if (value != null && usable(value)) {
                    return value;
                }
            } catch (Throwable ignored) {
                // 忽略
            }
        }
        return null;
    }

    private static boolean usable(Drawable d) {
        return d != null && !(d instanceof android.graphics.drawable.ColorDrawable)
                && d.getIntrinsicWidth() > 0;
    }

    static Drawable cloneDrawable(Drawable d) {
        if (d == null) {
            return null;
        }
        try {
            Drawable.ConstantState state = d.getConstantState();
            Drawable copy = state == null ? d : state.newDrawable();
            return copy.mutate();
        } catch (Throwable t) {
            return d;
        }
    }

    static boolean isSelected(View item) {
        if (item.isSelected()) {
            return true;
        }
        View drag = findTabDragView(item);
        return drag != null && drag.isSelected();
    }

    static View findTabDragView(View view) {
        if (view.getClass().getName().endsWith("TabDragAnimationView")) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findTabDragView(g.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    static TextView findTextView(View view) {
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            CharSequence text = tv.getText();
            if (text != null && text.toString().trim().length() > 0) {
                return tv;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView found = findTextView(g.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static android.widget.ImageView findImageView(View view) {
        if (view instanceof android.widget.ImageView) {
            return (android.widget.ImageView) view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.ImageView found = findImageView(g.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    static View findViewByTypeName(View view, String className) {
        if (className.equals(view.getClass().getName())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findViewByTypeName(g.getChildAt(i), className);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // ── 反射小工具 ──

    private static Object readField(Object target, String name) {
        if (target == null) {
            return null;
        }
        try {
            Field field = target.getClass().getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object firstFieldOfType(Object target, String typeName) {
        if (target == null) {
            return null;
        }
        for (Field field : target.getClass().getDeclaredFields()) {
            if (java.lang.reflect.Modifier.isStatic(field.getModifiers())) {
                continue;
            }
            if (!field.getType().getName().equals(typeName)
                    && !field.getType().getName().startsWith(typeName)) {
                continue;
            }
            try {
                field.setAccessible(true);
                Object value = field.get(target);
                if (value != null) {
                    return value;
                }
            } catch (Throwable ignored) {
                // 下一个
            }
        }
        return null;
    }

    private static String callStringGetter(Object target, String method) {
        Object value = callObject(target, method);
        return value instanceof String ? (String) value : null;
    }

    private static Object callObject(Object target, String method) {
        if (target == null) {
            return null;
        }
        try {
            java.lang.reflect.Method m = target.getClass().getMethod(method);
            return m.invoke(target);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
