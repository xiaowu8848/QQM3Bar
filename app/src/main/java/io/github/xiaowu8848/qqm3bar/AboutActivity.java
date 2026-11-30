package io.github.xiaowu8848.qqm3bar;

import android.app.Activity;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * 一个极简的说明页。模块本身没有配置界面（M3 底栏按宿主主题自动取色），
 * 给 Launcher 一个入口只是为了让人知道模块装上了。
 */
public final class AboutActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(24);
        root.setPadding(pad, dp(32), pad, pad);
        root.setBackgroundColor(0xFFFEF7FF);

        TextView title = new TextView(this);
        title.setText("QQ M3 Bar");
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 24);
        title.setTextColor(0xFF1D1B20);
        title.setGravity(Gravity.START);
        root.addView(title);

        TextView body = new TextView(this);
        body.setText("把 QQ 底部导航栏替换成 Material Design 3 导航栏。\n\n"
                + "· 使用 LSPatch / LSPosed，作用域：QQ、TIM\n"
                + "· 底栏颜色由宿主主题 accent 推导，跟随深浅色\n"
                + "· 图标与标签取自 QQ 原生底栏，点击仍走原生逻辑\n\n"
                + "本模块不收集任何数据，也没有网络权限。");
        body.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        body.setTextColor(0xFF49454F);
        body.setLineSpacing(dp(4), 1f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(16);
        root.addView(body, bodyLp);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(root);
        setContentView(scroll);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
