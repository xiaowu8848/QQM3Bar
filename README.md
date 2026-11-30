# QQ M3 Bar

把 QQ 主界面的底部导航栏换成 **Material Design 3（M3）导航栏**，包含 M3 的激活指示器（active indicator）、M3 色彩角色和深浅色跟随。

LSPatch / LSPosed 模块，作用域：`com.tencent.mobileqq`、`com.tencent.tim`。

## 效果

原本 QQ 的底栏是自绘的 `QQTabLayout` 加一层 `QQBlurViewWrapper` 毛玻璃底板。本模块把两者隐藏，在同一个容器里挂上一条自绘的 M3 导航栏：

- 容器 80dp，颜色取 M3 `surfaceContainer`
- 激活指示器 64×32dp 全圆角，颜色 `secondaryContainer`
- 图标 24dp，选中 `onSecondaryContainer`，未选中 `onSurfaceVariant`
- 标签 12sp，选中 `onSurface`，未选中 `onSurfaceVariant`
- 底栏自动避让系统手势条（navigation bar inset）

图标与文字**不重新绘制**，全部从 QQ 原生底栏读取；点击仍然走 QQ 原生 tab 的选中逻辑，因此页面切换、返回栈、红点等行为与原版一致。

## 为什么要自绘而不直接用 `BottomNavigationView`

这是本模块最关键的一个技术决定。

Material 的 `BottomNavigationView` 构造时会走 `ThemeEnforcement.obtainTintedStyledAttributes`，它要求宿主主题里存在 `Widget.Material3.BottomNavigationView` 等一串 style。而实测 QQ 9.2.5 的 `resources.arsc` 里：

```
Widget.Material3                  0
Theme.Material3                   0
bottomNavigationStyle             0
colorSurfaceContainer             0
Widget.Design.BottomNavigationView 0
mtrl_                             0
abc_action_bar                    0
```

计数全部为 0 —— 腾讯把 Material / AppCompat 的样式表裁剪或改名了。直接 `new BottomNavigationView()` 会落到「缺少必需 attr」的异常路径，拿不到实例。

所以本模块自绘导航栏，尺寸严格按 M3 官方 token（`material-components-android` 1.14.0 的 `res/values/dimens.xml`）：

| 元素 | 值 | M3 token |
|---|---|---|
| 容器高度 | 80dp | `m3_bottom_nav_min_height` |
| 图标尺寸 | 24dp | `m3_comp_nav_bar_item_icon_size` |
| 指示器宽 | 64dp | `m3_bottom_nav_item_active_indicator_width` |
| 指示器高 | 32dp | `m3_bottom_nav_item_active_indicator_height` |
| 指示器外边距 | 4dp | `m3_bottom_nav_item_active_indicator_margin_horizontal` |
| 指示器与标签间距 | 4dp | `m3_navigation_item_active_indicator_label_padding` |
| 标签字号 | 12sp | `textAppearanceTitleSmall` |

## 色彩

不读 `android.R.color.system_accent1_*`（那批系统色从 API 31 才有，QQ 的 minSdk 是 23，本机测试机 API 28 取不到）。改为用宿主主题的 `colorAccent` / `colorPrimary` 作种子色，在 `M3Tones` 里按 M3 的色调逻辑展开成一套色彩角色，深浅模式各自一套。取不到种子色时回落到 M3 baseline 紫 `#6750A4`。

## 宿主结构（QQ 9.2.5，实测）

取自 `r/i/feu.xml`：

```
com.tencent.mobileqq.tab.TabFrameLayout              (id 0x7f0a67c4)
└─ com.tencent.mobileqq.activity.recent.cur.DragFrameLayout
   ├─ androidx.viewpager2.widget.ViewPager2          (id 0x7f0a67dd)
   ├─ com.tencent.qui.quiblurview.QQBlurViewWrapper   (54dp，gravity=bottom)
   └─ com.tencent.mobileqq.widget.QQTabLayout         (原生底栏)
```

hook 点：

1. `TabFrameLayout` 里唯一的 `void xx(int)` 方法 —— 底栏重建时回调（参考 QFun 的做法：按签名扫，不按方法名）
2. `FrameFragment#onTabChanged(String)` —— 切 tab 后回同步选中态
3. `BaseActivity#doOnResume()` —— 首启兜底扫描

tab 数据取自 `TabFrameLayout.mViewAdapter2`（`RecyclerView.Adapter`）里的 `ArrayList<tab.f>`，每个 `tab.f#getTag()` 返回 frame 类全名，例如：

```
com.tencent.mobileqq.activity.home.Conversation            消息
com.tencent.mobileqq.guild.mainframe.GuildFragmentDelegateFrame  频道
com.tencent.mobileqq.activity.contacts.base.Contacts       联系人
com.tencent.mobileqq.leba.Leba                             动态
```

顺序由 adapter 返回，不硬编码。

## 构建

**不需要 Gradle，也不需要 Android SDK。** 仓库自带 `build.sh`，用命令行工具链直接产出签名 APK。

依赖：

- `aapt2` / `d8` / `zipalign` / `apksigner` + `javac`（JDK 21）
- `zip`
- `android.jar`（编译期 classpath，[Termux 环境里通常在 `$HOME/android.jar`](https://github.com/termux/termux-packages)）
- `/system/framework/framework-res.apk`（aapt2 link 用的框架资源表）

```sh
./build.sh          # 构建并签名
./build.sh --clean  # 先清理 build/
```

首次构建会在 `keystore/qqm3.keystore` 生成一个自签名密钥（密码 `qqm3bar`，仅用于开发）。正式发布请换用自己的密钥。

环境变量可覆盖路径：

```sh
ANDROID_JAR=/path/to/android.jar FRAMEWORK_RES=/path/to/framework-res.apk ./build.sh
```

### 获取依赖

`libs/api82.jar` 是 Xposed API 82 的编译期 stub，从 `https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar` 下载：

```sh
node -e "fetch('https://api.xposed.info/de/robv/android/xposed/api/82/api-82.jar').then(async r=>require('fs').writeFileSync('libs/api82.jar',Buffer.from(await r.arrayBuffer())))"
```

## 安装

1. 装 APK
2. 在 LSPatch 里启用本模块
3. 作用域勾选 QQ（`com.tencent.mobileqq`）
4. QQ 需要是 LSPatch 修补过的包
5. 彻底杀掉 QQ 再启动

LSPatch 通过 APK 里的 `xposedminversion` 元数据识别模块（见 LSPatch `ModuleManageViewModel.kt`），本模块声明为 82。

## 兼容性

- QQ 9.2.5（`versionCode 11142`）实测宿主结构
- 其他版本方向一致但类名 / 字段名可能变化；`TabItems` 里对图标字段做了「已知名 + 类型兜底扫描」两级查找，读不到时用几何图形兜底，不会出现空白格子
- TIM 理论上可用（类名相同），未实测

## 已知限制

- 没有配置界面。色彩跟随宿主主题，不提供手动取色
- 只替换主界面底栏，侧滑抽屉（`DrawerFrame` → `QQSettingMe`）未做 M3 化
- 未处理 `QUIBadge` 的红点数字同步（底栏 icon 上的角标暂时不跟随）

## License

GPL-3.0。本项目参考了两个同样以 GPL-3.0 / AGPL-3.0 发布的开源实现：

- [QFun](https://github.com/oneQAQone/QFun) —— 液态玻璃底栏，本模块的 hook 时机与 tab 数据源做法参考自它
- [QAuxiliary](https://github.com/cinit/QAuxiliary) —— 底栏 hook 的早期验证

这些项目只用于**阅读实现思路与确认 QQ 内部结构**，本模块的代码是独立编写的，不包含它们的源码。
