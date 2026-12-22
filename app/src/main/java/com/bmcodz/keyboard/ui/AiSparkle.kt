package com.bmcodz.keyboard.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale

/**
 * The AI sparkle used on the AI key.
 *
 * The outline is traced from the icon artwork (24 x 24 design grid), so the shape is
 * identical to the app icon's sparkle at any size. It is a plain [Path] fill: no
 * bitmaps, no extra resources, no allocation on every frame.
 */
object AiSparkleShape {

    private val POINTS = floatArrayOf(
        22.985f, 11.987f, 22.867f, 12.367f, 22.541f, 12.540f, 21.149f, 12.788f,
        19.225f, 13.261f, 17.569f, 13.851f, 16.392f, 14.472f, 15.603f, 15.065f,
        14.724f, 16.027f, 14.372f, 16.545f, 13.954f, 17.358f, 13.571f, 18.292f,
        13.190f, 19.506f, 12.469f, 22.734f, 12.285f, 22.911f, 11.999f, 23.000f,
        11.620f, 22.852f, 11.447f, 22.526f, 11.199f, 21.135f, 10.726f, 19.210f,
        10.427f, 18.292f, 10.046f, 17.354f, 9.572f, 16.458f, 9.276f, 16.025f,
        8.396f, 15.065f, 7.529f, 14.414f, 6.430f, 13.851f, 5.160f, 13.379f,
        3.769f, 12.998f, 1.459f, 12.539f, 1.133f, 12.367f, 1.015f, 12.083f,
        1.015f, 11.891f, 1.133f, 11.608f, 1.459f, 11.435f, 2.840f, 11.186f,
        4.768f, 10.712f, 5.693f, 10.415f, 6.625f, 10.031f, 7.884f, 9.315f,
        8.240f, 9.050f, 8.891f, 8.411f, 9.571f, 7.514f, 10.135f, 6.414f,
        10.426f, 5.678f, 10.808f, 4.464f, 11.199f, 2.836f, 11.447f, 1.444f,
        11.621f, 1.148f, 11.903f, 1.000f, 12.191f, 1.030f, 12.378f, 1.148f,
        12.552f, 1.444f, 12.800f, 2.836f, 13.191f, 4.464f, 13.572f, 5.678f,
        13.954f, 6.616f, 14.641f, 7.840f, 15.050f, 8.352f, 15.578f, 8.876f,
        16.475f, 9.557f, 17.580f, 10.120f, 19.231f, 10.712f, 21.429f, 11.245f,
        22.541f, 11.435f, 22.867f, 11.608f, 22.985f, 11.891f
    )

    /** Builds the sparkle path scaled into [size]. Cache the result if you draw it often. */
    fun path(size: Size): Path {
        val path = Path()
        val s = minOf(size.width, size.height) / 24f
        val ox = (size.width - 24f * s) / 2f
        val oy = (size.height - 24f * s) / 2f
        path.moveTo(POINTS[0] * s + ox, POINTS[1] * s + oy)
        var i = 2
        while (i < POINTS.size) {
            path.lineTo(POINTS[i] * s + ox, POINTS[i + 1] * s + oy)
            i += 2
        }
        path.close()
        return path
    }
}

private fun DrawScope.drawSparkle(color: Color) {
    drawPath(AiSparkleShape.path(size), color)
}

/**
 * The sparkle on its own.
 *
 * @param animated slowly rotates the sparkle. Use it for the AI key; leave it off in
 *   lists, dialogs and anywhere it would compete with the text.
 */
@Composable
fun AiSparkle(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    animated: Boolean = false,
) {
    if (!animated) {
        Canvas(modifier) { drawSparkle(color) }
        return
    }
    val transition = rememberInfiniteTransition(label = "ai-sparkle")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ai-sparkle-angle",
    )
    Canvas(modifier) {
        rotate(degrees = angle, pivot = Offset(size.width / 2f, size.height / 2f)) {
            drawSparkle(color)
        }
    }
}

/**
 * The sparkle with a gentle pulse, for the AI key's idle state.
 * Scale stays between 92% and 100%, so it never pushes the key's layout around.
 */
@Composable
fun AiSparklePulsing(
    modifier: Modifier = Modifier,
    color: Color = Color.White,
) {
    val transition = rememberInfiniteTransition(label = "ai-pulse")
    val k by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "ai-pulse-scale",
    )
    Canvas(modifier) {
        scale(scaleX = k, scaleY = k, pivot = Offset(size.width / 2f, size.height / 2f)) {
            drawSparkle(color)
        }
    }
}
