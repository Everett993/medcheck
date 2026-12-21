package com.medcheck.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * 药记 v2.8「药盒抽屉」项目图标库：全站统一 1.85px 圆头线性图标，零 Emoji 功能图标。
 * 通过 Icon(tint = ...) 上色，保持与暖纸主题一致。
 */
object AppIcons {

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = { block() }
            )
        }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx + r, cy)
        arcTo(r, r, 0f, false, true, cx - r, cy)
        arcTo(r, r, 0f, false, true, cx + r, cy)
        close()
    }

    private fun PathBuilder.roundRect(x: Float, y: Float, w: Float, h: Float, r: Float) {
        moveTo(x + r, y)
        lineTo(x + w - r, y)
        arcTo(r, r, 0f, false, true, x + w, y + r)
        lineTo(x + w, y + h - r)
        arcTo(r, r, 0f, false, true, x + w - r, y + h)
        lineTo(x + r, y + h)
        arcTo(r, r, 0f, false, true, x, y + h - r)
        lineTo(x, y + r)
        arcTo(r, r, 0f, false, true, x + r, y)
        close()
    }

    /** 今天：小房子 */
    val Home: ImageVector = icon("home") {
        moveTo(3f, 10.5f); lineTo(12f, 3f); lineTo(21f, 10.5f)
        moveTo(5f, 9.5f); lineTo(5f, 20f); lineTo(19f, 20f); lineTo(19f, 9.5f)
    }

    /** 药品：横放胶囊 + 中缝 */
    val Pill: ImageVector = icon("pill") {
        roundRect(3f, 8f, 18f, 8f, 4f)
        moveTo(12f, 8f); lineTo(12f, 16f)
    }

    /** 历史 / 时间：表盘 */
    val History: ImageVector = icon("history") {
        circle(12f, 12f, 9f)
        moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f)
    }

    /** 设置：圆芯 + 外环 + 八齿 */
    val Settings: ImageVector = icon("settings") {
        circle(12f, 12f, 3.2f)
        circle(12f, 12f, 6.8f)
        for (i in 0 until 8) {
            val a = i * PI / 4.0 - PI / 2.0
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            moveTo(12f + c * 6.8f, 12f + s * 6.8f)
            lineTo(12f + c * 10.4f, 12f + s * 10.4f)
        }
    }

    /** 拍照确认：相机 */
    val Camera: ImageVector = icon("camera") {
        roundRect(3f, 7f, 18f, 13f, 3f)
        circle(12f, 13.2f, 3.6f)
        moveTo(8.4f, 7f); lineTo(9.8f, 4.6f); lineTo(14.2f, 4.6f); lineTo(15.6f, 7f)
    }

    /** 语音确认：麦克风 */
    val Mic: ImageVector = icon("mic") {
        roundRect(9f, 3f, 6f, 11f, 3f)
        moveTo(5f, 11f)
        arcTo(7f, 7f, 0f, false, true, 19f, 11f)
        moveTo(12f, 18f); lineTo(12f, 21f)
        moveTo(8.5f, 21f); lineTo(15.5f, 21f)
    }

    /** 完成：对勾 */
    val Check: ImageVector = icon("check") {
        moveTo(20f, 6f); lineTo(9f, 17f); lineTo(4f, 12f)
    }

    /** 未授权：叉号 */
    val Cross: ImageVector = icon("cross") {
        moveTo(6f, 6f); lineTo(18f, 18f)
        moveTo(18f, 6f); lineTo(6f, 18f)
    }

    /** 主行动箭头 */
    val ArrowRight: ImageVector = icon("arrowRight") {
        moveTo(5f, 12f); lineTo(19f, 12f)
        moveTo(12f, 5f); lineTo(19f, 12f); lineTo(12f, 19f)
    }

    /** 添加：加号 */
    val Plus: ImageVector = icon("plus") {
        moveTo(12f, 5f); lineTo(12f, 19f)
        moveTo(5f, 12f); lineTo(19f, 12f)
    }

    /** 注射：水滴 */
    val Drop: ImageVector = icon("drop") {
        moveTo(12f, 3f)
        curveTo(9f, 7f, 5.5f, 10.8f, 5.5f, 14.5f)
        arcTo(6.5f, 6.5f, 0f, false, true, 18.5f, 14.5f)
        curveTo(18.5f, 10.8f, 15f, 7f, 12f, 3f)
        close()
    }
}
