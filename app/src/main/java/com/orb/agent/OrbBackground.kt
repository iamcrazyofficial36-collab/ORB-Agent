package com.orb.agent

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

object Pal {
    val bg0 = Color(0xFF2A2438)
    val bg1 = Color(0xFF352F44)
    val mid = Color(0xFF5C5470)
    val light = Color(0xFFDBD8E3)
}

private val TAU: Float = (2.0 * PI).toFloat()

@Composable
fun TechBackground(energy: Float, orbAlpha: Float) {
    val tr = rememberInfiniteTransition(label = "bg")
    val phase by tr.animateFloat(
        0f, TAU,
        infiniteRepeatable(tween(16000, easing = LinearEasing)),
        label = "phase"
    )
    val spin by tr.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(30000, easing = LinearEasing)),
        label = "spin"
    )
    val e by animateFloatAsState(energy, tween(700), label = "energy")
    val oa by animateFloatAsState(orbAlpha, tween(700), label = "orbAlpha")

    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val ph = phase
        val sp = spin
        val en = e
        val alphaOrb = oa

        drawRect(Brush.verticalGradient(listOf(Pal.bg0, Pal.bg1, Pal.bg0)))

        // slow drifting grid
        val gap = 44.dp.toPx()
        val off = ph / TAU * gap
        val gridColor = Pal.light.copy(alpha = 0.04f)
        var gx = 0f
        while (gx <= w) {
            drawLine(gridColor, Offset(gx, 0f), Offset(gx, h), 1f)
            gx += gap
        }
        var gy = -gap + off
        while (gy <= h) {
            drawLine(gridColor, Offset(0f, gy), Offset(w, gy), 1f)
            gy += gap
        }

        // flowing waves
        val steps = 48
        fun wave(baseY: Float, amp: Float, k: Float, speed: Float, shift: Float, color: Color, down: Boolean) {
            val a = amp * (1f + en * 1.6f)
            val line = Path()
            val fill = Path()
            val edge = if (down) h else 0f
            fill.moveTo(0f, edge)
            for (i in 0..steps) {
                val u = i.toFloat() / steps
                val x = w * u
                val y = baseY +
                    sin(u * k * TAU + ph * speed + shift) * a +
                    sin(u * k * 2.3f * TAU + ph * speed * 2f + shift * 2f) * a * 0.35f
                if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
                fill.lineTo(x, y)
            }
            fill.lineTo(w, edge)
            fill.close()
            val brush = if (down) {
                Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.30f), Color.Transparent),
                    startY = baseY - a,
                    endY = h
                )
            } else {
                Brush.verticalGradient(
                    listOf(Color.Transparent, color.copy(alpha = 0.30f)),
                    startY = 0f,
                    endY = baseY + a
                )
            }
            drawPath(fill, brush)
            drawPath(line, color.copy(alpha = 0.55f), style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
        }
        wave(h * 0.66f, 26.dp.toPx(), 1.2f, 1f, 0f, Pal.mid, true)
        wave(h * 0.74f, 30.dp.toPx(), 1.6f, 2f, 1.7f, Pal.light.copy(alpha = 0.55f), true)
        wave(h * 0.83f, 22.dp.toPx(), 2.1f, 3f, 3.1f, Pal.mid, true)
        wave(h * 0.12f, 22.dp.toPx(), 1.4f, 1f, 2.2f, Pal.mid, false)
        wave(h * 0.06f, 18.dp.toPx(), 1.9f, 2f, 0.6f, Pal.light.copy(alpha = 0.5f), false)

        // tech rings
        if (alphaOrb > 0.01f) {
            val c = Offset(w / 2f, h * 0.36f)
            val r0 = min(w, h) * 0.24f
            val pulse = 1f + 0.05f * sin(ph * 3f) * (1f + en * 3f)

            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Pal.light.copy(alpha = (0.20f + en * 0.25f) * alphaOrb), Color.Transparent),
                    center = c,
                    radius = r0 * 1.9f
                ),
                radius = r0 * 1.9f,
                center = c
            )

            for (i in 0 until 72) {
                val ang = Math.toRadians((i * 5f + sp).toDouble())
                val long = i % 6 == 0
                val r1 = r0 * 1.12f
                val r2 = r1 + (if (long) 12.dp.toPx() else 5.dp.toPx())
                val ca = cos(ang).toFloat()
                val sa = sin(ang).toFloat()
                drawLine(
                    Pal.light.copy(alpha = (if (long) 0.55f else 0.25f) * alphaOrb),
                    Offset(c.x + ca * r1, c.y + sa * r1),
                    Offset(c.x + ca * r2, c.y + sa * r2),
                    1.5f
                )
            }

            for (i in 0 until 3) {
                drawArc(
                    color = Pal.light.copy(alpha = 0.85f * alphaOrb),
                    startAngle = sp * 1.5f + i * 120f,
                    sweepAngle = 70f,
                    useCenter = false,
                    topLeft = Offset(c.x - r0, c.y - r0),
                    size = Size(r0 * 2f, r0 * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            val r1b = r0 * 0.78f
            for (i in 0 until 4) {
                drawArc(
                    color = Pal.mid.copy(alpha = 0.95f * alphaOrb),
                    startAngle = -sp * 2f + i * 90f,
                    sweepAngle = 40f,
                    useCenter = false,
                    topLeft = Offset(c.x - r1b, c.y - r1b),
                    size = Size(r1b * 2f, r1b * 2f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
            }
            drawCircle(
                color = Pal.light.copy(alpha = 0.18f * alphaOrb),
                radius = r0 * 0.58f,
                center = c,
                style = Stroke(width = 1.dp.toPx())
            )

            val cr = r0 * 0.3f * pulse
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Pal.light.copy(alpha = alphaOrb), Pal.mid.copy(alpha = 0.8f * alphaOrb)),
                    center = c,
                    radius = cr
                ),
                radius = cr,
                center = c
            )
        }
    }
}
