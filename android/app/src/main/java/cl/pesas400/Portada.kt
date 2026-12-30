package cl.pesas400

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

private const val DURACION_MS = 2500

/** Pantalla de inicio. Cubre la app mientras esta carga y empieza a buscar la pesa. */
@Composable
fun Portada(alTerminar: () -> Unit) {
    val avance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        avance.animateTo(1f, tween(DURACION_MS, easing = LinearEasing))
        alTerminar()
    }
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = ((1f - avance.value) * 10).coerceAtMost(1f) }
            .background(Brush.verticalGradient(listOf(Fondo, TarjetaAlta, Primario)))
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val a = size.width
            val b = size.height
            val grande = Path().apply {
                moveTo(-a * 0.1f, b * 0.14f)
                cubicTo(a * 0.5f, b * 0.02f, a * 1.2f, b * 0.22f, a * 0.8f, b * 0.45f)
                cubicTo(a * 0.4f, b * 0.68f, -a * 0.2f, b * 0.70f, a * 0.3f, b * 1.05f)
            }
            drawPath(grande, Lazo.copy(alpha = 0.16f), style = Stroke(64.dp.toPx(), cap = StrokeCap.Round))
            val chico = Path().apply {
                moveTo(a * 0.55f, -b * 0.03f)
                cubicTo(a * 0.6f, b * 0.12f, a * 0.95f, b * 0.12f, a * 1.1f, b * 0.05f)
            }
            drawPath(chico, Lavanda.copy(alpha = 0.35f), style = Stroke(22.dp.toPx(), cap = StrokeCap.Round))
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(32.dp),
        ) {
            Image(
                painterResource(R.drawable.personaje),
                null,
                Modifier.fillMaxWidth(0.95f).aspectRatio(1f)
                    .graphicsLayer {
                        val escala = 0.9f + 0.1f * (avance.value * 6).coerceAtMost(1f)
                        scaleX = escala
                        scaleY = escala
                    }
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(Lavanda, Primario), Offset.Zero)),
            )
            Text("Oh My\nMooscles!", color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.displaySmall)
            LinearProgressIndicator(
                progress = { avance.value },
                modifier = Modifier.width(160.dp),
                color = Durazno,
                trackColor = Color.White.copy(alpha = 0.2f),
                drawStopIndicator = {},
            )
        }
    }
}
