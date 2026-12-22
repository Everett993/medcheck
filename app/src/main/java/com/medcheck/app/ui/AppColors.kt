package com.medcheck.app.ui

import androidx.compose.ui.graphics.Color

/**
 * 药记 v2.8「药盒抽屉 · 暖米纸感」设计令牌。
 * 暖米纸底 + 墨褐文字 + 陶土橙主行动 + 深松绿已完成 + 四色标签耳（杏黄/珊瑚粉/薄荷绿/淡紫）。
 */
object PaperColors {
    val Paper = Color(0xFFFAF6EE)
    val Card = Color(0xFFFFFDF8)
    val Ink = Color(0xFF2A2018)
    val Sub = Color(0xFF6B5B4E)
    val Orange = Color(0xFFC2410C)
    val OrangeSoft = Color(0xFFFFE3D3)
    val Pine = Color(0xFF0F5B4F)
    val PineLight = Color(0xFFF3FBF7)
    val PineSoft = Color(0xFFD5EDE3)
    val Apricot = Color(0xFFFFD9A8)
    val Coral = Color(0xFFFFB4A2)
    val Mint = Color(0xFFBFE3D0)
    val Lilac = Color(0xFFD9C8F0)
    val ChipText = Color(0xFF5A3410)
    val OverdueText = Color(0xFF7A1F12)
    val Hand = Color(0xFF9A7B5F)
    val Hairline = Color(0xFFEADBCB)
    val WarmText = Color(0xFF9A3412)
    val Ears = listOf(Coral, Lilac, Apricot, Mint)

    /** 已完成卡片的绿色深浅阶：索引越大越深（按当天打卡时间排序，越近打卡越深）。 */
    val DoneTones = listOf(
        DoneTone(Color(0xFFD6EEE4), Color(0xFF123F36), Color(0xFF2A5C52)), // 1 最浅 · 晨雾松绿
        DoneTone(Color(0xFFA8DCC8), Color(0xFF0E3F35), Color(0xFF1F5A4D)), // 2 浅
        DoneTone(Color(0xFF6DC2A6), Color(0xFF0B322B), Color(0xFF0E4239)), // 3 中
        DoneTone(Color(0xFF2F9C80), Color(0xFFFFFBF3), Color(0xFFD5EDE3)), // 4 深
        DoneTone(Pine, PineLight, PineSoft), // 5 最深 · 松绿
    )
}

/** 已完成卡片的一档绿色：底色、主文字色、次文字色（浅底配深字，深底配浅字，保证对比度）。 */
data class DoneTone(val bg: Color, val fg: Color, val sub: Color)
