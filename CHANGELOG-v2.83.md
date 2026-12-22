# 药记 v2.83 更新说明（修复小组件 / 语音试听 / 首页叠卡与时间选择）

> 版本号 **v2.83**（versionCode 21），基于 v2.82（versionCode 20）+ 图标改版。
> 命名避免与线上 v2.81 / v2.82 混淆，同时保证 App 内自动更新能把它识别为更新版本。

## 一、桌面小组件：数据不同步、点击没反应、不能滑动（全部修复）

- **根因**：`widget_card.xml` 里的 `ListView`（`w_rows`）是桌面进程 RemoteViews 托管视图，但 `MedWidget.kt` 从未对 RemoteViews 调用 `setRemoteAdapter(R.id.w_rows, ...)`，桌面根本不知道要去绑定数据源服务，所以列表永远是空的，`setEmptyView` 的「还没有设置时段，打开 App 添加」一直露出来。v2.8 改版时把原来能工作的 `setRemoteAdapter` 绑定弄丢了，只保留了 `setPendingIntentTemplate`。
- `MedWidget.kt`：
  - 调用 `views.setRemoteAdapter(R.id.w_rows, serviceIntent)` 绑定 `MedWidgetService`，并对每个 widget 实例调用 `notifyAppWidgetViewDataChanged`，让数据立即重新拉取。
  - 新增 `openAppPendingIntent()`，点击任意一行、空态文字、顶栏和卡片空白处都会打开 App 主界面（`MainActivity`）。
  - `onUpdate` 在更新完 View 后再 `notifyAppWidgetViewDataChanged`，确保桌面立刻刷新今日进度。
- `MedWidgetService.kt`：行点击 `fill-in` 改为指向 `MainActivity`（不再是老的透明拍照中转页），与模板合并后整行可点。
- `WidgetUpdater.kt`：按每个 widget id 单独 `updateAppWidget` + `notifyAppWidgetViewDataChanged`。
- `widget_card.xml`：给根布局/顶栏加上 `w_card_root` / `w_header` id 用作点击。
- `MedRepository.kt`：`save()` 由 `apply()` 改为 `commit()` 同步落盘，桌面进程读取同一份 SharedPreferences 时不再读到旧值。
- `MedRowFactory` 渲染逻辑保留：彩色标签耳 + 药名/剂量/时间/状态，按行状态切换底色与文字色；通常整卡可上下滑动看到全部时段。

## 二、自定义播报词：保存不了、试听不了（全部修复）

- **保存无反馈**：点「保存播报词」后现在会在按钮下方显示明确提示「已保存播报词，到点就按这句播报」/「已保存：恢复默认播报词」；草稿有改动但还没保存时会显示「修改还没保存，点『保存播报词』后到点才会生效」。
- **试听没声音/无提示**：
  - `VoiceAnnouncer.kt` 重写：全局只维护一个 `TextToSpeech` 实例。原代码在引擎还没初始化好（`ready=false`）时每次点试听都会 `new` 第二个 TTS，并覆盖全局 `tts` 变量，造成回调错乱；现在初始化完成前先把要播的句子挂起（`pending`），`onInit` 成功后再设置中文音色并播放。
  - 初始化失败或引擎不支持中文时会通过 `onResult(false, 原因)` 回调，在设置页以深红字显示原因，不再静默无反应。
  - 试听前会自动保存当前草稿并拼出真实示范词：`{时段}` 用第一个启用时段名、`{药}` 用绑定药名/第一瓶药兜底；试听成功后显示「正在试听：…」。
  - 新增 `previewText()`；新增 `lastOk` / `lastMessage` 记录最近一次播放结果，重进设置页仍能看到上次试听结果。
- `VoiceAudioStore.kt`：`VoicePlayer.playOnce()` 增加回调，录音文件缺失/播放失败会给用户提示；「试听录音」和「清除」也有绿色提示。
- `HomeScreen.kt` 设置页语音区：新增 `voiceMsg` / `voiceOk` / `recMsg` 状态与提示文字；录音保存成功后提示「录音已保存：到点会优先播放这段录音」。

## 三、首页卡片叠层：圆角处露出背景空隙 → 改为真实叠压

- **问题**：`TodayTab` 里后面露出的标签耳和前面展开卡是 `LazyColumn` 的独立 `item`，用 `offset(y = -24.dp)` 只是视觉上移，卡片下方仍留出背景纸色 `#FAF6EE` 的一条缝，圆角处看起来断开。
- **修复**：把「标签耳 + 最前展开卡」收进同一个 `Column(verticalArrangement = Arrangement.spacedBy(-24.dp))`，用负间距实现真实重叠——下一张的圆角下面压着的就是上一张的底色，不再露出背景缝隙；展开卡取消 `offset(y=-24.dp)`。

## 四、打卡后的卡片颜色：按打卡时间做绿色深浅渐变

- `AppColors.kt` 新增 `DoneTone(bg, fg, sub)` 与 `PaperColors.DoneTones`（5 档绿色：从浅晨雾绿 `#D6EEE4` 到深松绿 `#0F5B4F`）。
- 当天所有已完成卡片按 `doneAt` 排序（最早打卡的排在最后 → 最浅；最近打卡的排在最前 → 最深），后露出的已完成标签耳统一用与当前完成数对应的那档绿色（文字自动配深色/浅色保证对比度）。
- 最前展开卡完成态的对勾按钮也同步使用该档松绿；浅色底用深字，深色底用浅字。

## 五、药品页：减少花哨配色

- 时段卡的标签耳不再四色轮换，统一为暖砂色 `#F3E7D6`；
- 时间徽章改为 `#FFF3E6` 底+墨字；药品类型的「药片 / 注射」胶囊改为 `#F1E7D8` 底+暖棕字。色彩语义只保留给首页与状态提示。

## 六、编辑用药：更直观简易的时间选择

- 替换原来的系统时钟表盘 `TimePickerDialog`（老人旋转表盘不好操作），新 `TimeButton` 弹窗：
  - 10 个常用时刻一键直选（06:00 / 06:30 / 07:00 … 22:00 覆盖早中晚）；
  - 下方大按钮 `− 5分 / + 5分 / − 15分 / + 15分` 精调，中间大字显示当前值；
  - 点任一选项立即生并关闭，无需再保存时间；底部仍有「就用 xx:xx」确认当前值。
- 保留 `SlotEditDialog` 的开始/结束两个入口与既有保存逻辑。

## 七、版本与构建

- `app/build.gradle.kts`：`versionCode` 20 → **21**，`versionName` 2.82 → **2.83**（大于线上的 2.81/2.82，App 内自动更新会提示升级）。
- 本机构建：`gradle :app:assembleDebug` → **BUILD SUCCESSFUL**；`aapt2 dump badging` 确认 `versionCode='21' versionName='2.83'`、label `药记 v2.83`。

## 八、模拟器实测记录（Android 14 x86_64，1080×2400）

- **小组件**：通过设置页「一键添加到桌面」添加后，小组件显示真实数据「今日 0/4 / 早餐药 / 午餐药 / 晚餐药 / 待服」，不再是空态文案。
- **小组件滑动**：在列表区域慢速上滑 `input swipe 500 700→500 300 800ms`，列表从显示早餐·午餐·晚餐滚动到显示午餐·晚餐·睡前针（全部 4 行可见）。
- **小组件点击**：点击行 / 顶栏「药记」，`dumpsys activity` 显示 `topResumedActivity=com.medcheck.app/.MainActivity`，成功打开 App。
- **打卡同步**：App 内打卡午餐药、晚餐药后，小组件摘要由 `0/4` 变为 `1/4` 再 `2/4`，对应行显示「已服 11:31」「已服 17:21」。
- **语播**：设置页点「试听」后 UI 显示「正在试听：Test」，logcat 中 `GoogleTTSServiceImpl: Synthesis request for locale zho-CHN` 确认 TTS 引擎收到合成请求。
- **保存反馈**：修改输入框后出现「修改还没保存…」，点「保存播报词」后显示「已保存播报词，到点就按这句播报」，`medcheck_prefs.xml` 中 `voiceCustomText` 已写入。
- **时间选择**：点「选开始时间」弹出常用时刻 + ±5/±15 分按钮，点 07:30 后编辑弹窗「开始」立即变为 `07:30`，保存后首页显示 `07:30 – 09:00`。
- **渐变**：将模拟器时间拨到 17:21 并打卡午餐(11:31)与晚餐(17:21)后截图取色：较早的午餐耳为浅松绿 `#D6EEE4`，最近的晚餐耳为深松绿 `#0F5B4F`。
- **叠卡无缝**：v2.83 主界面截图中，最后一张耳底部到展开卡顶部之间 `#FAF6EE` 背景色行数为 0，圆角处紧贴。
