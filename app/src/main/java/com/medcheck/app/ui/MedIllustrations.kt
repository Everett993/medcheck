package com.medcheck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Quiet, tactile medicine still life. A glass tablet vial and sage capsule rest on a lilac glazed
 * dish; an injection plan shows a soft glass vial with a lavender cap. No emoji or unexplained
 * clinical logo. Drawn as vector gradients at the display's own scale, without bitmap assets.
 */
@Composable
internal fun MedicineStillLife(injection: Boolean, size: Dp) {
    val stage = if (injection) Color(0xFFC7B6F9) else Color(0xFFFFF5CE)
    val rim = if (injection) Color(0xFFD8CCFF) else Color(0xFFFFF6DA)
    val inset = if (injection) Color(0xFFB7A3F0) else Color(0xFFFFE7A2)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val u = this.size.minDimension / 100f
            // Glazed shallow well, low-contrast edge and long soft floor contact shadow.
            drawOval(
                brush = Brush.radialGradient(
                    listOf(Color(0x44253C35), Color(0x222A4638), Color.Transparent),
                    center = Offset(47 * u, 68 * u), radius = 32 * u
                ), topLeft = Offset(15 * u, 56 * u), size = Size(64 * u, 24 * u)
            )
            drawOval(
                brush = Brush.verticalGradient(
                    if (injection) listOf(Color(0xFFE6DEFA), Color(0xFFC3B3FC)) else listOf(Color(0xFFFFFAE6), Color(0xFFFFE6A5)),
                    startY = 42 * u, endY = 72 * u
                ),
                topLeft = Offset(10 * u, 44 * u),
                size = Size(80 * u, 32 * u)
            )
            drawArc(stage, 194f, 153f, false, Offset(12 * u, 46 * u), Size(76 * u, 28 * u), style = Stroke(1.0f * u))
            drawArc(rim, 16f, 145f, false, Offset(14 * u, 48 * u), Size(72 * u, 25 * u), style = Stroke(1.05f * u))
            drawOval(inset.copy(alpha = .32f), Offset(17 * u, 54 * u), Size(66 * u, 16 * u))
            if (injection) vial(u) else capAndSheet(u)
        }
    }
}

private fun DrawScope.vial(u: Float) {
    // Soft sage vial with lavender cap, in place of the former outline syringe.
    rotate(-21f, Offset(51 * u, 45 * u)) {
        drawOval(Color(0x33333458), Offset(34 * u, 55 * u), Size(34 * u, 8 * u))
        val glass = Path().apply {
            addRoundRect(RoundRect(Rect(38 * u, 26 * u, 63 * u, 62 * u), CornerRadius(6 * u, 6 * u)))
        }
        drawPath(glass, Brush.horizontalGradient(listOf(Color(0xFFD3EFE6), Color(0xFFF7FFFA), Color(0xFFD9F3E9)), 38 * u, 63 * u))
        clipPath(glass) { drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0xFFB7E2D1), Color(0xFFA5D8C7))), Offset(37 * u, 44 * u), Size(27 * u, 22 * u)); drawOval(Color(0x66FFFFFF), Offset(39 * u, 41 * u), Size(23 * u, 3 * u)) }
        drawPath(glass, Color(0x5574AEA5), style = Stroke(.85f * u))
        drawRoundRect(Color(0xFFAA9CE4), Offset(42 * u, 13 * u), Size(17 * u, 12 * u), CornerRadius(2.4f * u, 2.4f * u))
        drawRect(Brush.horizontalGradient(listOf(Color(0xFF7F70BC), Color(0xFFDDD3FD), Color(0xFF998AD4)), 42 * u, 59 * u), Offset(42 * u, 13 * u), Size(17 * u, 11 * u))
        drawRoundRect(Color(0xFFFDF4E1), Offset(39 * u, 24 * u), Size(23 * u, 4 * u), CornerRadius(1.5f * u, 1.5f * u))
        drawRoundRect(Color.White.copy(alpha = .55f), Offset(42 * u, 34 * u), Size(3 * u, 17 * u), CornerRadius(1.5f * u, 1.5f * u))
        drawRoundRect(Color(0xFFFAF5ED), Offset(52 * u, 37 * u), Size(7 * u, 2.2f * u), CornerRadius(1 * u, 1 * u))
        drawRoundRect(Color(0xFFFAF5ED), Offset(52 * u, 41 * u), Size(5 * u, 1.6f * u), CornerRadius(.8f * u, .8f * u))
    }
}

private fun DrawScope.capAndSheet(u: Float) {
    // Two capsules tucked behind the upper-right edge; hints, not competing with the medication list.
    rotate(-33f, Offset(70 * u, 44 * u)) { capsule(u, x = 58f, y = 39f, w = 24f, h = 10.4f, sage = true) }
    rotate(23f, Offset(29 * u, 35 * u)) { capsule(u, x = 11f, y = 29f, w = 36f, h = 15f, sage = false) }
    // Paper packet in the foreground. Curved edges, a folded seal, and a sage botanical line.
    val paper = Path().apply {
        moveTo(34 * u, 29 * u); lineTo(57 * u, 24 * u); lineTo(66 * u, 30 * u); lineTo(73 * u, 55 * u)
        lineTo(50 * u, 62 * u); lineTo(40 * u, 56 * u); close()
    }
    rotate(8f, Offset(52 * u, 43 * u)) {
        drawPath(paper, Color(0x303D3A34))
        cutShadow(paper, Offset(1.4f * u, 1.6f * u), Color(0x24363124))
        drawPath(paper, Brush.linearGradient(listOf(Color(0xFFFFFCF3), Color(0xFFF8EFDD), Color(0xFFEBDEC7)), Offset(36 * u, 26 * u), Offset(66 * u, 59 * u)))
        drawLine(Color(0xFFD9C6A3), Offset(41 * u, 33 * u), Offset(64 * u, 28 * u), 1.1f * u, cap = StrokeCap.Round)
        drawLine(Color(0xCCE8D8B7), Offset(44 * u, 37 * u), Offset(67 * u, 32 * u), .52f * u, cap = StrokeCap.Round)
        drawLine(Color(0xCCFFFEFA), Offset(40 * u, 37 * u), Offset(54 * u, 46 * u), .7f * u, cap = StrokeCap.Round)
        drawLine(Color.White.copy(alpha = .44f), Offset(54 * u, 46 * u), Offset(51 * u, 57 * u), .65f * u, cap = StrokeCap.Round)
        // A restrained horizon-and-leaf emblem. The image is decorative, not a dosing marker.
        val emblem = Path().apply {
            moveTo(55 * u, 38 * u); lineTo(58 * u, 39.3f * u)
            moveTo(57 * u, 39 * u); lineTo(53.4f * u, 40.6f * u)
            moveTo(57.7f * u, 39 * u); lineTo(55.5f * u, 42.8f * u)
            moveTo(59.1f * u, 40.8f * u); lineTo(54.8f * u, 42.4f * u)
        }
        drawPath(emblem, Color(0xFF579886), style = Stroke(1.05f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawLine(Color(0xFF9F9A8F), Offset(51f * u, 45.6f * u), Offset(56f * u, 44.5f * u), .65f * u, cap = StrokeCap.Round)
        drawLine(Color(0xFFC5B9A4), Offset(51f * u, 48.1f * u), Offset(54.1f * u, 47.5f * u), .45f * u, cap = StrokeCap.Round)
    }
}

private fun DrawScope.capsule(u: Float, x: Float, y: Float, w: Float, h: Float, sage: Boolean) {
    val shell = Path().apply { addRoundRect(RoundRect(Rect(x * u, y * u, (x + w) * u, (y + h) * u), CornerRadius(h * u / 2f, h * u / 2f))) }
    cutShadow(shell, Offset(1.0f * u, 1.4f * u), Color(0x25313436))
    drawPath(shell, Brush.linearGradient(
        if (sage) listOf(Color(0xFF98D3C6), Color(0xFF83C2B5), Color(0xFF62A69A))
        else listOf(Color(0xFFFFEFB8), Color(0xFFFFD973), Color(0xFFEDAE49)),
        Offset(x * u, y * u), Offset((x + w) * u, (y + h) * u)))
    clipPath(shell) {
        drawRect(Brush.linearGradient(if (sage) listOf(Color(0xFF4CA699), Color(0xFFB9E7DB), Color(0xFFCFEFE5))
            else listOf(Color(0xFFFFF1CE), Color(0xFFFFEEE0), Color(0xFFFBCC77))), Offset(x * u, y * u), Size(w / 2f * u + .6f * u, h * u))
        drawLine(if (sage) Color(0xFF418E81).copy(alpha = .45f) else Color(0xFFD5A05A).copy(alpha = .42f), Offset((x + w / 2f) * u, (y + 1) * u), Offset((x + w / 2f) * u, (y + h - 1) * u), .8f * u)
        drawRoundRect(Color.White.copy(alpha = .64f), Offset((x + h * .35f) * u, (y + h * .17f) * u), Size((w - h * .7f) * u, h * .14f * u), CornerRadius(h * u, h * u))
        drawRoundRect(Color.White.copy(alpha = .24f), Offset((x + h * .28f) * u, (y + h * .35f) * u), Size((w - h * .56f) * u, 1 * u), CornerRadius(u, u))
        drawRoundRect(Color(0xFF455C52).copy(alpha = .15f), Offset((x + h * .30f) * u, (y + h * .80f) * u), Size((w - h * .60f) * u, 1.15f * u), CornerRadius(u, u))
        drawRoundRect(Color.White.copy(alpha = .25f), Offset((x + w * .12f) * u, (y + h * .36f) * u), Size(w * .12f * u, h * .30f * u), CornerRadius(1.8f * u, 1.8f * u))
    }
}

private fun DrawScope.cutShadow(path: Path, translation: Offset, tint: Color) {
    withTransform({ translate(translation.x, translation.y) }) { drawPath(path, tint) }
}
