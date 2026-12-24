package com.glyph3a.aod.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.glyph3a.aod.glyph.Phone3aGlyphLayout
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

private data class SegmentPoint(
    val index: Int,
    val startNorm: Offset,
    val endNorm: Offset,
    val midNorm: Offset
)

/**
 * Interactive 36-LED Nothing Phone (3a) rear Glyph visualizer.
 * Mirrors the exact 3 zones from Glyph$Code_24111:
 * - Zone C (0..19): 20 segments sweeping around the bottom-left/bottom ring
 * - Zone A (20..30): 11 segments along the right curved arc
 * - Zone B (31..35): 5 segments on the upper-left accent bar
 */
@Composable
fun Phone3aGlyphVisualizer(
    intensities: List<Float>,
    size: Dp = 220.dp,
    onSegmentTap: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val segments = remember { buildPhone3aSegments() }

    Box(modifier = modifier.size(size)) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(onSegmentTap) {
                    if (onSegmentTap == null) return@pointerInput
                    detectTapGestures { tap ->
                        val w = this.size.width.toFloat()
                        val h = this.size.height.toFloat()
                        var bestIdx = -1
                        var bestDist = Float.MAX_VALUE
                        for (seg in segments) {
                            val mx = seg.midNorm.x * w
                            val my = seg.midNorm.y * h
                            val d = hypot(tap.x - mx, tap.y - my)
                            if (d < bestDist) {
                                bestDist = d
                                bestIdx = seg.index
                            }
                        }
                        if (bestIdx >= 0 && bestDist <= w * 0.12f) {
                            onSegmentTap(bestIdx)
                        }
                    }
                }
        ) {
            val w = this.size.width
            val h = this.size.height
            val center = Offset(w * 0.5f, h * 0.5f)
            val phoneW = w * 0.88f
            val phoneH = h * 0.92f

            // Subtle Nothing Phone (3a) rear glass outline
            drawRoundRect(
                color = Color(0xFF101014),
                topLeft = Offset((w - phoneW) / 2f, (h - phoneH) / 2f),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(w * 0.13f, w * 0.13f)
            )
            drawRoundRect(
                color = Color(0xFF282830),
                topLeft = Offset((w - phoneW) / 2f, (h - phoneH) / 2f),
                size = Size(phoneW, phoneH),
                cornerRadius = CornerRadius(w * 0.13f, w * 0.13f),
                style = Stroke(width = 1.5.dp.toPx())
            )

            // Frosted circular Glyph halo ring around camera module
            drawCircle(
                color = Color(0xFF18181E),
                radius = w * 0.30f,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )

            // Horizontal pill camera island (Phone 3a signature)
            val pillW = w * 0.38f
            val pillH = h * 0.145f
            drawRoundRect(
                color = Color(0xFF1D1D24),
                topLeft = Offset(center.x - pillW / 2f, center.y - pillH / 2f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
            )
            drawRoundRect(
                color = Color(0xFF33333D),
                topLeft = Offset(center.x - pillW / 2f, center.y - pillH / 2f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
                style = Stroke(width = 1.dp.toPx())
            )
            // Three camera lenses inside pill
            val lensOffsets = listOf(-0.115f, 0f, 0.115f)
            lensOffsets.forEach { dx ->
                val lx = center.x + w * dx
                drawCircle(color = Color(0xFF070709), radius = w * 0.042f, center = Offset(lx, center.y))
                drawCircle(color = Color(0xFF2E323D), radius = w * 0.022f, center = Offset(lx, center.y))
            }

            // Draw all 36 Glyph segments
            val strokePx = (w * 0.028f).coerceAtLeast(3.dp.toPx())
            for (seg in segments) {
                val intensity = intensities.getOrElse(seg.index) { 0f }.coerceIn(0f, 1f)
                val p1 = Offset(seg.startNorm.x * w, seg.startNorm.y * h)
                val p2 = Offset(seg.endNorm.x * w, seg.endNorm.y * h)

                // Unlit housing track
                drawLine(
                    color = Color(0xFF2B2B34),
                    start = p1,
                    end = p2,
                    strokeWidth = strokePx,
                    cap = StrokeCap.Round
                )

                if (intensity > 0.01f) {
                    // Outer soft LED bloom
                    drawLine(
                        color = Color.White.copy(alpha = intensity * 0.28f),
                        start = p1,
                        end = p2,
                        strokeWidth = strokePx * 2.15f,
                        cap = StrokeCap.Round
                    )
                    // Bright LED core
                    drawLine(
                        color = Color.White.copy(alpha = (0.35f + 0.65f * intensity)),
                        start = p1,
                        end = p2,
                        strokeWidth = strokePx,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}

private fun buildPhone3aSegments(): List<SegmentPoint> {
    val result = mutableListOf<SegmentPoint>()
    val cx = 0.5f
    val cy = 0.5f

    // Zone C (0..19): Bottom-left -> bottom -> bottom-right arc (20 segments)
    // Angles from 205 deg counter-clockwise down through 90 deg to 28 deg
    val cRadius = 0.34f
    val cStartDeg = 192.0
    val cEndDeg = 32.0
    val cSpan = cEndDeg - cStartDeg // -160 deg -> sweep down through 90 (Wait: screen Y is down, so 90 deg is bottom!)
    // Let's map cleanly in screen coordinates (0 deg = right, 90 deg = bottom, 180 deg = left, 270 deg = top):
    // C_1 bottom-left (~170 deg) sweeping counter-clockwise through bottom (90 deg) to right (~28 deg)?
    // Wait: 170 -> 28 decreases angle -> goes from left (170) through bottom (90) to right-bottom (28)!
    // Wait: sin(90)=+1 (bottom), cos(170)=-0.98 (left), cos(28)=+0.88 (right). YES!
    for (i in 0 until Phone3aGlyphLayout.C_COUNT) {
        val t0 = (i + 0.12) / Phone3aGlyphLayout.C_COUNT
        val t1 = (i + 0.88) / Phone3aGlyphLayout.C_COUNT
        val a0 = Math.toRadians(178.0 + (48.0 - 178.0) * t0)
        val a1 = Math.toRadians(178.0 + (48.0 - 178.0) * t1)
        val p0 = Offset(cx + (cRadius * cos(a0)).toFloat(), cy + (cRadius * sin(a0)).toFloat())
        val p1 = Offset(cx + (cRadius * cos(a1)).toFloat(), cy + (cRadius * sin(a1)).toFloat())
        result += SegmentPoint(
            index = Phone3aGlyphLayout.C_START + i,
            startNorm = p0,
            endNorm = p1,
            midNorm = Offset((p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)
        )
    }

    // Zone A (20..30): Right arc from top (A_1, ~ -68 deg / 292 deg) down to bottom-right (A_11, ~ 24 deg)
    val aRadius = 0.34f
    for (i in 0 until Phone3aGlyphLayout.A_COUNT) {
        val t0 = (i + 0.14) / Phone3aGlyphLayout.A_COUNT
        val t1 = (i + 0.86) / Phone3aGlyphLayout.A_COUNT
        val a0 = Math.toRadians(-68.0 + (22.0 - (-68.0)) * t0)
        val a1 = Math.toRadians(-68.0 + (22.0 - (-68.0)) * t1)
        val p0 = Offset(cx + (aRadius * cos(a0)).toFloat(), cy + (aRadius * sin(a0)).toFloat())
        val p1 = Offset(cx + (aRadius * cos(a1)).toFloat(), cy + (aRadius * sin(a1)).toFloat())
        result += SegmentPoint(
            index = Phone3aGlyphLayout.A_START + i,
            startNorm = p0,
            endNorm = p1,
            midNorm = Offset((p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)
        )
    }

    // Zone B (31..35): Top-left diagonal/curved bar from B_1 (bottom-right of bar) to B_5 (top-left of bar)
    val bRadius = 0.34f
    for (i in 0 until Phone3aGlyphLayout.B_COUNT) {
        val t0 = (i + 0.15) / Phone3aGlyphLayout.B_COUNT
        val t1 = (i + 0.85) / Phone3aGlyphLayout.B_COUNT
        // B_1 near -102 deg (top-ish), B_5 near -156 deg (top-left)
        val a0 = Math.toRadians(-104.0 + (-158.0 - (-104.0)) * t0)
        val a1 = Math.toRadians(-104.0 + (-158.0 - (-104.0)) * t1)
        val p0 = Offset(cx + (bRadius * cos(a0)).toFloat(), cy + (bRadius * sin(a0)).toFloat())
        val p1 = Offset(cx + (bRadius * cos(a1)).toFloat(), cy + (bRadius * sin(a1)).toFloat())
        result += SegmentPoint(
            index = Phone3aGlyphLayout.B_START + i,
            startNorm = p0,
            endNorm = p1,
            midNorm = Offset((p0.x + p1.x) / 2f, (p0.y + p1.y) / 2f)
        )
    }

    return result
}
