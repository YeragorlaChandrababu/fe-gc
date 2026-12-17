package com.fegc.gullycricket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.fegc.gullycricket.R
import kotlinx.coroutines.launch

@Composable
internal fun CricketLaunchScreen() {
    val progress = remember { Animatable(0f) }
    val logoScale = remember { Animatable(0.9f) }
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(Unit) {
        launch { progress.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
        launch { logoScale.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
    }
    Box(Modifier.fillMaxSize().background(colors.background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.size(164.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val stroke = 3.dp.toPx()
                    drawCircle(colors.outlineVariant, radius = size.minDimension / 2 - stroke, style = Stroke(stroke))
                    drawArc(
                        color = colors.primary, startAngle = -90f, sweepAngle = 360f * progress.value,
                        useCenter = false, topLeft = Offset(stroke, stroke),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke * 2, size.height - stroke * 2),
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                // Keep the original launcher artwork untouched; animate only its surrounding ring and scale.
                Image(painterResource(R.mipmap.ic_launcher), contentDescription = "Gully Cricket Pro",
                    modifier = Modifier.size(108.dp).scale(logoScale.value),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit)
            }
            Text("Gully Cricket Pro", style = MaterialTheme.typography.headlineSmall,
                color = colors.onBackground, modifier = Modifier.alpha(progress.value.coerceIn(0.2f, 1f)))
        }
    }
}
