package cl.pesas400

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private val EN_INICIO = setOf(Tipo.BRAZO, Tipo.MUSLO, Tipo.CADERA, Tipo.CINTURA, Tipo.PESO)

@Composable
fun PantallaProgreso(
    historial: List<Registro>,
    medicion: Registro?,
    fase: Fase?,
    medidas: List<Medidas>,
    gimnasio: Gimnasio,
    perfil: Perfil,
    estado: String,
    faltaPesa: Boolean,
    faltaPermiso: Boolean,
    alPedirPermiso: () -> Unit,
    alConfirmar: (Registro) -> Unit,
    alDescartar: (Registro) -> Unit,
    alCerrarMedicion: () -> Unit,
    alAbrir: (Pantalla) -> Unit,
    alVerIndicador: (String) -> Unit,
    alVerZona: (Zona) -> Unit,
) {
    Encabezado("Mi progreso")
    Desplazable {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).background(Lavanda, CircleShape))
            Text(estado, color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
        }
        if (faltaPesa) BotonPrincipal("Conectar pesa", { alAbrir(Pantalla.PESA) }, Modifier.fillMaxWidth())
        if (faltaPermiso) BotonPrincipal("Dar permiso", alPedirPermiso)

        val toca = tocaMedirse(medidas, ahora())
        if (medicion != null && fase != null) TarjetaMedicion(
            medicion, fase, toca,
            alAgregarMedidas = { alAbrir(Pantalla.MEDIDAS) },
            alConfirmar = { alConfirmar(medicion) },
            alDescartar = { alDescartar(medicion) },
            alVerDetalle = {
                alCerrarMedicion()
                alAbrir(Pantalla.DETALLE)
            },
            alCerrar = alCerrarMedicion,
        )

        val p = evaluarProgreso(historial, medidas, gimnasio, perfil.meta, ahora())
        if (p.estado == Estado.FALTAN_DATOS) PuntoDePartida(historial, medidas, gimnasio, perfil.meta, toca)
        else Resumen(describir(p.estado, perfil.meta), perfil.meta)

        historial.lastOrNull()?.let { ultimo ->
            val imc = calcular(ultimo, perfil, null, null, momento(ultimo.fecha).toLocalDate()).imc
            if (imc < 18.5) Aviso(
                "Peso bajo para tu estatura",
                "Tu IMC es ${num(imc)}, menor que 18,5. Conviene conversarlo con un profesional de salud.",
            )
        }

        val cuerpo = indicadores(historial, medidas, perfil).filter { it.tipo in EN_INICIO }
            .sortedBy { it.tipo == Tipo.PESO }
            .map { i ->
                val cambio = cambioDe(i, p)
                val nota = if (cambio != null) "en unas 4 semanas" else momento(i.puntos.last().fecha).format(FORMATO_FECHA)
                Ficha(iconoDe(i.tipo), i.nombre, "${num(i.puntos.last().valor)} ${i.unidad}", cambio, nota) { alVerIndicador(i.clave) }
            }
        val fuerza = Zona.entries.mapNotNull { z ->
            val registrados = gimnasio.ejercicios.count { e -> e.zona == z && gimnasio.series.any { it.ejercicio == e.id } }
            val nombre = "Fuerza ${z.texto.lowercase()}"
            val cambio = p.fuerza[z]
            when {
                cambio != null -> Ficha(
                    iconoDe(z), nombre, conSigno(cambio.porcentaje, "%", 0), null, "en unas 4 semanas, ${ejercicios(cambio.ejercicios)}",
                ) { alVerZona(z) }
                registrados > 0 -> Ficha(iconoDe(z), nombre, ejercicios(registrados), null, "Reuniendo datos para comparar") { alVerZona(z) }
                else -> null
            }
        }
        val fichas = fuerza + cuerpo
        if (fichas.isNotEmpty()) {
            Titulo("Tus indicadores")
            fichas.chunked(2).forEach { fila ->
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    fila.forEach { TarjetaFicha(it, Modifier.weight(1f).fillMaxHeight()) }
                    if (fila.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (p.fuerza.isNotEmpty()) Nota(
                "La fuerza muestra el cambio del ejercicio que queda al medio entre los que más y menos variaron. En las " +
                    "primeras semanas también sube por aprender la técnica."
            )
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (toca) BotonPrincipal("Agregar medidas", { alAbrir(Pantalla.MEDIDAS) }, Modifier.weight(1f))
            BotonSecundario("Ir al gimnasio", { alAbrir(Pantalla.GIMNASIO) }, Modifier.weight(1f))
        }
        Nota(
            "Basta con pesarte 1 a 3 veces por semana y tomar las medidas cada 4 semanas. Hazlo en ayunas, a la misma " +
                "hora y antes de entrenar."
        )
    }
}

@Composable
private fun TarjetaMedicion(
    r: Registro,
    fase: Fase,
    pedirMedidas: Boolean,
    alAgregarMedidas: () -> Unit,
    alConfirmar: () -> Unit,
    alDescartar: () -> Unit,
    alVerDetalle: () -> Unit,
    alCerrar: () -> Unit,
) = Caja {
    val (titulo, detalle) = when (fase) {
        Fase.RECIBIENDO -> "Recibiendo tu medición" to "Quédate quieta sobre la pesa. Te avisaré aquí cuando termine."
        Fase.COMPLETA -> "Medición completa" to "Ya puedes bajarte de la pesa."
        Fase.INCOMPLETA -> "Medición guardada" to "La segunda lectura no llegó. La composición se calcula con la primera."
        Fase.SOLO_PESO -> "Peso recibido" to "Sin zapatos ni calcetines también se mide la composición."
    }
    Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(titulo, style = MaterialTheme.typography.titleLarge)
        Text(detalle, color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
    }
    Text("${num(r.pesoKg)} kg", style = MaterialTheme.typography.displaySmall)
    Paso("Peso", Avance.LISTO)
    Paso("Pulso", if (r.pulso != null) Avance.LISTO else Avance.SIN_DATO, r.pulso?.let { "$it lpm" })
    Paso("Primera lectura de composición", if (r.impedancia1 != null) Avance.LISTO else Avance.SIN_DATO)
    Paso(
        "Segunda lectura de composición",
        when {
            r.impedancia2 != null -> Avance.LISTO
            fase == Fase.RECIBIENDO -> Avance.EN_CURSO
            else -> Avance.SIN_DATO
        },
    )
    if (fase == Fase.RECIBIENDO) return@Caja
    if (r.porConfirmar) {
        Text("¿Esta medición es tuya?", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        Nota(momento(r.fecha).format(FORMATO_HORA))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonPrincipal("Sí, es mía", alConfirmar, Modifier.weight(1f))
            BotonSecundario("Descartar", alDescartar, Modifier.weight(1f))
        }
    } else if (pedirMedidas) {
        Text("Ahora, tus medidas", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        Text(
            "Con una huincha, mide tu cintura, cadera, brazo y muslo. Se piden cada 4 semanas.",
            color = TextoSuave, style = MaterialTheme.typography.bodyMedium,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BotonPrincipal("Agregar", alAgregarMedidas, Modifier.weight(1f))
            BotonSecundario("Ahora no", alCerrar, Modifier.weight(1f))
        }
    } else Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotonPrincipal("Ver detalle", alVerDetalle, Modifier.weight(1f))
        BotonSecundario("Cerrar", alCerrar, Modifier.weight(1f))
    }
}

private enum class Avance { LISTO, EN_CURSO, SIN_DATO }

@Composable
private fun Paso(nombre: String, avance: Avance, valor: String? = null) =
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        when (avance) {
            Avance.LISTO -> Icon(Iconos.Hecho, null, Modifier.size(20.dp), tint = Durazno)
            Avance.EN_CURSO -> CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            Avance.SIN_DATO -> Icon(Iconos.Menos, null, Modifier.size(20.dp), tint = TextoTenue)
        }
        Text(nombre, Modifier.weight(1f), color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
        Text(
            when (avance) {
                Avance.LISTO -> valor ?: "Listo"
                Avance.EN_CURSO -> "Recibiendo…"
                Avance.SIN_DATO -> valor ?: "Sin dato"
            },
            style = MaterialTheme.typography.labelLarge,
        )
    }

private fun cambioDe(i: Indicador, p: Progreso): String? = when (i.tipo) {
    Tipo.BRAZO -> p.brazo?.let { conSigno(it.diferencia, i.unidad) }
    Tipo.MUSLO -> p.muslo?.let { conSigno(it.diferencia, i.unidad) }
    Tipo.CADERA -> p.cadera?.let { conSigno(it.diferencia, i.unidad) }
    Tipo.CINTURA -> p.cintura?.let { conSigno(it.diferencia, i.unidad) }
    else -> p.peso?.let { conSigno(it.diferencia, i.unidad) }
}

fun ejercicios(n: Int) = if (n == 1) "1 ejercicio" else "$n ejercicios"

private class Ficha(
    val icono: ImageVector,
    val nombre: String,
    val valor: String,
    val cambio: String?,
    val nota: String,
    val alTocar: () -> Unit,
)

@Composable
private fun TarjetaFicha(f: Ficha, modifier: Modifier) =
    Surface(f.alTocar, modifier, shape = RoundedCornerShape(ESQUINA), color = Tarjeta) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            IconoEnCaja(f.icono)
            Text(f.nombre, Modifier.padding(top = 8.dp), color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
            Text(f.valor, style = MaterialTheme.typography.titleLarge)
            if (f.cambio != null) Text(f.cambio, color = Lavanda, style = MaterialTheme.typography.labelLarge)
            Nota(f.nota)
        }
    }

private fun textoDe(meta: Meta) = when (meta) {
    Meta.GANAR_MUSCULO -> "Ganar músculo"
    Meta.BAJAR_GRASA -> "Bajar grasa"
    Meta.MANTENER -> "Mantener"
}

@Composable
private fun PuntoDePartida(historial: List<Registro>, medidas: List<Medidas>, gimnasio: Gimnasio, meta: Meta, toca: Boolean) {
    val completas = ultimasCompletas(medidas)
    val texto = when {
        historial.isEmpty() -> "Tu punto de partida" to "Pésate con la app abierta. Al terminar te pediré las medidas."
        completas == null -> "Tu punto de partida" to "Faltan tus medidas: la cintura y al menos el brazo o el muslo."
        toca -> "Toca medirte de nuevo" to "Pasaron 4 semanas desde tus últimas medidas. Te las pediré cuando te peses."
        else -> "¡Mooscles en proceso!" to "Me falta tu segunda medición para saber cuánto ${if (meta == Meta.GANAR_MUSCULO) "creciste" else "cambiaste"}. " +
            "Toca desde el ${momento(completas.fecha + INTERVALO_MEDIDAS).format(FORMATO_FECHA)}, cuando te peses."
    }
    Resumen(texto, meta) {
        Paso("Peso", if (historial.isEmpty()) Avance.SIN_DATO else Avance.LISTO, if (historial.isEmpty()) "Pendiente" else null)
        Paso("Medidas", if (toca) Avance.SIN_DATO else Avance.LISTO, if (toca) "Pendiente" else null)
        Paso("Fuerza", if (gimnasio.series.isEmpty()) Avance.SIN_DATO else Avance.LISTO, if (gimnasio.series.isEmpty()) "Opcional" else null)
    }
}

@Composable
private fun Resumen(texto: Pair<String, String>, meta: Meta, pasos: @Composable () -> Unit = {}) {
    val (titulo, detalle) = texto
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(TarjetaAlta)) {
        Canvas(Modifier.matchParentSize()) {
            val a = size.width
            val b = size.height
            val grande = Path().apply {
                moveTo(a * 0.52f, -b * 0.15f)
                cubicTo(a * 0.60f, b * 0.45f, a * 1.02f, b * 0.05f, a * 0.92f, b * 0.42f)
                cubicTo(a * 0.84f, b * 0.72f, a * 0.66f, b * 0.80f, a * 1.10f, b * 1.02f)
            }
            drawPath(grande, Lazo.copy(alpha = 0.16f), style = Stroke(30.dp.toPx(), cap = StrokeCap.Round))
            val chico = Path().apply {
                moveTo(a * 0.70f, -b * 0.10f)
                cubicTo(a * 0.74f, b * 0.22f, a * 0.94f, b * 0.20f, a * 1.08f, b * 0.10f)
            }
            drawPath(chico, Lavanda.copy(alpha = 0.30f), style = Stroke(12.dp.toPx(), cap = StrokeCap.Round))
        }
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Meta: ${textoDe(meta).lowercase()}",
                Modifier.background(Durazno, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
                color = Fondo, style = MaterialTheme.typography.labelMedium,
            )
            Text(titulo, style = MaterialTheme.typography.headlineSmall)
            Text(detalle, color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
            pasos()
        }
    }
}

private fun describir(e: Estado, meta: Meta): Pair<String, String> = when (e) {
    Estado.FALTAN_DATOS ->
        "Reuniendo datos" to "Para comparar se necesitan registros con unas 4 semanas de diferencia."
    Estado.MUSCULO ->
        "Compatible con ganancia de músculo" to "Subieron tus medidas o tu fuerza y la cintura sigue estable."
    Estado.MUSCULO_Y_CINTURA ->
        "Señales de músculo, con más cintura" to "Subieron tus medidas o tu fuerza, y también la cintura. Parte puede ser " +
            "grasa, algo que puede ocurrir al comer más."
    Estado.CINTURA ->
        "Subió la cintura" to "Parte puede ser grasa, algo que puede ocurrir al comer más. El brazo, el muslo y la fuerza " +
            "aún no muestran un cambio claro."
    Estado.SIN_CAMBIO_CLARO ->
        (if (meta == Meta.MANTENER) "Te mantienes estable" else "Sin un cambio claro todavía") to "Las diferencias son menores que la variación habitual al medir."
    Estado.PESO_BAJA ->
        "Bajó tu peso" to when (meta) {
            Meta.GANAR_MUSCULO -> "Si no lo buscabas, revisa si estás comiendo lo suficiente para ganar músculo."
            Meta.BAJAR_GRASA -> "La cintura aún no muestra una baja clara. Parte del cambio puede ser agua o músculo."
            Meta.MANTENER -> "Si no lo buscabas, revisa si estás comiendo lo suficiente."
        }
    Estado.CINTURA_BAJA ->
        "Compatible con pérdida de grasa" to "Bajó tu cintura. Registrar la fuerza ayuda a saber si conservas el músculo."
    Estado.CINTURA_Y_FUERZA_BAJAN ->
        "Bajaron la cintura y la fuerza" to "Parte de lo perdido puede ser músculo. Conviene bajar más lento y mantener el " +
            "entrenamiento de fuerza."
}

@Composable
fun PantallaDetalle(r: Registro?, medidas: List<Medidas>, perfil: Perfil) {
    Encabezado("Detalle técnico")
    Desplazable {
        if (r == null) {
            Aviso("Todavía no hay mediciones", "Pésate sin zapatos ni calcetines, con la app abierta.")
            return@Desplazable
        }
        val cintura = medidas.lastOrNull { it.cinturaCm != null }?.cinturaCm
        val cadera = medidas.lastOrNull { it.caderaCm != null }?.caderaCm
        val d = calcular(r, perfil, cintura, cadera, momento(r.fecha).toLocalDate())
        Nota("Medición del ${momento(r.fecha).format(FORMATO_HORA)}")

        Titulo("Composición estimada")
        val c = d.composicion
        if (c == null) {
            Nota("Esta medición no permite estimar la composición. Pésate sin zapatos ni calcetines.")
        } else {
            val margen = ERROR_MASA_LIBRE_KG / r.pesoKg * 100
            Nota(
                "Al ganar músculo, esta estimación puede contar parte del aumento como grasa. Para seguir tu avance, usa " +
                    "las medidas y la fuerza."
            )
            ListaDatos(
                listOf(
                    Dato(Iconos.Cuerpo, "Músculo esquelético", "${num(c.musculoEsqueleticoKg)} kg"),
                    Dato(Iconos.Capas, "Masa muscular", "${num(c.masaMuscularKg)} kg"),
                    Dato(Iconos.Persona, "Masa libre de grasa", "${num(c.masaLibreKg)} kg", "Error típico de ±${num(ERROR_MASA_LIBRE_KG)} kg"),
                    Dato(iconoDe(Tipo.GRASA), "Grasa", "${num(c.grasaPct)} %", "Entre ${num(c.grasaPct - margen, 0)} y ${num(c.grasaPct + margen, 0)} % por el error de la ecuación"),
                    Dato(iconoDe(Tipo.AGUA), "Agua", "${num(c.aguaKg)} kg", "${num(c.aguaPct)} % del peso"),
                    Dato(iconoDe(Tipo.PROTEINA), "Proteína", "${num(c.proteinaKg)} kg"),
                    Dato(iconoDe(Tipo.HUESO), "Mineral óseo", "${num(c.mineralOseoKg)} kg"),
                    Dato(iconoDe(Tipo.METABOLISMO), "Metabolismo basal", "${num(c.metabolismoKcal, 0)} kcal"),
                )
            )
            Nota("Agua, proteína y mineral óseo son proporciones fijas de la masa libre de grasa.")
        }

        Titulo("Índices")
        ListaDatos(
            listOfNotNull(
                Dato(iconoDe(Tipo.IMC), "IMC", num(d.imc), "Usa solo peso y estatura, sin distinguir músculo de grasa"),
                d.cinturaEstatura?.let { Dato(iconoDe(Tipo.CINTURA), "Cintura/estatura", num(it.valor, 2)) },
                d.cinturaCadera?.let { Dato(iconoDe(Tipo.CADERA), "Cintura/cadera", num(it.valor, 2)) },
                r.pulso?.let { Dato(iconoDe(Tipo.PULSO), "Pulso al medir", "$it lpm") },
            )
        )
        Aviso(
            "Criterio de The Lancet (2025)",
            when (d.adiposidad) {
                Adiposidad.FALTAN_MEDIDAS -> "Agrega tu cintura y tu cadera para evaluarlo."
                Adiposidad.SIN_EXCESO -> "No indica exceso de grasa."
                Adiposidad.UNA_MEDIDA_ELEVADA -> "Una medida está sobre su límite. Una sola no confirma exceso de grasa."
                Adiposidad.EXCESO -> "Se cumple el criterio de exceso de grasa. Saber si afecta tu salud requiere una evaluación clínica."
            },
        )
        Nota("No reemplaza una evaluación de salud.")
    }
}

class Fila(val fecha: Long, val icono: ImageVector, val titulo: String, val detalle: String, val eliminar: () -> Unit)

@Composable
fun PantallaHistorial(
    historial: List<Registro>,
    medidas: List<Medidas>,
    perfil: Perfil,
    indicador: String?,
    alElegirIndicador: (String) -> Unit,
    alAgregarMedidas: () -> Unit,
    alEliminarPeso: (Registro) -> Unit,
    alEliminarMedidas: (Medidas) -> Unit,
) {
    var editando by remember { mutableStateOf(false) }
    var porEliminar by remember { mutableStateOf<Fila?>(null) }
    val filas = (
        historial.map { Fila(it.fecha, Iconos.Pesa, "Peso", "${num(it.pesoKg)} kg") { alEliminarPeso(it) } } +
            medidas.map { m ->
                val valores = listOf("Cintura" to m.cinturaCm, "Cadera" to m.caderaCm, "Brazo" to m.brazoCm, "Muslo" to m.musloCm)
                    .mapNotNull { (nombre, v) -> v?.let { "$nombre ${num(it)}" } }
                Fila(m.fecha, Iconos.Cintura, "Medidas", valores.joinToString(", ") + " cm") { alEliminarMedidas(m) }
            }
        ).sortedByDescending { it.fecha }

    Encabezado("Historial") { TextButton(onClick = alAgregarMedidas) { Text("Agregar medidas") } }
    if (filas.isEmpty()) {
        Aviso("Todavía no hay registros", "Aquí verás la evolución de tu peso y tus medidas.")
        return
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Grafico(indicadores(historial, medidas, perfil), indicador, alElegirIndicador) }
        item { TituloRegistros(editando) { editando = !editando } }
        itemsIndexed(filas) { i, f -> FilaRegistro(f, i == 0, i == filas.lastIndex, editando) { porEliminar = f } }
    }
    porEliminar?.let { f -> ConfirmarEliminar(f) { porEliminar = null } }
}

@Composable
fun TituloRegistros(editando: Boolean, alCambiar: () -> Unit) =
    Row(Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Registros", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = alCambiar) { Text(if (editando) "Listo" else "Editar") }
    }

@Composable
fun FilaRegistro(f: Fila, primera: Boolean, ultima: Boolean, editando: Boolean, alEliminar: () -> Unit) {
    val arriba = if (primera) ESQUINA else 0.dp
    val abajo = if (ultima) ESQUINA else 0.dp
    Surface(shape = RoundedCornerShape(arriba, arriba, abajo, abajo), color = Tarjeta) {
        Column {
            if (!primera) Separador()
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                IconoEnCaja(f.icono)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(f.titulo, style = MaterialTheme.typography.titleMedium)
                    if (f.detalle.isNotEmpty()) Text(f.detalle, color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
                    Nota(momento(f.fecha).format(FORMATO_HORA))
                }
                if (editando) IconButton(onClick = alEliminar) { Icon(Iconos.Eliminar, "Eliminar ${f.titulo}", tint = Durazno) }
            }
        }
    }
}

@Composable
fun ConfirmarEliminar(f: Fila, alCerrar: () -> Unit) = AlertDialog(
    onDismissRequest = alCerrar,
    title = { Text("¿Eliminar el registro?") },
    text = {
        val texto = listOf(f.titulo, f.detalle).filter { it.isNotEmpty() }.joinToString(": ")
        Text("$texto, del ${momento(f.fecha).format(FORMATO_HORA)}. No se puede deshacer.")
    },
    confirmButton = { TextButton(onClick = { alCerrar(); f.eliminar() }) { Text("Eliminar") } },
    dismissButton = { TextButton(onClick = alCerrar) { Text("Cancelar") } },
)

@Composable
fun PantallaMedidas(alGuardar: (Medidas) -> Unit, alVolver: () -> Unit) {
    var cintura by remember { mutableStateOf("") }
    var cadera by remember { mutableStateOf("") }
    var brazo by remember { mutableStateOf("") }
    var muslo by remember { mutableStateOf("") }

    val cinturaCm = leerNumero(cintura, 40.0..200.0)
    val caderaCm = leerNumero(cadera, 50.0..220.0)
    val brazoCm = leerNumero(brazo, 15.0..70.0)
    val musloCm = leerNumero(muslo, 25.0..110.0)
    val campos = listOf(cintura to cinturaCm, cadera to caderaCm, brazo to brazoCm, muslo to musloCm)

    Encabezado("Agregar medidas", alVolver)
    Desplazable {
        Text(
            "Mide siempre en el mismo punto y del mismo lado, con la huincha pegada a la piel sin apretar.",
            color = TextoSuave, style = MaterialTheme.typography.bodyMedium,
        )
        Campo("Cintura (cm)", cintura, "A media altura entre la última costilla y la cadera", cintura.isNotBlank() && cinturaCm == null, Iconos.Cintura) { cintura = it }
        Campo("Cadera (cm)", cadera, "En la parte más ancha", cadera.isNotBlank() && caderaCm == null, Iconos.Cadera) { cadera = it }
        Campo("Brazo contraído (cm)", brazo, "En la parte más gruesa, con el codo doblado", brazo.isNotBlank() && brazoCm == null, Iconos.Brazo) { brazo = it }
        Campo("Muslo (cm)", muslo, "A media altura entre la ingle y la rodilla, de pie", muslo.isNotBlank() && musloCm == null, Iconos.Muslo) { muslo = it }
        BotonPrincipal(
            "Guardar",
            { alGuardar(Medidas(ahora(), cinturaCm, caderaCm, brazoCm, musloCm)) },
            Modifier.fillMaxWidth(),
            activo = campos.any { it.second != null } && campos.none { it.first.isNotBlank() && it.second == null },
        )
    }
}

fun leerNumero(texto: String, rango: ClosedFloatingPointRange<Double>): Double? =
    texto.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in rango }

private val UN_DIA_MS = DIA * 1000

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectorNacimiento(fecha: LocalDate?, alElegir: (LocalDate) -> Unit) {
    var abierto by remember { mutableStateOf(false) }
    Box {
        Campo("Fecha de nacimiento", fecha?.format(FORMATO_DIA).orEmpty(), "Desde 18 años", false, Iconos.Calendario) {}
        Box(
            Modifier.matchParentSize().clip(RoundedCornerShape(16.dp))
                .clickable(onClickLabel = "Elegir", role = Role.Button) { abierto = true }
                .semantics { contentDescription = "Elegir fecha de nacimiento" }
        )
    }
    if (!abierto) return
    val hoy = LocalDate.now()
    val estado = rememberDatePickerState(
        initialSelectedDateMillis = fecha?.let { it.toEpochDay() * UN_DIA_MS },
        initialDisplayedMonthMillis = (fecha ?: hoy.minusYears(30)).toEpochDay() * UN_DIA_MS,
        yearRange = hoy.year - 110..hoy.year - 18,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = edad(LocalDate.ofEpochDay(utcTimeMillis / UN_DIA_MS), hoy) in 18..110
        },
    )
    DatePickerDialog(
        onDismissRequest = { abierto = false },
        confirmButton = {
            TextButton(
                onClick = {
                    alElegir(LocalDate.ofEpochDay(estado.selectedDateMillis!! / UN_DIA_MS))
                    abierto = false
                },
                enabled = estado.selectedDateMillis != null,
            ) { Text("Aceptar") }
        },
        dismissButton = { TextButton(onClick = { abierto = false }) { Text("Cancelar") } },
    ) {
        DatePicker(
            estado,
            Modifier.verticalScroll(rememberScrollState()),
            title = { Text("Toca el mes y el año para cambiarlos", Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaPerfil(inicial: Perfil?, pesa: Pesa?, alConectarPesa: () -> Unit, alGuardar: (Perfil) -> Unit) {
    var sexo by remember { mutableStateOf(inicial?.sexo) }
    var nacimiento by remember { mutableStateOf(inicial?.nacimiento) }
    var estatura by remember { mutableStateOf(inicial?.estaturaCm?.let { num(it) }.orEmpty()) }
    var meta by remember { mutableStateOf(inicial?.meta) }
    var confirmarSiempre by remember { mutableStateOf(inicial?.confirmarSiempre ?: false) }

    val cm = leerNumero(estatura, 120.0..230.0)

    Encabezado("Tu perfil")
    Desplazable {
        Text("Meta", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Meta.entries.forEach { Opcion(textoDe(it), it == meta) { meta = it } }
        }
        if (meta != null) Nota(
            "Para seguir esta meta se usan tu peso, tus medidas con huincha (cintura, cadera, brazo y muslo) y tu fuerza. Las " +
                "medidas se piden la primera vez que te pesas y después cada 4 semanas."
        )
        Text("Sexo usado en las ecuaciones", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Opcion("Femenino", sexo == Sexo.FEMENINO) { sexo = Sexo.FEMENINO }
            Opcion("Masculino", sexo == Sexo.MASCULINO) { sexo = Sexo.MASCULINO }
        }
        SelectorNacimiento(nacimiento) { nacimiento = it }
        Campo("Estatura (cm)", estatura, "Entre 120 y 230", estatura.length >= 3 && cm == null, Iconos.Cuerpo) { estatura = it }
        Caja {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Preguntar siempre si la medición es mía", style = MaterialTheme.typography.titleMedium)
                    Nota("Actívalo si otra persona usa la pesa y pesa parecido a ti.")
                }
                Switch(confirmarSiempre, { confirmarSiempre = it })
            }
        }
        BotonPrincipal(
            "Guardar",
            { alGuardar(Perfil(sexo!!, nacimiento!!, cm!!, meta!!, confirmarSiempre)) },
            Modifier.fillMaxWidth(),
            activo = sexo != null && nacimiento != null && cm != null && meta != null,
        )
        if (inicial != null) Caja {
            Text("Tu pesa", style = MaterialTheme.typography.titleMedium)
            Text(pesa?.nombre ?: "Sin conectar", color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
            BotonSecundario(if (pesa == null) "Conectar pesa" else "Cambiar pesa", alConectarPesa, Modifier.fillMaxWidth())
        }
    }
}
