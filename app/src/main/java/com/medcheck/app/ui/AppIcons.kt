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
 * 药记 v2.85「时间流淡紫奶油」项目图标库：全站统一 1.85px 圆头线性图标，零 Emoji 功能图标。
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

    /** 拍照页：切换前后摄像头（环形双箭头） */
    val SwitchCamera: ImageVector = icon("switchCamera") {
        // 上半环：从左绕到右，箭头在右上
        moveTo(4.5f, 12f)
        curveTo(4.5f, 7.8f, 7.8f, 4.5f, 12f, 4.5f)
        curveTo(14.6f, 4.5f, 17f, 5.7f, 18.6f, 7.6f)
        moveTo(19.5f, 3.8f); lineTo(19.5f, 8.2f); lineTo(15.1f, 8.2f)
        // 下半环：从右绕到左，箭头在左下
        moveTo(19.5f, 12f)
        curveTo(19.5f, 16.2f, 16.2f, 19.5f, 12f, 19.5f)
        curveTo(9.4f, 19.5f, 7f, 18.3f, 5.4f, 16.4f)
        moveTo(4.5f, 20.2f); lineTo(4.5f, 15.8f); lineTo(8.9f, 15.8f)
    }

    /** 拍照页：补光灯开 */
    val Flash: ImageVector = icon("flash") {
        moveTo(13f, 2.5f); lineTo(5.5f, 13.5f); lineTo(11.5f, 13.5f); lineTo(11f, 21.5f)
        lineTo(18.5f, 10.5f); lineTo(12.5f, 10.5f); lineTo(13f, 2.5f)
    }

    /** 拍照页：补光灯关（带斜杠） */
    val FlashOff: ImageVector = icon("flashOff") {
        moveTo(13f, 2.5f); lineTo(5.5f, 13.5f); lineTo(11.5f, 13.5f); lineTo(11f, 21.5f)
        lineTo(18.5f, 10.5f); lineTo(12.5f, 10.5f); lineTo(13f, 2.5f)
        moveTo(4f, 3.5f); lineTo(20f, 20.5f)
    }

    /** 拍照页：重拍（顺时针回转箭头） */
    val Refresh: ImageVector = icon("refresh") {
        moveTo(19.5f, 12f)
        curveTo(19.5f, 16.2f, 16.2f, 19.5f, 12f, 19.5f)
        curveTo(7.8f, 19.5f, 4.5f, 16.2f, 4.5f, 12f)
        curveTo(4.5f, 7.8f, 7.8f, 4.5f, 12f, 4.5f)
        curveTo(14.8f, 4.5f, 17.3f, 5.9f, 18.8f, 8f)
        moveTo(19.6f, 3.6f); lineTo(19.6f, 8.3f); lineTo(14.9f, 8.3f)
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

    // ===================== v2.85 淡紫奶油视觉新增图标 =====================

    private fun filled(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = SolidColor(Color.Black),
                stroke = null,
                pathBuilder = { block() }
            )
        }.build()

    private fun PathBuilder.crr(x: Float, y: Float, w: Float, h: Float, r: Float) {
        roundRect(x, y, w, h, r)
    }

    private fun PathBuilder.ring(cx: Float, cy: Float, outer: Float, inner: Float) {
        // 外圆顺时针 + 内圆逆时针（evenOdd 由默认 nonZero 处理）
        circle(cx, cy, outer)
        moveTo(cx + inner, cy)
        arcTo(inner, inner, 0f, false, false, cx - inner, cy)
        arcTo(inner, inner, 0f, false, false, cx + inner, cy)
        close()
    }

    /** 今天（选中态）：实心小房子 */
    val HomeFill: ImageVector = filled("homeFill") {
        moveTo(3f, 10.6f)
        lineTo(12f, 3.2f)
        lineTo(21f, 10.6f)
        lineTo(19.2f, 10.6f)
        lineTo(19.2f, 20f)
        lineTo(14.2f, 20f)
        lineTo(14.2f, 14.4f)
        lineTo(9.8f, 14.4f)
        lineTo(9.8f, 20f)
        lineTo(4.8f, 20f)
        lineTo(4.8f, 10.6f)
        close()
    }

    /** 今天（未选中）：线框日历（带格点） */
    val Calendar: ImageVector = icon("calendar") {
        crr(4f, 5.5f, 16f, 15f, 3f)
        moveTo(4f, 10f); lineTo(20f, 10f)
        moveTo(8.5f, 3.5f); lineTo(8.5f, 7f)
        moveTo(15.5f, 3.5f); lineTo(15.5f, 7f)
        moveTo(8f, 13.5f); lineTo(10f, 13.5f)
        moveTo(14f, 13.5f); lineTo(16f, 13.5f)
        moveTo(8f, 17f); lineTo(10f, 17f)
        moveTo(14f, 17f); lineTo(16f, 17f)
    }

    /** 药品（选中态）：实心手提药袋 */
    val BagFill: ImageVector = filled("bagFill") {
        // 提手
        moveTo(8.2f, 8.5f)
        curveTo(8.2f, 5.6f, 9.9f, 3.8f, 12f, 3.8f)
        curveTo(14.1f, 3.8f, 15.8f, 5.6f, 15.8f, 8.5f)
        lineTo(14.4f, 8.5f)
        curveTo(14.4f, 6.5f, 13.5f, 5.2f, 12f, 5.2f)
        curveTo(10.5f, 5.2f, 9.6f, 6.5f, 9.6f, 8.5f)
        close()
        // 袋身
        moveTo(5f, 8.5f)
        lineTo(19f, 8.5f)
        curveTo(20.1f, 8.5f, 21f, 9.4f, 21f, 10.5f)
        lineTo(21f, 18.2f)
        curveTo(21f, 19.7f, 19.8f, 20.5f, 18.4f, 20.5f)
        lineTo(5.6f, 20.5f)
        curveTo(4.2f, 20.5f, 3f, 19.7f, 3f, 18.2f)
        lineTo(3f, 10.5f)
        curveTo(3f, 9.4f, 3.9f, 8.5f, 5f, 8.5f)
        close()
        // 中间挖空小圆
        moveTo(12f + 1.6f, 13f)
        arcTo(1.6f, 1.6f, 0f, false, false, 12f - 1.6f, 13f)
        arcTo(1.6f, 1.6f, 0f, false, false, 12f + 1.6f, 13f)
        close()
    }

    /** 历史（选中态）：实心表盘 + 指针 */
    val HistoryFill: ImageVector = filled("historyFill") {
        ring(12f, 12f, 9.2f, 7.6f)
        moveTo(11.2f, 12.4f)
        lineTo(11.2f, 7.2f)
        lineTo(12.8f, 7.2f)
        lineTo(12.8f, 11.9f)
        lineTo(15.8f, 13.6f)
        lineTo(15f, 15f)
        close()
    }

    /** 设置（选中态）：实心齿轮 */
    val SettingsFill: ImageVector = filled("settingsFill") {
        // 圆环主体
        circle(12f, 12f, 7.4f)
        // 八齿
        for (i in 0 until 8) {
            val a = i * PI / 4.0 - PI / 2.0
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            val inner = 6.4f
            val outer = 10.2f
            val half = 0.30f // 弧度半宽
            val ca = kotlin.math.cos(a - half).toFloat()
            val sa = kotlin.math.sin(a - half).toFloat()
            val cb = kotlin.math.cos(a + half).toFloat()
            val sb = kotlin.math.sin(a + half).toFloat()
            moveTo(12f + c * inner, 12f + s * inner)
            lineTo(12f + ca * (outer - 0.5f), 12f + sa * (outer - 0.5f))
            lineTo(12f + ca * outer, 12f + sa * outer)
            lineTo(12f + cb * outer, 12f + sb * outer)
            lineTo(12f + cb * (outer - 0.5f), 12f + sb * (outer - 0.5f))
            lineTo(12f + c * inner, 12f + s * inner)
            close()
        }
        // 中心挖空
        moveTo(12f + 2.8f, 12f)
        arcTo(2.8f, 2.8f, 0f, false, false, 12f - 2.8f, 12f)
        arcTo(2.8f, 2.8f, 0f, false, false, 12f + 2.8f, 12f)
        close()
    }

    /** 编辑：铅笔 */
    val Edit: ImageVector = icon("edit") {
        moveTo(4.5f, 19.5f); lineTo(5.3f, 15.3f); lineTo(15.6f, 5f); lineTo(19f, 8.4f); lineTo(8.7f, 18.7f); close()
        moveTo(13.6f, 7f); lineTo(17f, 10.4f)
        moveTo(5.3f, 15.3f); lineTo(8.7f, 18.7f)
    }

    /** 删除：垃圾桶 */
    val Trash: ImageVector = icon("trash") {
        moveTo(4.5f, 7f); lineTo(19.5f, 7f)
        moveTo(9f, 7f); lineTo(9f, 4.6f); lineTo(15f, 4.6f); lineTo(15f, 7f)
        moveTo(6.5f, 7f); lineTo(7.3f, 19.6f); curveTo(7.35f, 20.3f, 7.9f, 20.8f, 8.6f, 20.8f)
        lineTo(15.4f, 20.8f); curveTo(16.1f, 20.8f, 16.65f, 20.3f, 16.7f, 19.6f); lineTo(17.5f, 7f)
        moveTo(10.2f, 10.6f); lineTo(10.5f, 17.4f)
        moveTo(13.8f, 10.6f); lineTo(13.5f, 17.4f)
    }

    /** 向右小箭头 */
    val ChevronRight: ImageVector = icon("chevronRight") {
        moveTo(9f, 5.5f); lineTo(15.5f, 12f); lineTo(9f, 18.5f)
    }

    /** 向左小箭头 */
    val ChevronLeft: ImageVector = icon("chevronLeft") {
        moveTo(15f, 5.5f); lineTo(8.5f, 12f); lineTo(15f, 18.5f)
    }

    /** 向下小箭头 */
    val ChevronDown: ImageVector = icon("chevronDown") {
        moveTo(5.5f, 9f); lineTo(12f, 15.5f); lineTo(18.5f, 9f)
    }

    /** 太阳：现在该吃药 */
    val Sun: ImageVector = icon("sun") {
        circle(12f, 12f, 4f)
        for (i in 0 until 8) {
            val a = i * PI / 4.0
            val c = cos(a).toFloat()
            val s = sin(a).toFloat()
            moveTo(12f + c * 6.8f, 12f + s * 6.8f)
            lineTo(12f + c * 9f, 12f + s * 9f)
        }
    }

    /** 注射器：斜放针筒 */
    val Syringe: ImageVector = icon("syringe") {
        // 针头
        moveTo(3f, 21f); lineTo(6.2f, 17.8f)
        // 针筒
        moveTo(5.2f, 15.2f); lineTo(8.8f, 18.8f)
        lineTo(18.2f, 9.4f); lineTo(14.6f, 5.8f); close()
        // 推杆
        moveTo(16.6f, 7.8f); lineTo(20.2f, 4.2f)
        moveTo(18.6f, 2.2f); lineTo(21.8f, 5.4f)
        // 刻度
        moveTo(10f, 10.2f); lineTo(11.6f, 11.8f)
        moveTo(12.6f, 7.6f); lineTo(14.2f, 9.2f)
        moveTo(7.8f, 12.4f); lineTo(9.4f, 14f)
    }

    /** 四宫格：桌面小组件示意 */
    val Widgets: ImageVector = icon("widgets") {
        crr(3.5f, 3.5f, 7f, 7f, 1.8f)
        crr(13.5f, 3.5f, 7f, 7f, 1.8f)
        crr(3.5f, 13.5f, 7f, 7f, 1.8f)
        crr(13.5f, 13.5f, 7f, 7f, 1.8f)
    }

    /** 药品（未选中）：线框手提药袋 */
    val BagOutline: ImageVector = icon("bagOutline") {
        moveTo(8.4f, 8.5f)
        curveTo(8.4f, 5.7f, 10f, 4f, 12f, 4f)
        curveTo(14f, 4f, 15.6f, 5.7f, 15.6f, 8.5f)
        moveTo(5f, 8.5f); lineTo(19f, 8.5f)
        curveTo(20.1f, 8.5f, 21f, 9.4f, 21f, 10.5f)
        lineTo(21f, 18.2f)
        curveTo(21f, 19.7f, 19.8f, 20.5f, 18.4f, 20.5f)
        lineTo(5.6f, 20.5f)
        curveTo(4.2f, 20.5f, 3f, 19.7f, 3f, 18.2f)
        lineTo(3f, 10.5f)
        curveTo(3f, 9.4f, 3.9f, 8.5f, 5f, 8.5f)
        close()
        circle(12f, 13.4f, 1.4f)
    }

    /** 相机实心：拍照留证按钮上的白图标 */
    val CameraFill: ImageVector = filled("cameraFill") {
        moveTo(8.6f, 5f); lineTo(10f, 3.4f); lineTo(14f, 3.4f); lineTo(15.4f, 5f)
        lineTo(18.4f, 5f)
        curveTo(19.8f, 5f, 21f, 6.2f, 21f, 7.6f)
        lineTo(21f, 17.4f)
        curveTo(21f, 18.8f, 19.8f, 20f, 18.4f, 20f)
        lineTo(5.6f, 20f)
        curveTo(4.2f, 20f, 3f, 18.8f, 3f, 17.4f)
        lineTo(3f, 7.6f)
        curveTo(3f, 6.2f, 4.2f, 5f, 5.6f, 5f)
        close()
        // 镜头挖空
        moveTo(12f + 4f, 12.4f)
        arcTo(4f, 4f, 0f, false, false, 12f - 4f, 12.4f)
        arcTo(4f, 4f, 0f, false, false, 12f + 4f, 12.4f)
        close()
    }
}
