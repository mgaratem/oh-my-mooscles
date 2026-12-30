package cl.pesas400

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private const val DURACION_MS = 2500
private val Rayo = Color(0xFF8E82F7)

/** Pantalla de inicio. Cubre la app mientras esta carga y empieza a buscar la pesa. */
@Composable
fun Portada(alTerminar: () -> Unit) {
    val avance = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        avance.animateTo(1f, tween(DURACION_MS, easing = LinearEasing))
        alTerminar()
    }
    BoxWithConstraints(
        Modifier.fillMaxSize()
            .graphicsLayer { alpha = ((1f - avance.value) * 10).coerceAtMost(1f) }
            .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent().changes.forEach { it.consume() } } },
    ) {
        val ancho = maxWidth
        Column {
            Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
                Canvas(Modifier.fillMaxSize().background(Primario)) {
                    val radio = size.height * 1.2f
                    val centro = Offset(size.width * 0.55f, size.height * 0.72f)
                    repeat(12) { i ->
                        drawArc(Rayo, i * 30f, 15f, true, centro - Offset(radio, radio), Size(radio * 2, radio * 2))
                    }
                }
                Titulo("OH MY", ancho * 0.185f, Color.White, Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 72.dp))
                Image(
                    painterResource(R.drawable.personaje),
                    null,
                    Modifier.align(Alignment.BottomCenter).requiredWidth(ancho * 1.23f).offset(x = ancho * 0.046f)
                        .graphicsLayer {
                            val escala = 0.9f + 0.1f * (avance.value * 6).coerceAtMost(1f)
                            scaleX = escala
                            scaleY = escala
                            transformOrigin = TransformOrigin(0.5f, 1f)
                        },
                    contentScale = ContentScale.FillWidth,
                )
                Cinta(Modifier.align(Alignment.TopEnd))
            }
            Column(
                Modifier.fillMaxWidth().height(238.dp).background(Fondo).padding(top = 30.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Titulo("MOOSCLES!", ancho * 0.149f, Durazno)
                LinearProgressIndicator(
                    progress = { avance.value },
                    modifier = Modifier.width(160.dp),
                    color = Durazno,
                    trackColor = Color.White.copy(alpha = 0.2f),
                    drawStopIndicator = {},
                )
                Text("Desarrollado por mgaratem", color = TextoTenue, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Cinta de la esquina con el número de versión, por ejemplo "BETA 0.3". Aparece en las versiones terminadas en "-beta". */
@Composable
private fun Cinta(modifier: Modifier) {
    val contexto = LocalContext.current
    val version = remember { contexto.packageManager.getPackageInfo(contexto.packageName, 0).versionName.orEmpty() }
    if (!version.endsWith("-beta")) return
    Box(
        modifier.offset(x = 62.dp, y = 48.dp).rotate(45f).requiredWidth(230.dp).background(Durazno).padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) { Titulo("BETA ${version.removeSuffix("-beta")}", 16.dp, Fondo) }
}

/** El tamaño depende del ancho de la pantalla, para que el título quepa en una línea. */
@Composable
private fun Titulo(texto: String, tamano: Dp, color: Color, modifier: Modifier = Modifier) {
    val letra = with(LocalDensity.current) { tamano.toSp() }
    Text(texto, modifier, color, maxLines = 1, softWrap = false, style = MaterialTheme.typography.displaySmall.copy(fontSize = letra, lineHeight = letra * 1.1f))
}
