package com.medcheck.app.ui

import androidx.compose.ui.graphics.Color

/**
 * 药记 v2.85「淡紫奶油 · 粉彩卡片」设计令牌（对应《药记 App UI 设计规范 v2.85》）。
 *
 * 高明度淡紫白底 + 墨蓝文字 + 深色主按钮 + 粉彩状态卡：
 *  - 进行中 / 焦点卡：柠檬黄（Sun）；已打卡：薄荷绿（Mint）；超时：珊瑚（Coral）；
 *  - 未来 / 待服：灰紫弱化底（Muted）；选中日期 / 分段：薰衣草紫（Lavender / Violet）。
 */
object PaperColors {
    // —— 背景与表面 ——
    val Paper = Color(0xFFF1EFFA)
    val PaperBottom = Color(0xFFF7F6FB)
    val Card = Color(0xFFFDFCFF)
    val CardSoft = Color(0xFFF7F6FB)
    val Muted = Color(0xFFEEF0F5)
    val MutedDeep = Color(0xFFE6E8F1)

    // —— 文字 ——
    val Ink = Color(0xFF1E2230)
    val Sub = Color(0xFF5F6678)
    val Tertiary = Color(0xFF8A90A0)
    val Hairline = Color(0xFFE4E7F0)
    val Divider = Color(0xFFECEEF4)

    // —— 品牌与动作 ——
    val Action = Color(0xFF1E2230)
    val ActionText = Color(0xFFFFFFFF)
    val ActionSoft = Color(0xFF2C3040)
    val Violet = Color(0xFF6A4CE8)
    val VioletDeep = Color(0xFF5B3FBF)
    val VioletSoft = Color(0xFFECE8FD)
    val Lavender = Color(0xFFA893F5)
    val LavenderDeep = Color(0xFF8B7BEF)
    val LavenderSoft = Color(0xFFE9E4FC)

    // —— 粉彩语义 ——
    val Sun = Color(0xFFFFE97F)
    val SunLight = Color(0xFFFFF3B8)
    val SunText = Color(0xFF7A5200)
    val Mint = Color(0xFFC9EFDD)
    val MintLight = Color(0xFFE4F7EE)
    val Pine = Color(0xFF17704F)
    val Green = Color(0xFF2BB673)
    val GreenDeep = Color(0xFF1FA463)
    val Coral = Color(0xFFFFD9CC)
    val CoralLight = Color(0xFFFFEDE5)
    val CoralDeep = Color(0xFFC2412D)
    val CoralText = Color(0xFFB4402B)
    val Peach = Color(0xFFFFD9C4)
    val Lilac = Color(0xFFBDB0F4)
    val LilacSoft = Color(0xFFE7E0FC)
    val Sky = Color(0xFFCFE8FF)
    val SkyDeep = Color(0xFF3D6FB8)
    val Danger = Color(0xFFE5574A)
    val Error = Color(0xFFD6453A)
    val WarningBg = Color(0xFFFFF3B8)
    val WarningText = Color(0xFF8A5A00)
    val Scrim = Color(0x661E2230)
    val SheetAction = Color(0xFF4B3C78)
    val SwitchTrack = Color(0xFF9AD6BF)

    /** 卡片 / 按钮投影颜色（rgba(30,34,48,0.06)） */
    val ShadowSoft = Color(0x0F1E2230)
    val ShadowMid = Color(0x1A1E2230)

    /** 时段卡与选药图标底：薄荷 / 柠檬黄 / 薰衣草紫 / 天空蓝 循环 */
    val SlotGradients = listOf(
        listOf(Color(0xFFC8F0DC), Color(0xFFB4EAD3)),
        listOf(Color(0xFFFFEFA0), Color(0xFFFFE06E)),
        listOf(Color(0xFFC7B9FA), Color(0xFFB1A2F2)),
        listOf(Color(0xFFD4EAFF), Color(0xFFBBDCFF)),
    )
    val PillGradients = listOf(
        listOf(Color(0xFF9BEBC1), Color(0xFF6FDDA5)),
        listOf(Color(0xFFFFE675), Color(0xFFFDD24F)),
        listOf(Color(0xFFCFC3FC), Color(0xFFB4A2F5)),
        listOf(Color(0xFFB9DCFF), Color(0xFF8FC2FF)),
        listOf(Color(0xFFFFD3BA), Color(0xFFFFB898)),
    )
}
