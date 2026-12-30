package cl.pesas400

import java.time.LocalDate
import java.time.Period
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.round

enum class Sexo { FEMENINO, MASCULINO }

enum class Meta { GANAR_MUSCULO, BAJAR_GRASA, MANTENER }

data class Perfil(
    val sexo: Sexo,
    val nacimiento: LocalDate,
    val estaturaCm: Double,
    val meta: Meta,
    val confirmarSiempre: Boolean,
)

/** Error estándar de la masa libre de grasa en Wu et al. 2015. */
const val ERROR_MASA_LIBRE_KG = 3.17

data class Composicion(
    val grasaPct: Double,
    val grasaKg: Double,
    val masaLibreKg: Double,
    val aguaKg: Double,
    val aguaPct: Double,
    val musculoEsqueleticoKg: Double,
    val masaMuscularKg: Double,
    val mineralOseoKg: Double,
    val proteinaKg: Double,
    val metabolismoKcal: Double,
)

data class Indice(val valor: Double, val elevado: Boolean)

/** Resultado de confirmar o no un exceso de grasa con el criterio de la comisión de The Lancet (Rubino et al. 2025). */
enum class Adiposidad { FALTAN_MEDIDAS, SIN_EXCESO, UNA_MEDIDA_ELEVADA, EXCESO }

data class Detalle(
    val imc: Double,
    val composicion: Composicion?,
    val adiposidad: Adiposidad,
    val cinturaCadera: Indice?,
    val cinturaEstatura: Indice?,
)

private fun redondear(v: Double, decimales: Int): Double {
    val f = if (decimales == 2) 100.0 else 10.0
    return round(v * f) / f
}

fun edad(nacimiento: LocalDate, fecha: LocalDate): Int = Period.between(nacimiento, fecha).years

fun calcular(r: Registro, p: Perfil, cinturaCm: Double?, caderaCm: Double?, fecha: LocalDate): Detalle {
    val m = p.estaturaCm / 100
    val mujer = p.sexo == Sexo.FEMENINO
    val imc = redondear(r.pesoKg / (m * m), 1)
    val cintura = cinturaCm?.let { Indice(it, it >= if (mujer) 88.0 else 102.0) }
    val cinturaCadera = if (cinturaCm != null && caderaCm != null) {
        val v = redondear(cinturaCm / caderaCm, 2)
        Indice(v, v >= if (mujer) 0.85 else 0.90)
    } else null
    val cinturaEstatura = cinturaCm?.let {
        val v = redondear(it / p.estaturaCm, 2)
        Indice(v, v >= 0.50)
    }
    return Detalle(
        imc = imc,
        composicion = r.impedanciaBaja?.let { componer(r.pesoKg, it, p, edad(p.nacimiento, fecha)) },
        adiposidad = evaluarAdiposidad(imc, listOf(cintura, cinturaCadera, cinturaEstatura)),
        cinturaCadera = cinturaCadera,
        cinturaEstatura = cinturaEstatura,
    )
}

/** Exceso: IMC sobre 40, IMC desde 30 con una medida elevada, o dos medidas elevadas con cualquier IMC. */
private fun evaluarAdiposidad(imc: Double, medidas: List<Indice?>): Adiposidad {
    val elevadas = medidas.count { it?.elevado == true }
    return when {
        imc > 40 || elevadas >= 2 || (imc >= 30 && elevadas >= 1) -> Adiposidad.EXCESO
        null in medidas -> Adiposidad.FALTAN_MEDIDAS
        elevadas == 1 -> Adiposidad.UNA_MEDIDA_ELEVADA
        else -> Adiposidad.SIN_EXCESO
    }
}

private fun componer(peso: Double, ohm: Double, p: Perfil, edad: Int): Composicion? {
    val mujer = p.sexo == Sexo.FEMENINO
    val indice = p.estaturaCm * p.estaturaCm / ohm

    // Wu et al. 2015: ecuación para medición de pie a pie a 50 kHz, ajustada contra DXA.
    val libre = 13.055 + 0.204 * peso + 0.394 * indice - 0.136 * edad + (if (mujer) 0.0 else 8.125)

    val grasaPct = redondear((peso - libre) / peso * 100, 1)
    if (grasaPct !in 3.0..70.0) return null

    // Proporciones de referencia de la masa libre de grasa (Brozek et al. 1963).
    val hueso = libre * 0.056
    val agua = libre * 0.732
    return Composicion(
        grasaPct = grasaPct,
        grasaKg = peso - libre,
        masaLibreKg = libre,
        aguaKg = agua,
        aguaPct = agua / peso * 100,
        // Janssen et al. 2000, ajustada con electrodos en mano y pie.
        musculoEsqueleticoKg = 0.401 * indice + (if (mujer) 0.0 else 3.825) - 0.071 * edad + 5.102,
        masaMuscularKg = libre - hueso,
        mineralOseoKg = hueso,
        proteinaKg = libre * 0.195,
        // Katch-McArdle.
        metabolismoKcal = 370 + 21.6 * libre,
    )
}

data class Registro(
    val fecha: Long,
    val marcaPesa: Long,
    val pesoKg: Double,
    val pulso: Int?,
    val impedancia1: Double?,
    val impedancia2: Double?,
    val porConfirmar: Boolean = false,
) {
    /** La impedancia disminuye con la frecuencia, por lo que el valor mayor corresponde a la banda de 50 kHz. */
    val impedanciaBaja: Double?
        get() = if (impedancia1 != null && impedancia2 != null) max(impedancia1, impedancia2) else impedancia1
}

enum class Fase { RECIBIENDO, COMPLETA, INCOMPLETA, SOLO_PESO }

/** Tiempo de espera de la segunda lectura. En las mediciones de prueba llegó antes de 20 segundos. */
const val ESPERA_SEGUNDA_LECTURA_MS = 45_000L

fun faseDe(r: Registro, vencida: Boolean): Fase = when {
    r.impedancia1 == null -> Fase.SOLO_PESO
    r.impedancia2 != null -> Fase.COMPLETA
    vencida -> Fase.INCOMPLETA
    else -> Fase.RECIBIENDO
}

/** Diferencia con el último peso confirmado desde la que se pregunta de quién es la medición. */
const val DIFERENCIA_POR_CONFIRMAR_KG = 2.0

/**
 * La pesa envía dos tramas por medición: la primera con el peso y la segunda solo con la otra impedancia.
 * [descartadas] contiene las marcas de las mediciones eliminadas, que la pesa puede volver a emitir.
 */
fun incorporar(
    lista: List<Registro>,
    l: Lectura,
    ahora: Long,
    confirmarSiempre: Boolean,
    descartadas: Set<Long>,
): List<Registro> {
    if (l.pesoKg != null) {
        if (l.marcaPesa in descartadas || lista.any { it.marcaPesa == l.marcaPesa }) return lista
        val habitual = lista.lastOrNull { !it.porConfirmar }?.pesoKg
        val dudosa = confirmarSiempre || habitual == null || abs(l.pesoKg - habitual) > DIFERENCIA_POR_CONFIRMAR_KG
        return lista + Registro(ahora, l.marcaPesa, l.pesoKg, l.pulso, l.impedanciaOhm, null, dudosa)
    }
    if (descartadas.any { it > (lista.lastOrNull()?.marcaPesa ?: 0) && l.marcaPesa - it in 0..120 }) return lista
    val ultimo = lista.lastOrNull() ?: return lista
    if (ultimo.impedancia1 == null || ultimo.impedancia2 != null) return lista
    if (l.marcaPesa - ultimo.marcaPesa !in 0..120) return lista
    return lista.dropLast(1) + ultimo.copy(impedancia2 = l.impedanciaOhm)
}
