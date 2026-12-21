# 药记 v2.8 变更说明（药盒抽屉 · 暖米纸感）

> **v2.81**（versionCode 19）：与 v2.8 内容相同，仅把版本号升到 2.81 以便与首个有闪退的 v2.8(versionCode 18) 区分；含负 padding 闪退修复。

基于 v2.7（versionCode 17）→ v2.8（versionCode 18），全部改动均在 `药记/medcheck-v2.8/`。

## 一、设计语言

- 暖米纸底 `#FAF6EE`、纸白卡 `#FFFDF8`、墨褐文字 `#2A2018`、暖棕辅字 `#6B5B4E`
- 主行动陶土橙 `#C2410C`（按钮、强调数字、选中态）
- 已完成深松绿 `#0F5B4F`
- 四色标签耳：杏黄 `#FFD9A8` / 珊瑚粉 `#FFB4A2` / 薄荷绿 `#BFE3D0` / 淡紫 `#D9C8F0`
- 全站零 Emoji 功能图标，统一 1.85px 圆头线性 SVG 图标（`AppIcons.kt`）

## 二、新增文件

- `app/src/main/java/com/medcheck/app/ui/AppColors.kt` — 设计令牌 `PaperColors`
- `app/src/main/java/com/medcheck/app/ui/AppIcons.kt` — 12 个线性图标（Home/Pill/History/Settings/Camera/Mic/Check/Cross/ArrowRight/Plus/Drop）

## 三、改动文件

### 1. 首页（`ui/HomeScreen.kt`）
- **今天 Tab 重写为「药盒抽屉」**：
  - 顶部状态行 + 78px 极细大字时间（`FontWeight.Thin`）+ 剩余时间/已超时提示
  - 彩色标签耳负边距叠卡（最多 3 张），最前一张展开为纸白浮卡
  - 浮卡内含：时段名 + 状态胶囊、药品图标/名称/剂量、服药时间、56px 药丸形主按钮（陶土橙，超时为深红）
  - 强绑定/超时点击弹 `CheckInConfirmDialog`；普通按时打卡直接写入并 Toast
  - 已完成态：深松绿实底 + 对勾图标 + 打卡时间
  - 底部手写体批注（随状态变化）
  - 空态卡：没有时段时引导去「药品」页
- **药品 Tab**：时段卡带彩色标签耳；药品卡改线性图标 + 胶囊标签
- **历史 Tab**：暖纸卡片、补打卡珊瑚胶囊、无照片时用药品图标占位
- **设置 Tab**：所有设置卡带彩色标签耳（权限体检薄荷 / 小组件杏黄 / 更新淡紫 / 家人提醒珊瑚）；权限行用对勾/叉号线性图标
- 全站 `AlertDialog` 统一暖纸圆角样式

### 2. 主题（`MainActivity.kt`）
- 浅色/深色配色整体换为暖米纸/深墨褐体系（深色模式也保持暖调，非纯黑）

### 3. 锁屏全屏打卡（`CheckInActivity.kt`）
- 重写为暖米纸大卡：彩色时段标签耳 + 药品图标 + 极细时间 + 陶土橙药丸按钮
- 成功反馈页改为深松绿圆角块 + 线性对勾

### 4. 打卡佐证弹窗（`ui/CheckInConfirm.kt`）
- 暖纸圆角弹窗、去掉 📷/🎤/✓ Emoji 图标、保留 v2.7 的语音修复（权限前置检查、最短录音保护、失败 Toast、振幅降级）

### 5. 小组件（RemoteViews）
- `res/layout/widget_card.xml`：暖米纸底 + 顶栏「药记 今日 N/M」
- `res/layout/widget_row.xml`：左边彩色标签耳（时段名）+ 中间药品/时间 + 右边状态
- `res/layout/widget_preview.xml`、`widget_loading.xml` 同步换肤
- `widget/MedWidgetService.kt`：`MedRow` 增加 `ear/med/time/state`；按状态切换行背景（完成深松绿 / 进行中杏黄 / 超时浅珊瑚 / 待服纸白）与文字色；标签耳按行号循环四色，完成统一松绿
- `widget/MedWidget.kt`：顶栏标题更新
- `widget/WidgetPhotoActivity.kt`：透明中转页改暖纸底墨字
- 新增 drawable：`widget_ear_apricot/coral/mint/lilac/pine.xml`、`widget_row_bg_now.xml`、`widget_row_bg_overdue.xml`
- 更新 drawable：`ic_widget_bg`、`widget_row_bg`、`widget_row_bg_done`、`widget_preview_bg`、`ic_check`、`ic_widget_pill`

### 6. 其他
- `reminder/NotificationHelper.kt`：去掉回执通知里的 🕐 Emoji
- `res/values/themes.xml`、`values-night/themes.xml`：窗口背景改暖米纸/深墨褐
- `res/values/strings.xml`：更新小组件文案
- `app/build.gradle.kts`：versionCode 17→18，versionName 2.7→2.8

## 四、闪退修复（2026-12-21 22:30）

- **现象**：真机安装后启动即闪退
- **堆栈**：`java.lang.IllegalArgumentException: Padding must be non-negative` at `HomeScreen.kt:408`（`PaddingKt.padding`）
- **原因**：标签耳叠卡用了 `.padding(top = (-24).dp)`，Compose 的 `padding()` 不接受负值
- **修复**：`HomeScreen.kt:408` 改为 `.offset(y = if (idx == 0) 0.dp else (-24).dp)`（`offset` 允许负值；展开浮卡与手写批注本来就用 offset）
- **验证**：Android 14 x86_64 模拟器安装启动 → 无崩溃；UI 树确认「药盒抽屉」渲染（标签耳 早餐药/午餐药/晚餐药、浮卡 睡前针 · 进行中、现在打卡）；四个 Tab 逐一点击 → 无崩溃

## 五、构建验证

- 本机临时安装 JDK 17 + Android SDK（platform 34/35、build-tools 34.0.0/35.0.0）+ Gradle 8.9（工具链在 `toolchain/`，仅用于验证，不随工程提交）
- `gradle :app:assembleDebug` → **BUILD SUCCESSFUL**
- 产物：`药记/APK与备份/yaoji-v2.8-debug.apk`（11MB，versionCode 18 / versionName 2.8）
