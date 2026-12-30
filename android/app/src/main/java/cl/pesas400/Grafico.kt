package cl.pesas400

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private enum class Periodo(val texto: String, val dias: Int?) { MES("1M", 31), TRIMESTRE("3M", 92), ANIO("1A", 366), TODO("Todo", null) }

@Composable
fun Grafico(lista: List<Indicador>, clave: String?, alElegir: (String) -> Unit) {
    val actual = lista.firstOrNull { it.clave == clave } ?: lista.first()
    var periodo by remember { mutableStateOf(Periodo.TODO) }
    val puntos = remember(actual, periodo) {
        val desde = periodo.dias?.let { ahora() - it * 86_400L }
        actual.puntos.filter { desde == null || it.fecha >= desde }
    }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            lista.forEach { Opcion(it.nombre, it.clave == actual.clave, iconoDe(it.tipo)) { alElegir(it.clave) } }
        }
        Caja {
            if (puntos.isEmpty()) Text("Sin registros en este período.", Modifier.padding(vertical = 80.dp), color = TextoSuave)
            else Curva(actual, puntos)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Periodo.entries.forEach { p -> Opcion(p.texto, p == periodo, modifier = Modifier.weight(1f)) { periodo = p } }
            }
            if (actual.tipo == Tipo.MAXIMO) Nota("Peso máximo estimado para una repetición. Combina el peso y las repeticiones.")
            if (actual.tipo == Tipo.AYUDA) Nota("Menos ayuda significa que mueves más peso.")
            if (actual.estimado) Nota(
                "Estimación con un margen de error amplio. Al ganar músculo, puede contar parte del aumento como grasa."
            )
        }
    }
}

@Composable
private fun Curva(indicador: Indicador, puntos: List<Punto>) {
    fun valor(v: Double) = "${num(v, indicador.decimales)} ${indicador.unidad}".trim()
    var elegido by remember(puntos) { mutableStateOf(puntos.last()) }
    val primero = puntos.first()

    Text(valor(elegido.valor), style = MaterialTheme.typography.displaySmall)
    Text(
        if (elegido == primero) momento(elegido.fecha).format(FORMATO_FECHA)
        else "${conSigno(elegido.valor - primero.valor, indicador.unidad, indicador.decimales)} desde el ${momento(primero.fecha).format(FORMATO_FECHA)}",
        color = Lavanda, style = MaterialTheme.typography.labelLarge,
    )
    if (puntos.size == 1) {
        Nota("La línea aparece desde el segundo registro.", Modifier.padding(vertical = 40.dp))
        return
    }

    val eje = limites(puntos.map { it.valor })
    val duracion = (puntos.last().fecha - primero.fecha).coerceAtLeast(1)
    fun PointerInputScope.elegir(x: Float) {
        val margen = 8.dp.toPx()
        val fecha = primero.fecha + (x - margen) / (size.width - 2 * margen) * duracion
        elegido = puntos.minBy { abs(it.fecha - fecha) }
    }
    Row(Modifier.height(190.dp).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(
            Modifier.weight(1f).fillMaxHeight().padding(vertical = 8.dp)
                .semantics { contentDescription = "Gráfico de ${indicador.nombre}: de ${valor(primero.valor)} a ${valor(puntos.last().valor)}" }
                .pointerInput(puntos) { detectTapGestures { elegir(it.x) } }
                .pointerInput(puntos) { detectHorizontalDragGestures { cambio, _ -> elegir(cambio.position.x) } }
        ) {
            val margen = 8.dp.toPx()
            fun posicion(p: Punto) = Offset(
                margen + (size.width - 2 * margen) * (p.fecha - primero.fecha) / duracion,
                size.height * (1 - (p.valor - eje.start) / (eje.endInclusive - eje.start)).toFloat(),
            )
            listOf(0f, 0.5f, 1f).forEach {
                drawLine(Borde.copy(alpha = 0.6f), Offset(0f, size.height * it), Offset(size.width, size.height * it), 1.dp.toPx())
            }
            val linea = Path().apply {
                puntos.map(::posicion).forEachIndexed { i, o -> if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
            }
            val area = Path().apply {
                addPath(linea)
                lineTo(posicion(puntos.last()).x, size.height)
                lineTo(posicion(primero).x, size.height)
                close()
            }
            drawPath(area, Brush.verticalGradient(listOf(Lavanda.copy(alpha = 0.28f), Color.Transparent)))
            drawPath(linea, Lavanda, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (puntos.size <= 14) puntos.forEach { drawCircle(Lavanda, 4.dp.toPx(), posicion(it)) }
            val marca = posicion(elegido)
            drawLine(TextoTenue, Offset(marca.x, 0f), Offset(marca.x, size.height), 1.dp.toPx())
            drawCircle(Tarjeta, 9.dp.toPx(), marca)
            drawCircle(Durazno, 6.dp.toPx(), marca)
        }
        Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween, horizontalAlignment = Alignment.End) {
            listOf(eje.endInclusive, (eje.start + eje.endInclusive) / 2, eje.start).forEach { Nota(num(it, indicador.decimales)) }
        }
    }
    Nota(momento(elegido.fecha).format(FORMATO_HORA))
}
