package cl.pesas400

import java.time.LocalDate
import kotlin.math.abs

enum class Zona(val texto: String, val corto: String) {
    SUPERIOR("Parte superior", "Superior"),
    INFERIOR("Parte inferior", "Inferior"),
    COMPLETO("Cuerpo completo", "Completo"),
}

/** Qué significan los kilos anotados en un ejercicio. */
enum class Carga { PESO, POR_LADO, AYUDA, SIN_PESO }

data class Ejercicio(
    val id: Long,
    val nombre: String,
    val zona: Zona,
    val carga: Carga,
    val barraKg: Double? = null,
    val nota: String = "",
    val pausado: Boolean = false,
)

data class Serie(val fecha: Long, val ejercicio: Long, val kg: Double?, val repeticiones: Int, val series: Int = 1)

data class Gimnasio(val ejercicios: List<Ejercicio> = emptyList(), val series: List<Serie> = emptyList()) {
    fun seriesDe(e: Ejercicio) = series.filter { it.ejercicio == e.id }.sortedBy { it.fecha }
}

/** Kilos que mueve el cuerpo en una serie. En una máquina con ayuda es el peso corporal menos la ayuda. */
fun cargaKg(e: Ejercicio, s: Serie, pesos: List<Registro>): Double? {
    val kg = s.kg ?: return null
    return when (e.carga) {
        Carga.PESO -> kg
        Carga.POR_LADO -> 2 * kg + (e.barraKg ?: 0.0)
        Carga.AYUDA -> pesoCorporal(pesos, s.fecha)?.minus(kg)?.takeIf { it > 0 }
        Carga.SIN_PESO -> null
    }
}

/** Promedio de los pesos tomados a menos de 7 días de la fecha o, si no hay, el peso más cercano. */
private fun pesoCorporal(pesos: List<Registro>, fecha: Long): Double? {
    val cercanos = pesos.filter { abs(it.fecha - fecha) <= 7 * DIA }
    return if (cercanos.isNotEmpty()) cercanos.map { it.pesoKg }.average()
    else pesos.minByOrNull { abs(it.fecha - fecha) }?.pesoKg
}

private const val REPETICIONES_ESTIMABLES = 15

/**
 * Peso máximo estimado para una repetición (Epley). Permite comparar series con distinto peso y repeticiones.
 * La ecuación pierde precisión al aumentar las repeticiones, por lo que se aplica hasta 15.
 */
fun maximoKg(e: Ejercicio, s: Serie, pesos: List<Registro>): Double? {
    val carga = cargaKg(e, s, pesos) ?: return null
    return when {
        s.repeticiones == 1 -> carga
        s.repeticiones <= REPETICIONES_ESTIMABLES -> carga * (1 + s.repeticiones / 30.0)
        else -> null
    }
}

/** Evolución de un ejercicio, con el mejor valor de cada día. */
fun indicadoresDe(e: Ejercicio, series: List<Serie>, pesos: List<Registro>, dia: (Long) -> LocalDate): List<Indicador> {
    fun puntos(mejor: (List<Double>) -> Double, valor: (Serie) -> Double?) =
        series.mapNotNull { s -> valor(s)?.let { Punto(s.fecha, it) } }
            .groupBy { dia(it.fecha) }
            .map { (_, delDia) -> Punto(delDia.maxOf { it.fecha }, mejor(delDia.map { it.valor })) }
            .sortedBy { it.fecha }

    val maximo: (List<Double>) -> Double = { it.max() }
    val kilos = when (e.carga) {
        Carga.PESO -> Indicador(Tipo.FUERZA, "Peso", "kg", puntos(maximo) { it.kg })
        Carga.POR_LADO -> Indicador(Tipo.FUERZA, "Peso por lado", "kg", puntos(maximo) { it.kg })
        Carga.AYUDA -> Indicador(Tipo.AYUDA, "Ayuda", "kg", puntos({ it.min() }) { it.kg })
        Carga.SIN_PESO -> null
    }
    return listOfNotNull(
        kilos,
        Indicador(Tipo.REPETICIONES, "Repeticiones", "rep", puntos(maximo) { it.repeticiones.toDouble() }, 0),
        Indicador(Tipo.MAXIMO, "Máximo estimado", "kg", puntos(maximo) { maximoKg(e, it, pesos) }),
    ).filter { it.puntos.isNotEmpty() }
}
