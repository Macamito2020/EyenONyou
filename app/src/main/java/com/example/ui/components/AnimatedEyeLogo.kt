package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.ui.theme.LogoPureWhite
import com.example.ui.theme.LogoShieldCyan
import com.example.ui.theme.LogoShieldNavy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.random.Random

/**
 * Vector Compose Canvas version of the EyeOnYou shield-and-eye logo with transparent background.
 * Separates the shield/sclera from the iris+pupil so the eye smoothly looks around in random
 * directions (8 cardinal/diagonal directions) and blinks roughly every 4 seconds.
 */
@Composable
fun AnimatedEyeLogo(
    modifier: Modifier = Modifier,
    contentDesc: String = "EyeOnYou Logo"
) {
    // Normalized gaze offsets relative to the eye's allowed movement range (-1f..1f)
    val gazeX = remember { Animatable(0f) }
    val gazeY = remember { Animatable(0f) }
    // 0f = fully open, 1f = fully closed
    val blinkProgress = remember { Animatable(0f) }

    // Random 8-direction gaze loop: left, right, up, down, and 4 diagonals
    LaunchedEffect(Unit) {
        val directions = listOf(
            -1f to 0f,       // esquerda
            1f to 0f,        // direita
            0f to -1f,       // cima
            0f to 1f,        // baixo
            -0.78f to -0.78f, // diagonal cima-esquerda
            0.78f to -0.78f,  // diagonal cima-direita
            -0.78f to 0.78f,  // diagonal baixo-esquerda
            0.78f to 0.78f    // diagonal baixo-direita
        )
        var lastDirection: Pair<Float, Float>? = null
        delay(800L)

        while (true) {
            val shuffled = directions.shuffled().toMutableList()
            if (lastDirection != null && shuffled.first() == lastDirection && shuffled.size > 1) {
                shuffled.add(shuffled.removeAt(0))
            }
            for (dir in shuffled) {
                lastDirection = dir
                val moveX = launch {
                    gazeX.animateTo(
                        targetValue = dir.first,
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                    )
                }
                val moveY = launch {
                    gazeY.animateTo(
                        targetValue = dir.second,
                        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing)
                    )
                }
                moveX.join()
                moveY.join()
                delay(Random.nextLong(1000L, 2001L))
            }
        }
    }

    // Blink loop: approximately every 4 seconds
    LaunchedEffect(Unit) {
        while (true) {
            delay(Random.nextLong(3700L, 4301L))
            blinkProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 95, easing = FastOutSlowInEasing)
            )
            delay(40L)
            blinkProgress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = 125, easing = FastOutSlowInEasing)
            )
        }
    }

    Canvas(
        modifier = modifier.semantics { contentDescription = contentDesc }
    ) {
        val side = min(size.width, size.height)
        val originX = (size.width - side) / 2f
        val originY = (size.height - side) / 2f

        fun px(x: Float) = originX + x * side
        fun py(y: Float) = originY + y * side

        // Build concentric shield paths matching the exact peaked shield silhouette
        val centerX = 0.50f
        val centerY = 0.49f
        fun buildShieldPath(scale: Float): Path {
            fun sx(x: Float) = px(centerX + (x - centerX) * scale)
            fun sy(y: Float) = py(centerY + (y - centerY) * scale)
            return Path().apply {
                moveTo(sx(0.50f), sy(0.05f))
                lineTo(sx(0.90f), sy(0.17f))
                lineTo(sx(0.90f), sy(0.44f))
                cubicTo(sx(0.90f), sy(0.67f), sx(0.72f), sy(0.84f), sx(0.50f), sy(0.95f))
                cubicTo(sx(0.28f), sy(0.84f), sx(0.10f), sy(0.67f), sx(0.10f), sy(0.44f))
                lineTo(sx(0.10f), sy(0.17f))
                close()
            }
        }

        val outerShieldPath = buildShieldPath(1.00f)
        val whiteRingPath = buildShieldPath(0.90f)
        val innerShieldPath = buildShieldPath(0.81f)

        // 1. Shield layers (no background square — floats directly over dark surface)
        drawPath(path = outerShieldPath, color = LogoShieldNavy)
        drawPath(path = whiteRingPath, color = LogoPureWhite)
        drawPath(path = innerShieldPath, color = LogoShieldCyan)

        // 2. Eye outer contour (deep navy almond)
        val eyeCenterY = 0.48f
        val eyeOuterPath = Path().apply {
            moveTo(px(0.21f), py(eyeCenterY))
            cubicTo(px(0.36f), py(0.255f), px(0.64f), py(0.255f), px(0.79f), py(eyeCenterY))
            cubicTo(px(0.64f), py(0.705f), px(0.36f), py(0.705f), px(0.21f), py(eyeCenterY))
            close()
        }
        drawPath(path = eyeOuterPath, color = LogoShieldNavy)

        // 3. Eye inner sclera contour (white almond — strictly clips the iris, pupil & blink)
        val scleraTopY = 0.295f
        val scleraBottomY = 0.665f
        val scleraPath = Path().apply {
            moveTo(px(0.245f), py(eyeCenterY))
            cubicTo(px(0.38f), py(scleraTopY), px(0.62f), py(scleraTopY), px(0.755f), py(eyeCenterY))
            cubicTo(px(0.62f), py(scleraBottomY), px(0.38f), py(scleraBottomY), px(0.245f), py(eyeCenterY))
            close()
        }

        clipPath(scleraPath) {
            // White sclera base
            drawPath(path = scleraPath, color = LogoPureWhite)

            // 4. Separate round Iris + Pupil layer (sized & bounded so it never leaves the almond contour)
            val maxMoveX = 0.062f * side
            val maxMoveY = 0.026f * side
            val irisCenter = Offset(
                x = px(0.50f) + gazeX.value * maxMoveX,
                y = py(eyeCenterY) + gazeY.value * maxMoveY
            )

            // Outer navy iris border
            drawCircle(
                color = LogoShieldNavy,
                radius = 0.100f * side,
                center = irisCenter
            )
            // Bright cyan iris ring
            drawCircle(
                color = LogoShieldCyan,
                radius = 0.075f * side,
                center = irisCenter
            )
            // Deep navy pupil
            drawCircle(
                color = LogoShieldNavy,
                radius = 0.045f * side,
                center = irisCenter
            )
            // Specular white highlight dot (top-right inside pupil)
            drawCircle(
                color = LogoPureWhite,
                radius = 0.017f * side,
                center = Offset(
                    x = irisCenter.x + 0.020f * side,
                    y = irisCenter.y - 0.020f * side
                )
            )

            // 5. Blink eyelids closing smoothly to the center line
            val blink = blinkProgress.value.coerceIn(0f, 1f)
            if (blink > 0.005f) {
                val eyeTop = py(0.29f)
                val eyeBottom = py(0.67f)
                val midY = py(eyeCenterY)
                val leftX = px(0.20f)
                val rightX = px(0.80f)
                val lidCoverTop = eyeTop + (midY - eyeTop) * blink
                val lidCoverBottom = eyeBottom - (eyeBottom - midY) * blink

                drawRect(
                    color = LogoShieldCyan,
                    topLeft = Offset(leftX, eyeTop),
                    size = androidx.compose.ui.geometry.Size(rightX - leftX, (lidCoverTop - eyeTop).coerceAtLeast(0f))
                )
                drawRect(
                    color = LogoShieldCyan,
                    topLeft = Offset(leftX, lidCoverBottom),
                    size = androidx.compose.ui.geometry.Size(rightX - leftX, (eyeBottom - lidCoverBottom).coerceAtLeast(0f))
                )
                // Navy eyelid seam lines
                val strokeW = 0.022f * side
                drawLine(
                    color = LogoShieldNavy,
                    start = Offset(leftX, lidCoverTop),
                    end = Offset(rightX, lidCoverTop),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = LogoShieldNavy,
                    start = Offset(leftX, lidCoverBottom),
                    end = Offset(rightX, lidCoverBottom),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
        }

        // Re-stroke inner sclera rim lightly for razor-sharp edge antialiasing on moving iris
        drawPath(
            path = scleraPath,
            color = LogoShieldNavy,
            style = Stroke(width = 0.012f * side)
        )
    }
}
