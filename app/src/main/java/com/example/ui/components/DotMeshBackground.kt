package com.example.ui.components

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Full-screen subtle dot-mesh background drawn in Compose Canvas.
 * Renders ~34 dots that drift slowly and bounce off screen margins, with thin
 * connecting lines between dots closer than [linkDistance].
 * Automatically pauses when the screen is not resumed or when system animations
 * are disabled to save battery.
 */
@Composable
fun DotMeshBackground(
    modifier: Modifier = Modifier,
    dotCount: Int = 34,
    dotRadius: Dp = 3.dp,
    dotAlpha: Float = 0.30f,
    linkDistance: Dp = 130.dp,
    linkAlpha: Float = 0.12f,
    lineWidth: Dp = 1.dp
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val primaryColor = MaterialTheme.colorScheme.primary

    val dotRadiusPx = with(density) { dotRadius.toPx() }
    val linkDistancePx = with(density) { linkDistance.toPx() }
    val linkDistanceSq = linkDistancePx * linkDistancePx
    val lineWidthPx = with(density) { lineWidth.toPx() }
    val minSpeedPx = with(density) { 10.dp.toPx() }
    val maxSpeedPx = with(density) { 24.dp.toPx() }

    val dotColor = remember(primaryColor, dotAlpha) { primaryColor.copy(alpha = dotAlpha) }
    val lineColor = remember(primaryColor, linkAlpha) { primaryColor.copy(alpha = linkAlpha) }

    var canvasSize by remember { mutableStateOf(IntSize.Zero) }
    var isInitialized by remember { mutableStateOf(false) }
    var frameTick by remember { mutableLongStateOf(0L) }

    val xs = remember(dotCount) { FloatArray(dotCount) }
    val ys = remember(dotCount) { FloatArray(dotCount) }
    val vxs = remember(dotCount) { FloatArray(dotCount) }
    val vys = remember(dotCount) { FloatArray(dotCount) }

    fun readAnimationsEnabled(): Boolean {
        return try {
            Settings.Global.getFloat(
                context.contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            ) > 0f
        } catch (_: Exception) {
            true
        }
    }

    var isResumed by remember(lifecycleOwner) {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var animationsEnabled by remember(context) { mutableStateOf(readAnimationsEnabled()) }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    animationsEnabled = readAnimationsEnabled()
                    isResumed = true
                }
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> {
                    isResumed = false
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Initialize or re-clamp dots whenever canvas dimensions change
    LaunchedEffect(canvasSize, dotCount, dotRadiusPx) {
        val w = canvasSize.width.toFloat()
        val h = canvasSize.height.toFloat()
        if (w <= dotRadiusPx * 2f || h <= dotRadiusPx * 2f) return@LaunchedEffect

        val minX = dotRadiusPx
        val maxX = w - dotRadiusPx
        val minY = dotRadiusPx
        val maxY = h - dotRadiusPx

        if (!isInitialized) {
            val rng = Random(System.nanoTime())
            for (i in 0 until dotCount) {
                xs[i] = minX + rng.nextFloat() * (maxX - minX)
                ys[i] = minY + rng.nextFloat() * (maxY - minY)
                val angle = rng.nextFloat() * (2.0 * Math.PI).toFloat()
                val speed = minSpeedPx + rng.nextFloat() * (maxSpeedPx - minSpeedPx)
                vxs[i] = cos(angle) * speed
                vys[i] = sin(angle) * speed
            }
            isInitialized = true
            frameTick++
        } else {
            for (i in 0 until dotCount) {
                xs[i] = xs[i].coerceIn(minX, maxX)
                ys[i] = ys[i].coerceIn(minY, maxY)
            }
            frameTick++
        }
    }

    // Run animation loop only while screen is visible (resumed) and system animations are enabled
    LaunchedEffect(isResumed, animationsEnabled, isInitialized, canvasSize) {
        if (!isResumed || !animationsEnabled || !isInitialized) return@LaunchedEffect
        val w = canvasSize.width.toFloat()
        val h = canvasSize.height.toFloat()
        if (w <= dotRadiusPx * 2f || h <= dotRadiusPx * 2f) return@LaunchedEffect

        val minX = dotRadiusPx
        val maxX = w - dotRadiusPx
        val minY = dotRadiusPx
        val maxY = h - dotRadiusPx

        var lastNanos = 0L
        while (true) {
            withFrameNanos { nowNanos ->
                if (lastNanos == 0L) {
                    lastNanos = nowNanos
                    return@withFrameNanos
                }
                val dt = ((nowNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = nowNanos

                for (i in 0 until dotCount) {
                    var nx = xs[i] + vxs[i] * dt
                    var ny = ys[i] + vys[i] * dt

                    if (nx <= minX) {
                        nx = minX
                        vxs[i] = kotlin.math.abs(vxs[i])
                    } else if (nx >= maxX) {
                        nx = maxX
                        vxs[i] = -kotlin.math.abs(vxs[i])
                    }

                    if (ny <= minY) {
                        ny = minY
                        vys[i] = kotlin.math.abs(vys[i])
                    } else if (ny >= maxY) {
                        ny = maxY
                        vys[i] = -kotlin.math.abs(vys[i])
                    }

                    xs[i] = nx
                    ys[i] = ny
                }
                frameTick++
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged { canvasSize = it }
    ) {
        // Read frameTick to trigger redraw each frame
        if (frameTick < 0L || !isInitialized) return@Canvas

        // Draw connecting lines first so dots sit crisply on top
        for (i in 0 until dotCount) {
            val xi = xs[i]
            val yi = ys[i]
            for (j in i + 1 until dotCount) {
                val dx = xi - xs[j]
                val dy = yi - ys[j]
                val distSq = dx * dx + dy * dy
                if (distSq < linkDistanceSq) {
                    // Guard against unused import if needed; straight distance comparison avoids sqrt
                    drawLine(
                        color = lineColor,
                        start = Offset(xi, yi),
                        end = Offset(xs[j], ys[j]),
                        strokeWidth = lineWidthPx
                    )
                }
            }
        }

        // Draw dots
        for (i in 0 until dotCount) {
            drawCircle(
                color = dotColor,
                radius = dotRadiusPx,
                center = Offset(xs[i], ys[i])
            )
        }
    }
}
