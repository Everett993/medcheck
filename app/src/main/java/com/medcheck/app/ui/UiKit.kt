package com.medcheck.app.ui

import androidx.compose.ui.draw.drawBehind

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** 药记 v2.85 通用组件：卡片、字段、开关、分段、圆形图标按钮、底部抽屉。 */

val PillShape = RoundedCornerShape(50)

/** 白/粉彩卡片：柔和投影 + 大圆角裁切 + 底色。 */
fun Modifier.softCard(
    shape: Shape = RoundedCornerShape(24.dp),
    color: Color = PaperColors.Card,
    elevation: Dp = 10.dp
): Modifier = this
    .shadow(elevation, shape, clip = false, ambientColor = PaperColors.ShadowMid, spotColor = PaperColors.ShadowMid)
    .clip(shape)
    .background(color)

/** 单行标题：20sp Bold 墨蓝。 */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier = modifier, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink)
}

/** 胶囊标签：高 28–32dp，14sp Medium。 */
@Composable
fun PillTag(
    text: String,
    bg: Color,
    fg: Color = PaperColors.Ink,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    fontSize: Int = 13,
    bold: Boolean = false
) {
    Row(
        modifier = modifier.clip(PillShape).background(bg).padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size((fontSize + 3).dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, fontSize = fontSize.sp, color = fg, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, maxLines = 1)
    }
}

/** 圆形图标按钮：44dp 视觉、48dp 触控。 */
@Composable
fun RoundIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = PaperColors.Ink,
    bg: Color = Color(0xFFF3F3F7),
    border: Color? = null,
    size: Dp = 44.dp,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .size(size + 4.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(bg)
                .then(if (border != null) Modifier.border(1.dp, border, CircleShape) else Modifier),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription, tint = tint, modifier = Modifier.size(iconSize))
        }
    }
}

/** 表单输入框：淡紫浅底 + 16dp 圆角，聚焦薰衣草描边，标签/占位显示为 placeholder 文字。 */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    singleLine: Boolean = true,
    minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else 3,
    keyboardType: KeyboardType = KeyboardType.Text,
    container: Color = Color(0xFFF7F6FC),
    borderColor: Color = Color(0xFFDAD5EF),
    textSize: Int = 17,
    bold: Boolean = true,
    textAlign: TextAlign = TextAlign.Start
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        placeholder = {
            Text(placeholder, color = Color(0xFFA9A6BF), fontSize = 16.sp, fontWeight = FontWeight.Normal)
        },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        textStyle = androidx.compose.ui.text.TextStyle(
            fontSize = textSize.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            color = PaperColors.Ink,
            textAlign = textAlign
        ),
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = Color(0xFFFBFAFF),
            unfocusedContainerColor = container,
            focusedBorderColor = PaperColors.LavenderDeep,
            unfocusedBorderColor = borderColor,
            cursorColor = PaperColors.LavenderDeep,
            focusedTextColor = PaperColors.Ink,
            unfocusedTextColor = PaperColors.Ink
        )
    )
}

/** 开关：开启薄荷绿轨道 + 白圆；关闭灰轨道。 */
@Composable
fun AppSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = PaperColors.SwitchTrack,
            checkedBorderColor = PaperColors.SwitchTrack,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = Color(0xFFE2E3EA),
            uncheckedBorderColor = Color(0xFFE2E3EA),
            disabledCheckedTrackColor = Color(0xFFC9D4CF),
            disabledUncheckedTrackColor = Color(0xFFECECF0),
            disabledCheckedThumbColor = Color.White,
            disabledUncheckedThumbColor = Color.White
        )
    )
}

/** 分段选择器：浅灰胶囊轨道 + 选中项白/淡紫滑块。options: label to key。 */
@Composable
fun <T> SegmentedPills(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    selectedBg: Color = Color.White,
    selectedFg: Color = PaperColors.Ink,
    track: Color = Color(0xFFE9E9EF),
    height: Dp = 44.dp
) {
    Row(
        modifier = modifier.clip(PillShape).background(track).padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { (key, label) ->
            val sel = key == selected
            Box(
                Modifier
                    .weight(1f)
                    .height(height - 8.dp)
                    .clip(PillShape)
                    .background(if (sel) selectedBg else Color.Transparent)
                    .clickable { onSelect(key) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 15.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                    color = if (sel) selectedFg else PaperColors.Sub
                )
            }
        }
    }
}

/**
 * 底部抽屉（Bottom Sheet）：全屏对话框 + 半透明遮罩 + 贴底白色圆角面板（顶角 28dp）。
 * 支持输入法避让（imePadding）和内容滚动。
 */
@Composable
fun AppBottomSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Box(Modifier.fillMaxSize()) {
            // 遮罩
            Box(
                Modifier
                    .fillMaxSize()
                    .background(PaperColors.Scrim)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(Color(0xFFFCFBFF))
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
            ) {
                Box(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp), contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .width(40.dp)
                            .height(5.dp)
                            .clip(PillShape)
                            .background(Color(0xFFCBCBD8))
                    )
                }
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    content = content
                )
            }
        }
    }
}

/** 抽屉大标题（居中 22sp Bold）。 */
@Composable
fun SheetTitle(text: String) {
    Text(
        text,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        color = PaperColors.Ink,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp)
    )
}

/** 药片/注射 3D 质感胶囊徽标（纯矢量绘制，用于药品图标底）。 */
@Composable
fun MedGlyphBadge(
    injection: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    gradient: List<Color> = PaperColors.PillGradients[1],
    shape: Shape = RoundedCornerShape(16.dp),
    tint: Color = Color.White
) {
    Box(
        modifier = modifier
            .size(size)
            .shadow(6.dp, shape, clip = false, ambientColor = PaperColors.ShadowMid, spotColor = PaperColors.ShadowMid)
            .clip(shape)
            .background(Brush.linearGradient(gradient)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            if (injection) AppIcons.Syringe else AppIcons.Pill,
            contentDescription = if (injection) "注射" else "药片",
            tint = tint,
            modifier = Modifier.size((size.value * 0.56f).dp)
        )
    }
}

/** 顶部大标题区：页面标题 28sp Bold。 */
@Composable
fun PageHeading(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, fontSize = 29.sp, fontWeight = FontWeight.Bold, color = PaperColors.Ink, letterSpacing = 0.2.sp)
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(subtitle, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = PaperColors.Sub)
        }
    }
}

/** 卡片投影常量：标准白卡 */
val CardShape = RoundedCornerShape(24.dp)
val FocusCardShape = RoundedCornerShape(28.dp)

/** 通用主按钮底色（深墨蓝），文字白色。 */
@Composable
fun PrimaryButtonContent(text: String, fontSize: Int = 18) {
    Text(text, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, color = Color.White)
}

/** 当前 Compose 上下文。 */
@Composable
fun currentComposeContext(): android.content.Context = androidx.compose.ui.platform.LocalContext.current

/** 任何打卡/设置变更后统一刷新：通知回执 + 重新排闹钟 + 每分钟刷新 + 小组件。 */
internal fun afterChange(context: android.content.Context) {
    val data = com.medcheck.app.data.MedRepository.load(context)
    com.medcheck.app.reminder.AlarmScheduler.rescheduleAll(context)
    com.medcheck.app.reminder.NotificationHelper.refreshActiveNotifications(context)
    if (com.medcheck.app.data.TimeLogic.dueStates(data).isNotEmpty()) {
        com.medcheck.app.reminder.AlarmScheduler.scheduleMinuteTick(context)
    } else {
        com.medcheck.app.reminder.AlarmScheduler.cancelMinuteTick(context)
    }
    com.medcheck.app.widget.WidgetUpdater.updateAll(context)
}

/** 跳系统应用通知设置页 */
internal fun openAppNotificationSettings(context: android.content.Context) {
    val app = context.applicationContext
    val intent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, app.packageName)
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { app.startActivity(intent) }.onFailure { openAppDetailsSettings(app) }
}

/** 跳系统 TTS 引擎设置页（尽量跳 TTS 专属页，失败兜底系统设置） */
internal fun openTtsSettings(context: android.content.Context) {
    val app = context.applicationContext
    val intent = android.content.Intent("com.android.settings.TextToSpeechSettings")
        .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { app.startActivity(intent) }.onFailure { openAppDetailsSettings(app) }
}

/** 跳到系统设置里的"闹钟和提醒"页 */
internal fun openFullScreenSettings(context: android.content.Context) {
    val app = context.applicationContext
    val intent = if (android.os.Build.VERSION.SDK_INT >= 34) {
        android.content.Intent(
            android.provider.Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            android.net.Uri.parse("package:" + app.packageName)
        )
    } else {
        android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra("android.provider.extra.APP_PACKAGE", app.packageName)
    }
    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { app.startActivity(intent) }
}

/** Android 14+ 是否已授予"闹钟和提醒"（全屏弹出）权限 */
internal fun checkFullScreenGranted(context: android.content.Context): Boolean {
    if (android.os.Build.VERSION.SDK_INT >= 33) {
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        return nm.canUseFullScreenIntent()
    }
    return true
}

/** Android 12+ 是否已授予"闹钟和提醒"（精确闹钟）权限 */
internal fun checkExactAlarmGranted(context: android.content.Context): Boolean {
    if (android.os.Build.VERSION.SDK_INT >= 31) {
        val am = context.getSystemService(android.content.Context.ALARM_SERVICE) as android.app.AlarmManager
        return try { am.canScheduleExactAlarms() } catch (e: Exception) { false }
    }
    return true
}

/** 跳到系统设置里的"闹钟和提醒"（精确闹钟权限）页 */
internal fun openExactAlarmSettings(context: android.content.Context) {
    val app = context.applicationContext
    val intent = android.content.Intent(
        android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
        android.net.Uri.parse("package:" + app.packageName)
    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { app.startActivity(intent) }
}

/** 跳到本应用的系统"应用详情"页 */
internal fun openAppDetailsSettings(context: android.content.Context) {
    val app = context.applicationContext
    val intent = android.content.Intent(
        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        android.net.Uri.parse("package:" + app.packageName)
    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { app.startActivity(intent) }.onFailure {
        runCatching {
            app.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/**
 * MIUI 特殊权限（锁屏显示/后台弹出界面/显示悬浮窗/自启动）是否已放行。
 * 非小米恒 true；小米机三项里至少两项可用即视为放行。
 */
internal fun miuiSpecialPermissionsGranted(context: android.content.Context): Boolean {
    val isMiui = android.os.Build.MANUFACTURER.contains("xiaomi", true) || android.os.Build.MANUFACTURER.contains("redmi", true)
    if (!isMiui) return true
    return runCatching {
        val appOps = context.getSystemService(android.content.Context.APP_OPS_SERVICE) as android.app.AppOpsManager
        val uid = android.os.Process.myUid()
        val pkg = context.packageName
        val cls = android.app.AppOpsManager::class.java
        fun opAllowed(code: Int): Boolean {
            val m = cls.getMethod("checkOpNoThrow", Int::class.javaPrimitiveType, Int::class.javaPrimitiveType, String::class.java)
            val mode = m.invoke(appOps, code, uid, pkg) as Int
            return mode == android.app.AppOpsManager.MODE_ALLOWED || mode == android.app.AppOpsManager.MODE_DEFAULT
        }
        val lockScreen = runCatching { opAllowed(10020) }.getOrDefault(true)
        val backgroundStart = runCatching { opAllowed(10021) }.getOrDefault(true)
        val overlay = if (android.os.Build.VERSION.SDK_INT >= 23) android.provider.Settings.canDrawOverlays(context) else true
        listOf(lockScreen, backgroundStart, overlay).count { it } >= 2
    }.getOrDefault(true)
}

/** 认识的状态：把旧 PaperColors 的写法映射到新令牌，便于旧代码平滑迁移。 */
internal object LegacyTone {
    val Ink = PaperColors.Ink
    val Sub = PaperColors.Sub
    val Card = PaperColors.Card
    val Paper = PaperColors.Paper
    val Orange = PaperColors.Violet
    val OrangeSoft = PaperColors.VioletSoft
    val Pine = PaperColors.Pine
    val PineLight = PaperColors.MintLight
    val PineSoft = PaperColors.Mint
    val WarmText = PaperColors.CoralDeep
    val OverdueText = PaperColors.CoralDeep
    val Hairline = PaperColors.Hairline
}

/** 便于给一行设置统一样式的边框。 */
val SecondaryBorder = BorderStroke(1.5.dp, Color(0xFFD8DCE8))

/** 虚线圆角描边（用于「＋ 添加时段」等弱化入口）。 */
fun Modifier.dashedBorder(color: Color, radius: Dp, stroke: Dp = 1.2.dp): Modifier = drawBehind {
    val sw = stroke.toPx()
    drawRoundRect(
        color = color,
        topLeft = androidx.compose.ui.geometry.Offset(sw / 2f, sw / 2f),
        size = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx()),
        style = androidx.compose.ui.graphics.drawscope.Stroke(
            width = sw,
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)
        )
    )
}

/** 小胶囊描边按钮（去开启 / 检查更新 / 试听）。 */
@Composable
fun OutlinePillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    border: Color = Color(0xFFD6D4E4),
    fg: Color = PaperColors.Ink,
    bg: Color = Color.Transparent,
    height: Dp = 40.dp,
    fontSize: Int = 14,
    contentPaddingHorizontal: Dp = 14.dp,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(PillShape)
            .background(bg)
            .border(1.dp, border, PillShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = contentPaddingHorizontal),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold, color = fg, maxLines = 1)
    }
}

/** 实心胶囊按钮（主按钮：深墨蓝底白字；或粉彩底）。 */
@Composable
fun FilledPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    bg: Color = PaperColors.Action,
    fg: Color = Color.White,
    height: Dp = 52.dp,
    fontSize: Int = 17,
    contentPaddingHorizontal: Dp = 18.dp,
    enabled: Boolean = true
) {
    Box(
        modifier = modifier
            .height(height)
            .clip(PillShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = contentPaddingHorizontal),
        contentAlignment = Alignment.Center
    ) {
        Text(text, fontSize = fontSize.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
    }
}
