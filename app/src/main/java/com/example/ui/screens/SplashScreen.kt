package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalAppStrings
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val strings = LocalAppStrings.current
    val logoScale = remember { Animatable(0.76f) }
    val strokeProgress = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch {
            logoScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        }
        launch {
            strokeProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 820, easing = FastOutSlowInEasing)
            )
        }
        launch {
            delay(220L)
            textAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 480)
            )
        }
        delay(1250L)
        onFinished()
    }

    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val bgTop = MaterialTheme.colorScheme.background
    val bgBottom = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(bgTop, bgBottom)))
            .systemBarsPadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(
                modifier = Modifier
                    .size(128.dp)
                    .graphicsLayer {
                        scaleX = logoScale.value
                        scaleY = logoScale.value
                    }
            ) {
                val w = size.width
                val h = size.height

                drawLine(
                    color = primary.copy(alpha = 0.28f),
                    start = Offset(w * 0.14f, h * 0.78f),
                    end = Offset(w * 0.86f, h * 0.78f),
                    strokeWidth = 3.dp.toPx(),
                    cap = StrokeCap.Round
                )

                val fullPath = Path().apply {
                    moveTo(w * 0.20f, h * 0.72f)
                    cubicTo(
                        w * 0.36f, h * 0.72f,
                        w * 0.42f, h * 0.30f,
                        w * 0.56f, h * 0.34f
                    )
                    cubicTo(
                        w * 0.68f, h * 0.38f,
                        w * 0.60f, h * 0.58f,
                        w * 0.78f, h * 0.24f
                    )
                }

                val measure = PathMeasure()
                measure.setPath(fullPath, false)
                val animatedPath = Path()
                measure.getSegment(0f, measure.length * strokeProgress.value, animatedPath, true)

                drawPath(
                    path = animatedPath,
                    brush = Brush.linearGradient(listOf(primary, secondary)),
                    style = Stroke(
                        width = 6.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )

                val nib = Path().apply {
                    moveTo(w * 0.50f, h * 0.12f)
                    lineTo(w * 0.62f, h * 0.32f)
                    lineTo(w * 0.55f, h * 0.46f)
                    lineTo(w * 0.45f, h * 0.46f)
                    lineTo(w * 0.38f, h * 0.32f)
                    close()
                }
                drawPath(path = nib, color = primary.copy(alpha = 0.9f))
                drawCircle(
                    color = bgTop,
                    radius = 3.5.dp.toPx(),
                    center = Offset(w * 0.50f, h * 0.30f)
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = strings.appName,
                style = MaterialTheme.typography.displayLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.graphicsLayer { alpha = textAlpha.value }
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = strings.splashTagline,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { alpha = textAlpha.value }
            )
        }
    }
}
