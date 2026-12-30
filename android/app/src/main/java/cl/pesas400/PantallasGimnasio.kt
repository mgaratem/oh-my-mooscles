package cl.pesas400

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

fun iconoDe(zona: Zona): ImageVector = when (zona) {
    Zona.SUPERIOR -> Iconos.Brazo
    Zona.INFERIOR -> Iconos.Muslo
    Zona.COMPLETO -> Iconos.Cuerpo
}

private fun iconoDe(carga: Carga): ImageVector = when (carga) {
    Carga.PESO -> Iconos.Fuerza
    Carga.POR_LADO -> Iconos.Disco
    Carga.AYUDA -> Iconos.Ayuda
    Carga.SIN_PESO -> Iconos.Cuerpo
}

private fun textoDe(carga: Carga) = when (carga) {
    Carga.PESO -> "Peso"
    Carga.POR_LADO -> "Discos por lado"
    Carga.AYUDA -> "Con ayuda"
    Carga.SIN_PESO -> "Sin peso"
}

private fun explicacionDe(carga: Carga) = when (carga) {
    Carga.PESO -> "Anota los kilos de la mancuerna, la barra, la polea o la máquina."
    Carga.POR_LADO -> "Anota los kilos que pones en cada lado de la barra."
    Carga.AYUDA -> "Para dominadas o fondos en una máquina que te descuenta peso. Anota los kilos de ayuda."
    Carga.SIN_PESO -> "Se anotan solo las repeticiones, por ejemplo en flexiones."
}

/** Hasta dos decimales, sin ceros finales: 60, 37,5, 1,25. */
fun kilos(v: Double): String = num(v, 2).trimEnd('0').trimEnd(',')

private fun resumen(e: Ejercicio, s: Serie): String {
    val kg = s.kg?.let(::kilos)
    val peso = when {
        kg == null || e.carga == Carga.SIN_PESO -> ""
        e.carga == Carga.PESO -> "$kg kg × "
        e.carga == Carga.POR_LADO -> "$kg kg por lado × "
        else -> "$kg kg de ayuda × "
    }
    return "$peso${s.repeticiones} rep" + if (s.series > 1) ", ${s.series} series" else ""
}

@Composable
fun PantallaGimnasio(
    gimnasio: Gimnasio,
    zona: Zona,
    alElegirZona: (Zona) -> Unit,
    alAbrir: (Ejercicio) -> Unit,
    alAgregar: () -> Unit,
) {
    var verPausados by remember { mutableStateOf(false) }
    val (pausados, activos) = gimnasio.ejercicios.filter { it.zona == zona }.partition { it.pausado }
    val hoy = momento(ahora()).toLocalDate()
    fun ultima(e: Ejercicio) = gimnasio.seriesDe(e).lastOrNull()
    fun hechoHoy(e: Ejercicio) = ultima(e)?.let { momento(it.fecha).toLocalDate() == hoy } == true

    Encabezado("Gimnasio")
    Desplazable {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Zona.entries.forEach { z -> Opcion(z.corto, z == zona, modifier = Modifier.weight(1f)) { alElegirZona(z) } }
        }
        if (activos.isEmpty()) {
            Aviso(zona.texto, "Agrega los ejercicios que haces. Después, en cada entrenamiento, tocas uno y anotas el peso y las repeticiones.")
        } else {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(zona.texto, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Nota("Hoy: ${activos.count(::hechoHoy)} de ${activos.size}")
            }
            ListaEjercicios(activos, ::ultima, ::hechoHoy, alAbrir)
        }
        BotonPrincipal("Agregar ejercicio", alAgregar, Modifier.fillMaxWidth())
        if (pausados.isNotEmpty()) {
            TextButton(onClick = { verPausados = !verPausados }) {
                Text(if (verPausados) "Ocultar pausados" else "Ver pausados (${pausados.size})")
            }
            if (verPausados) ListaEjercicios(pausados, ::ultima, ::hechoHoy, alAbrir)
        }
    }
}

@Composable
private fun ListaEjercicios(
    lista: List<Ejercicio>,
    ultima: (Ejercicio) -> Serie?,
    hechoHoy: (Ejercicio) -> Boolean,
    alAbrir: (Ejercicio) -> Unit,
) = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(ESQUINA), color = Tarjeta) {
    Column {
        lista.forEachIndexed { i, e ->
            if (i > 0) Separador()
            val s = ultima(e)
            Surface(onClick = { alAbrir(e) }, color = Tarjeta) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconoEnCaja(iconoDe(e.carga))
                    Column(Modifier.weight(1f)) {
                        Text(e.nombre, style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (s == null) "Sin registros" else resumen(e, s),
                            color = TextoSuave, style = MaterialTheme.typography.bodyMedium,
                        )
                        if (e.nota.isNotEmpty()) Nota(e.nota)
                    }
                    if (hechoHoy(e)) Icon(Iconos.Hecho, "Hecho hoy", Modifier.size(22.dp), tint = Durazno)
                    else if (s != null) Nota(momento(s.fecha).format(FORMATO_DIA_MES))
                }
            }
        }
    }
}

@Composable
fun PantallaEjercicio(
    ejercicio: Ejercicio,
    series: List<Serie>,
    pesos: List<Registro>,
    alGuardar: (Serie) -> Unit,
    alEditar: () -> Unit,
    alEliminarSerie: (Serie) -> Unit,
    alVolver: () -> Unit,
) {
    val anterior = series.lastOrNull()
    var peso by remember { mutableStateOf(anterior?.kg?.let(::kilos).orEmpty()) }
    var repeticiones by remember { mutableStateOf(anterior?.repeticiones?.toString().orEmpty()) }
    var cantidad by remember { mutableStateOf((anterior?.series ?: 1).toString()) }
    var indicador by remember { mutableStateOf<String?>(null) }
    var editando by remember { mutableStateOf(false) }
    var porEliminar by remember { mutableStateOf<Fila?>(null) }

    val conPeso = ejercicio.carga != Carga.SIN_PESO
    val kg = leerNumero(peso, 0.5..500.0)
    val veces = repeticiones.trim().toIntOrNull()?.takeIf { it in 1..100 }
    val n = cantidad.trim().toIntOrNull()?.takeIf { it in 1..20 }

    Encabezado(ejercicio.nombre, alVolver) { IconButton(onClick = alEditar) { Icon(Iconos.Editar, "Editar ejercicio") } }
    Desplazable {
        if (ejercicio.nota.isNotEmpty()) Text(ejercicio.nota, color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
        Caja {
            if (anterior != null) Nota("La última vez: ${resumen(ejercicio, anterior)}, ${momento(anterior.fecha).format(FORMATO_FECHA)}")
            if (conPeso) CampoConPasos(
                when (ejercicio.carga) {
                    Carga.POR_LADO -> "Kilos por lado"
                    Carga.AYUDA -> "Kilos de ayuda"
                    else -> "Peso (kg)"
                },
                peso, 2.5, 0.5..500.0, peso.isNotBlank() && kg == null, KeyboardType.Decimal,
            ) { peso = it }
            CampoConPasos("Repeticiones", repeticiones, 1.0, 1.0..100.0, repeticiones.isNotBlank() && veces == null) { repeticiones = it }
            CampoConPasos("Series", cantidad, 1.0, 1.0..20.0, n == null) { cantidad = it }
            BotonPrincipal(
                "Guardar",
                { alGuardar(Serie(ahora(), ejercicio.id, if (conPeso) kg else null, veces!!, n!!)) },
                Modifier.fillMaxWidth().padding(top = 4.dp),
                activo = (kg != null || !conPeso) && veces != null && n != null,
            )
            Nota("Si cambias el peso entre series, guarda un registro por cada peso.")
        }
        if (series.isNotEmpty()) {
            Titulo("Evolución")
            Grafico(indicadoresDe(ejercicio, series, pesos) { momento(it).toLocalDate() }, indicador) { indicador = it }
            Column {
                TituloRegistros(editando) { editando = !editando }
                val filas = series.reversed().map { s ->
                    Fila(s.fecha, iconoDe(ejercicio.carga), resumen(ejercicio, s), "") { alEliminarSerie(s) }
                }
                filas.forEachIndexed { i, f -> FilaRegistro(f, i == 0, i == filas.lastIndex, editando) { porEliminar = f } }
            }
        }
    }
    porEliminar?.let { f -> ConfirmarEliminar(f) { porEliminar = null } }
}

@Composable
private fun CampoConPasos(
    nombre: String,
    valor: String,
    paso: Double,
    rango: ClosedFloatingPointRange<Double>,
    error: Boolean,
    teclado: KeyboardType = KeyboardType.Number,
    alCambiar: (String) -> Unit,
) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    fun mover(cuanto: Double) = alCambiar(kilos(((leerNumero(valor, rango) ?: 0.0) + cuanto).coerceIn(rango)))
    BotonPaso(Iconos.Menos, "Menos $nombre") { mover(-paso) }
    OutlinedTextField(
        value = valor,
        onValueChange = alCambiar,
        label = { Text(nombre) },
        isError = error,
        singleLine = true,
        textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center),
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(),
        keyboardOptions = KeyboardOptions(keyboardType = teclado),
        modifier = Modifier.weight(1f),
    )
    BotonPaso(Iconos.Mas, "Más $nombre") { mover(paso) }
}

@Composable
private fun BotonPaso(icono: ImageVector, descripcion: String, alTocar: () -> Unit) = FilledIconButton(
    onClick = alTocar,
    modifier = Modifier.padding(top = 8.dp).size(52.dp),
    shape = RoundedCornerShape(16.dp),
    colors = IconButtonDefaults.filledIconButtonColors(containerColor = TarjetaAlta, contentColor = Lavanda),
) { Icon(icono, descripcion) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaEditarEjercicio(
    inicial: Ejercicio?,
    existentes: List<Ejercicio>,
    zonaInicial: Zona,
    alGuardar: (Ejercicio) -> Unit,
    alEliminar: () -> Unit,
    alVolver: () -> Unit,
) {
    var nombre by remember { mutableStateOf(inicial?.nombre.orEmpty()) }
    var zona by remember { mutableStateOf(inicial?.zona ?: zonaInicial) }
    var carga by remember { mutableStateOf(inicial?.carga ?: Carga.PESO) }
    var barra by remember { mutableStateOf(inicial?.barraKg?.let(::kilos).orEmpty()) }
    var nota by remember { mutableStateOf(inicial?.nota.orEmpty()) }
    var confirmando by remember { mutableStateOf(false) }

    val limpio = nombre.trim()
    val repetido = existentes.any { it.id != inicial?.id && it.zona == zona && it.nombre.equals(limpio, ignoreCase = true) }
    val barraKg = leerNumero(barra, 0.5..100.0)
    val barraInvalida = carga == Carga.POR_LADO && barra.isNotBlank() && barraKg == null
    val valido = limpio.isNotEmpty() && !repetido && !barraInvalida
    fun ejercicio(pausado: Boolean) = Ejercicio(
        id = inicial?.id ?: ((existentes.maxOfOrNull { it.id } ?: 0) + 1),
        nombre = limpio,
        zona = zona,
        carga = carga,
        barraKg = if (carga == Carga.POR_LADO) barraKg else null,
        nota = nota.trim(),
        pausado = pausado,
    )

    Encabezado(if (inicial == null) "Agregar ejercicio" else "Editar ejercicio", alVolver)
    Desplazable {
        Campo(
            "Nombre", nombre, if (repetido) "Ya tienes un ejercicio con ese nombre" else "Por ejemplo, press de pierna",
            repetido, iconoDe(carga), KeyboardType.Text,
        ) { nombre = it }
        Text("Zona", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Zona.entries.forEach { z -> Opcion(z.texto, z == zona, iconoDe(z)) { zona = z } }
        }
        Text("Cómo se anota el peso", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Carga.entries.forEach { c -> Opcion(textoDe(c), c == carga, iconoDe(c)) { carga = c } }
        }
        Nota(explicacionDe(carga))
        if (carga == Carga.POR_LADO) Campo(
            "Peso de la barra (kg)", barra, "Opcional. Se suma a los discos para calcular tu fuerza", barraInvalida, Iconos.Pesa,
        ) { barra = it }
        Campo("Ajuste o nota", nota, "Opcional, por ejemplo la posición del asiento", false, Iconos.Editar, KeyboardType.Text) { nota = it }
        BotonPrincipal("Guardar", { alGuardar(ejercicio(false)) }, Modifier.fillMaxWidth(), activo = valido)
        if (inicial != null) {
            if (!inicial.pausado) BotonSecundario("Pausar ejercicio", { alGuardar(inicial.copy(pausado = true)) }, Modifier.fillMaxWidth())
            Nota(
                if (inicial.pausado) "Está pausado. Al guardar vuelve a tu lista."
                else "Al pausarlo sale de tu lista y conserva sus registros."
            )
            TextButton(onClick = { confirmando = true }) { Text("Eliminar ejercicio", color = Durazno) }
        }
    }
    if (confirmando) AlertDialog(
        onDismissRequest = { confirmando = false },
        title = { Text("¿Eliminar ${inicial?.nombre}?") },
        text = { Text("Se borran también todos sus registros. No se puede deshacer.") },
        confirmButton = { TextButton(onClick = { confirmando = false; alEliminar() }) { Text("Eliminar") } },
        dismissButton = { TextButton(onClick = { confirmando = false }) { Text("Cancelar") } },
    )
}
