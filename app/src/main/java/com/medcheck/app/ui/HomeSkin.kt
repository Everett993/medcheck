package com.medcheck.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Tokens for the reference home only; other tabs keep their established palette and controls. */
internal object HomeSkin {
    val Paper = Color(0xFFF2F0F7)
    val PaperTop = Color(0xFFF5F3F9)
    val PaperBottom = Color(0xFFF0EEF5)
    val Card = Color(0xFFF7F5FC)
    val Title = Color(0xFF211F25)
    val Body = Color(0xFF27242A)
    val Sub = Color(0xFF625D67)
    val Quiet = Color(0xFF77727D)
    val Violet = Color(0xFF8265D8)
    val Lavender = Color(0xFFA082F4)
    val Lilac = Color(0xFFE7DFF8)
    val ReelSelectedTop = Color(0xFF9A87EB)
    val ReelSelectedBottom = Color(0xFF9682E9)
    val ReelWeekday = Color(0xFF514D55)
    val ReelNumber = Color(0xFF221F27)
    val ReelTile = Color(0xFFE9E8ED)
    val ReelMark = Color(0xFF9693AD)
    val ReelSelectedMark = Color(0xFF9A88E6)
    val ReelInk = Color(0xFF392668)
    val Line = Color(0xFFE8E3F2)
    val Mint = Color(0xFFE8F6EF)
    val MintInk = Color(0xFF28634D)
    val Warm = Color(0xFFFFF6E9)
    val WarmInk = Color(0xFF966033)
    val Cool = Color(0xFFF1EDFC)
    val CoolInk = Color(0xFF5F48A8)
}

/** Rounded card geometry measured from the reference; radius is 18dp rather than the previous 26dp. */
internal val HomeCardShape = RoundedCornerShape(18.dp)

/** Pastel families for the static timeline cards. */
internal object HomeSky {
    val ActiveTop = Color(0xFFFEEC93)
    val ActiveBottom = Color(0xFFFCE890)
    val ActiveInk = Color(0xFF24211F)
    val ActiveSub = Color(0xFF49391F)
    val CompletedTop = Color(0xFFCDEBDD)
    val CompletedBottom = Color(0xFFC8E8D8)
    val MintInk = Color(0xFF24563F)
    val NoteFill = Color(0x59FFFFFF)
    val PendingTop = Color(0xFFE6E5EA)
    val PendingBottom = Color(0xFFE2E1E7)
    val PaperTop = Color(0xFFF6F4FA)
    val PaperBottom = Color(0xFFF0EEF5)
}

/** A soft pastel surface without a heavy dark outline. The shadow is fixed and very shallow. */
internal fun Modifier.homeCard(
    bg: Color = Color.Transparent,
    outline: Color = Color(0xFFFDFDFE),
    elevate: Dp = 4.dp,
    top: Color = Color(0xFFFAF9FC),
    bottom: Color = HomeSky.PendingBottom,
): Modifier {
    val shape = HomeCardShape
    val painted = if (bg != Color.Transparent) {
        Modifier.clip(shape).background(bg).then(if (outline != Color.Transparent) Modifier.border(.75.dp, outline, shape) else Modifier)
    } else {
        Modifier.clip(shape).background(Brush.verticalGradient(listOf(top, bottom))).then(if (outline != Color.Transparent) Modifier.border(.75.dp, outline, shape) else Modifier)
    }
    return Modifier.then(if (elevate > 0.dp) Modifier.shadow(elevate, shape, clip = false, ambientColor = Color(0x0F3B2C5A), spotColor = Color(0x0F3B2C5A)) else Modifier).then(painted)
}

/** Pastel dose colour, optionally with a barely-there edge and soft fixed shadow. */
internal fun Modifier.homeTint(top: Color, bottom: Color, outline: Color = Color.Transparent, shape: RoundedCornerShape = HomeCardShape, elevate: Dp = 0.dp): Modifier {
    val paint = this.clip(shape).background(Brush.verticalGradient(listOf(top, bottom))).border(if (elevate > 0.dp) .8.dp else .3.dp, if (outline == Color.Transparent) Color(0x80FFFFFF) else outline, shape)
    return if (elevate == 0.dp) paint else Modifier.shadow(elevate, shape, clip = false, ambientColor = Color(0x164B3D5D), spotColor = Color(0x164B3D5D)).then(paint)
}

internal enum class StatusTone(val fg: Color, val bg: Color, val dot: Color) {
    Active(fg = Color(0xFF5838BB), bg = HomeSkin.Lilac, dot = Color(0xFF7D55EB)),
    Overdue(fg = Color(0xFF9C483F), bg = Color(0xFFFBE5DF), dot = Color(0xFFD97F75)),
    Upcoming(fg = Color(0xFF625E6A), bg = Color(0xFFE1DDE7), dot = Color(0xFF9A95A3)),
}

/** Quiet two-line status at the top of an overdue card. */
@Composable
internal fun SlotHeadbar(
    datePrefix: String,
    state: String,
    tone: StatusTone,
    meta: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(PillShape).background(tone.bg).padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(5.dp).clip(CircleShape).background(tone.dot))
            Spacer(Modifier.width(5.dp))
            Text(datePrefix + state, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = tone.fg, lineHeight = 16.sp)
        }
        if (meta.isNotBlank()) {
            Spacer(Modifier.weight(1f))
            Text(meta, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = HomeSkin.Quiet, maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.size(44.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onToggle), contentAlignment = Alignment.Center) {
            Icon(AppIcons.ChevronDown, contentDescription = if (expanded) "收起时段" else "展开时段", tint = HomeSkin.Sub, modifier = Modifier.size(17.dp))
        }
    }
}

/** Full, separate rows for multi-med plans and for the expanded medicine list. */
@Composable
internal fun HomeDoseList(rows: List<DisplayDose>, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, tint: Color = HomeSkin.Body) {
    Column(modifier) {
        if (rows.isEmpty()) {
            Text("未选择药品", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = HomeSkin.Quiet)
        } else {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Box(Modifier.padding(top = 8.dp).size(4.dp).clip(CircleShape).background(Color(0xFF6A9D89)))
                        Spacer(Modifier.width(6.dp))
                        Text(row.name, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = HomeSkin.Title, lineHeight = 21.sp, modifier = Modifier.weight(1f))
                        Spacer(Modifier.width(8.dp))
                        Text(row.dose, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = tint, lineHeight = 21.sp, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 130.dp))
                    }
                }
            }
        }
        if (expanded && rows.any { it.note.isNotBlank() }) {
            Spacer(Modifier.heightIn(min = 4.dp))
            Text(rows.filter { it.note.isNotBlank() }.joinToString("；") { "${it.name}：${it.note}" }, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tint.copy(alpha = .82f), lineHeight = 17.sp)
        }
    }
}

@Composable
internal fun HomeMetaInset(text: String, bg: Color, fg: Color) {
    Text(text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = fg, lineHeight = 16.sp, modifier = Modifier.clip(PillShape).background(bg).padding(horizontal = 8.dp, vertical = 4.dp))
}

/** Compact check stamp: a darker translucent green pill on the pale mint completed card. */
@Composable
internal fun HomeRecordStamp(icon: ImageVector, time: String, modifier: Modifier = Modifier, carry: Boolean = false) {
    Row(modifier.clip(PillShape).background(Color(0xFFF0FBF4)).padding(start = 6.dp, end = 9.dp, top = 2.5.dp, bottom = 2.5.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(13.dp).clip(CircleShape).background(Color(0xFF218E50)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color(0xFFF6FFF5), modifier = Modifier.size(9.5.dp))
        }
        Spacer(Modifier.width(5.dp))
        Text(time, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF173D30), lineHeight = 15.sp, maxLines = 1)
        Spacer(Modifier.width(5.dp))
        Text(if (carry) "昨日已记录" else "已记录", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = HomeSky.MintInk, lineHeight = 15.sp, maxLines = 1)
    }
}

/** Two crisp pill actions: one filled ink primary, one quiet outlined secondary. */
@Composable
internal fun HomeActionTiles(
    primaryText: String,
    primaryHint: String,
    primaryIcon: ImageVector,
    @Suppress("UNUSED_PARAMETER") primaryTint: Color,
    @Suppress("UNUSED_PARAMETER") primaryFill: Color,
    secondaryText: String,
    secondaryHint: String,
    secondaryIcon: ImageVector,
    @Suppress("UNUSED_PARAMETER") secondaryTint: Color,
    onPrimary: () -> Unit,
    onSecondary: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(50)
    val ink = Color(0xFF202631)
    Row(modifier.fillMaxWidth().padding(horizontal = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Column(
            Modifier.weight(1.9f).height(42.dp).clip(shape).background(ink).clickable(role = Role.Button, onClick = onPrimary).padding(horizontal = 4.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(primaryIcon, null, tint = Color(0xFFFFFEF9), modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(3.dp))
                Text(primaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFFFFFEFA), lineHeight = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(primaryHint, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color(0xFFF4E8B5), maxLines = 1, lineHeight = 13.sp, modifier = Modifier.padding(top = 1.dp))
        }
        Column(
            Modifier.weight(1f).height(42.dp).clip(shape).background(Color.Transparent, shape).border(1.25.dp, Color(0xFF282733), shape)
                .clickable(role = Role.Button, onClick = onSecondary).padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                Icon(secondaryIcon, null, tint = Color(0xFF2B2830), modifier = Modifier.size(15.dp))
                Text(secondaryText, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF28242A), lineHeight = 18.sp, maxLines = 1)
            }
            Text(secondaryHint, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Color(0xFF5E523B), maxLines = 1, lineHeight = 13.sp, modifier = Modifier.padding(top = 1.dp))
        }
    }
}

/** Flat, inset card shadow with no animation. Used for the third, untouched layer of the distance rail. */
internal fun Modifier.homeGuide(inset: Dp = 4.dp): Modifier {
    val shape = RoundedCornerShape(1.6.dp)
    return this.clip(shape).background(Color(0x194C485D)).padding(horizontal = inset)
}
