package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

private data class Banner(val name: String, val title: String, val tint: Color)
private val banners = listOf(
    Banner("Ludo", "Ludo", Color(0xFFFF8463)),
    Banner("Snakes", "Snakes & Ladders", Color(0xFFFFCE57)),
    Banner("Chess", "Chess", Color(0xFF8FB8FF)),
    Banner("Dots", "Dots & Boxes", Color(0xFFFFF0CD)),
    Banner("Strike", "Strike Pitch", Color(0xFF57ED9E))
)

@Composable
fun GameBanners(index: Int, onSelect: (Int) -> Unit) {
    val colors = MorganTheme.colors
    val cinematic = colors.isCinematicTheme
    val banner = banners[index]
    val ink = if (cinematic) colors.canvas else Color(0xFF09101D)
    val quiet = LocalReducedMotion.current
    val scale = LocalDensity.current.fontScale
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(ink)) {
        Box(Modifier.fillMaxWidth().heightIn(min = 106.dp)) {
            HorizonPainting(Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                0f to ink, .42f to ink.copy(.86f), .78f to Color.Transparent
            )).background(Brush.verticalGradient(.4f to Color.Transparent, 1f to ink)))
            key(index) {
                Column(Modifier.align(Alignment.BottomStart).morganArrival().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("MORGAN   /   0${index + 1}", color = if (cinematic) colors.primary else banner.tint,
                        letterSpacing = 2.sp, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text(banner.title, color = Color(0xFFFFF6DE), fontFamily = MorganEditorial,
                        fontSize = 24.sp, lineHeight = 27.sp,
                        style = androidx.compose.ui.text.TextStyle(shadow = Shadow(ink, Offset(1f,2f), 6f)))
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().padding(6.dp)) {
            val compact = maxWidth.value / scale < 265
            @Composable fun Tab(i: Int, modifier: Modifier) {
                val item = if (cinematic) banners[i].copy(tint = colors.primary) else banners[i]
                val active = i == index
                val bg by animateColorAsState(if (active) item.tint else if (cinematic) colors.surface else Color(0xFF192333),
                    tween(if (quiet) 0 else 165), label = "banner fill")
                val light = bg.luminance() > .18f
                Column(modifier.clip(RoundedCornerShape(13.dp)).background(bg)
                    .testTag("hub_tab_" + item.name.lowercase())
                    .selectable(active, role = Role.Tab) { if (!active) onSelect(i) }
                    .heightIn(min = 62.dp).padding(vertical = 7.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    GameMark(i, if (light) ink else item.tint)
                    Text(item.name, color = if (light) ink else Color.White,
                        fontWeight = FontWeight.SemiBold, fontSize = 12.sp, lineHeight = 15.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            val across = if (compact) 2 else if (maxWidth.value >= 390f) 5 else 3
            val rows = remember(across) { banners.indices.chunked(across) }
            Column(Modifier.selectableGroup().testTag("games_hub_switcher"),
                verticalArrangement = Arrangement.spacedBy(5.dp)) {
                rows.forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { Tab(it, Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun GameMark(index: Int, tint: Color) {
    Canvas(Modifier.size(21.dp)) {
        val u = size.width / 24
        fun point(x: Int, y: Int) = Offset(u*x, u*y)
        val stroke = Stroke(2*u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        when (index) {
            0 -> {
                drawRoundRect(tint, point(2,2), androidx.compose.ui.geometry.Size(20*u,20*u),
                    androidx.compose.ui.geometry.CornerRadius(4*u), style = stroke)
                for (x in listOf(7,17)) for (y in listOf(7,17)) drawCircle(tint, 1.7f*u, point(x,y))
                drawCircle(tint, 1.7f*u)
            }
            1 -> {
                drawPath(Path().apply {
                    moveTo(19*u,4*u)
                    lineTo(8*u,4*u)
                    cubicTo(1*u,4*u,1*u,12*u,8*u,12*u)
                    lineTo(16*u,12*u)
                    cubicTo(23*u,12*u,23*u,20*u,16*u,20*u)
                    lineTo(4*u,20*u)
                }, tint, style = Stroke(3*u, cap = StrokeCap.Round))
                drawCircle(tint, 3*u, point(19,4))
            }
            2 -> {
                drawPath(Path().apply {
                    moveTo(4*u,2*u)
                    for ((x,y) in listOf(8 to 2,8 to 6,10 to 6,10 to 2,14 to 2,14 to 6,
                        16 to 6,16 to 2,20 to 2,20 to 9,17 to 11,18 to 18,6 to 18,7 to 11,4 to 9))
                        lineTo(x*u,y*u)
                    close()
                },tint)
                drawLine(tint,point(4,21),point(20,21),2*u)
            }
            3 -> {
                drawRect(tint,point(4,4),androidx.compose.ui.geometry.Size(16*u,16*u),style = stroke)
                for (x in listOf(4,20)) for (y in listOf(4,20)) drawCircle(tint,3*u,point(x,y))
            }
            else -> {
                val r = 9.2f * u
                drawCircle(tint, radius = r, style = stroke)
                val innerR = 3.7f * u
                val cx = 12f * u
                val cy = 12f * u
                val seamStroke = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val pentagon = Path()
                for (k in 0 until 5) {
                    val angle = (-90.0 + k * 72.0) * (kotlin.math.PI / 180.0)
                    val px = cx + (innerR * kotlin.math.cos(angle)).toFloat()
                    val py = cy + (innerR * kotlin.math.sin(angle)).toFloat()
                    if (k == 0) pentagon.moveTo(px, py) else pentagon.lineTo(px, py)
                    val ox = cx + (r * kotlin.math.cos(angle)).toFloat()
                    val oy = cy + (r * kotlin.math.sin(angle)).toFloat()
                    drawLine(tint, Offset(px, py), Offset(ox, oy), strokeWidth = 1.4f * u, cap = StrokeCap.Round)
                }
                pentagon.close()
                drawPath(pentagon, tint, style = seamStroke)
            }
        }
    }
}
