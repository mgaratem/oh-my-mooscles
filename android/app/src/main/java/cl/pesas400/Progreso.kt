package cl.pesas400

data class Medidas(
    val fecha: Long,
    val cinturaCm: Double?,
    val caderaCm: Double?,
    val brazoCm: Double?,
    val musloCm: Double?,
)

data class Cambio(val antes: Double, val ahora: Double) {
    val diferencia: Double get() = ahora - antes
    val porcentaje: Double get() = diferencia / antes * 100
}

/** Mediana del cambio porcentual de los ejercicios de una zona que tienen datos en ambos períodos. */
data class CambioFuerza(val porcentaje: Double, val ejercicios: Int)

enum class Estado {
    FALTAN_DATOS, PESO_BAJA, MUSCULO, MUSCULO_Y_CINTURA, CINTURA, SIN_CAMBIO_CLARO, CINTURA_BAJA, CINTURA_Y_FUERZA_BAJAN
}

data class Progreso(
    val estado: Estado,
    val peso: Cambio?,
    val cintura: Cambio?,
    val cadera: Cambio?,
    val brazo: Cambio?,
    val muslo: Cambio?,
    val fuerza: Map<Zona, CambioFuerza>,
)

const val DIA = 86_400L

/**
 * Compara los 14 días que terminan en el último dato con los datos de 21 a 42 días antes.
 * Devuelve null si falta alguno de los dos períodos o si el último dato tiene más de 42 días.
 */
private fun comparar(puntos: List<Pair<Long, Double>>, ahora: Long, resumir: (List<Double>) -> Double): Cambio? {
    val fin = puntos.maxOfOrNull { it.first } ?: return null
    if (ahora - fin > 42 * DIA) return null
    val recientes = puntos.filter { fin - it.first <= 14 * DIA }.map { it.second }
    val previos = puntos.filter { fin - it.first in 21 * DIA..42 * DIA }.map { it.second }
    if (previos.isEmpty()) return null
    return Cambio(resumir(previos), resumir(recientes))
}

const val INTERVALO_MEDIDAS = 28 * DIA

/** Últimas medidas que permiten evaluar el progreso: la cintura y al menos el brazo o el muslo. */
fun ultimasCompletas(medidas: List<Medidas>): Medidas? =
    medidas.filter { it.cinturaCm != null && (it.brazoCm != null || it.musloCm != null) }.maxByOrNull { it.fecha }

/** Las medidas se piden si faltan o si pasaron 4 semanas. El medio día de margen admite medirse a otra hora. */
fun tocaMedirse(medidas: List<Medidas>, ahora: Long): Boolean =
    ultimasCompletas(medidas)?.let { ahora - it.fecha >= INTERVALO_MEDIDAS - DIA / 2 } ?: true

private fun mediana(valores: List<Double>): Double {
    val orden = valores.sorted()
    return (orden[(orden.size - 1) / 2] + orden[orden.size / 2]) / 2
}

fun evaluarProgreso(
    pesos: List<Registro>,
    medidas: List<Medidas>,
    gimnasio: Gimnasio,
    meta: Meta,
    ahora: Long,
): Progreso {
    fun medida(campo: (Medidas) -> Double?) =
        comparar(medidas.mapNotNull { m -> campo(m)?.let { m.fecha to it } }, ahora) { it.average() }

    val peso = comparar(pesos.map { it.fecha to it.pesoKg }, ahora) { it.average() }
    val cintura = medida { it.cinturaCm }
    val brazo = medida { it.brazoCm }
    val muslo = medida { it.musloCm }
    val fuerza = gimnasio.ejercicios
        .mapNotNull { e ->
            val puntos = gimnasio.seriesDe(e).mapNotNull { s -> maximoKg(e, s, pesos)?.let { s.fecha to it } }
            comparar(puntos, ahora) { it.max() }?.let { e.zona to it.porcentaje }
        }
        .groupBy({ it.first }, { it.second })
        .mapValues { (_, cambios) -> CambioFuerza(mediana(cambios), cambios.size) }

    // Umbrales propios de la app, elegidos para superar la variación habitual al medir con huincha.
    val hayMusculo = (brazo?.diferencia ?: 0.0) >= 0.5 ||
        (muslo?.diferencia ?: 0.0) >= 1.0 ||
        fuerza.values.any { it.porcentaje >= 5.0 }
    val subeCintura = cintura != null && cintura.diferencia >= 2.0
    val bajaCintura = cintura != null && cintura.diferencia <= -2.0
    val sinSenales = brazo == null && muslo == null && fuerza.isEmpty()

    val estado = when {
        meta == Meta.BAJAR_GRASA && bajaCintura ->
            if (fuerza.values.any { it.porcentaje <= -5.0 }) Estado.CINTURA_Y_FUERZA_BAJAN else Estado.CINTURA_BAJA
        peso != null && peso.porcentaje <= -1.0 -> Estado.PESO_BAJA
        peso == null || cintura == null || sinSenales -> Estado.FALTAN_DATOS
        hayMusculo && subeCintura -> Estado.MUSCULO_Y_CINTURA
        hayMusculo -> Estado.MUSCULO
        subeCintura -> Estado.CINTURA
        else -> Estado.SIN_CAMBIO_CLARO
    }
    return Progreso(estado, peso, cintura, medida { it.caderaCm }, brazo, muslo, fuerza)
}
