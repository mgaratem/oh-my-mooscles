package cl.pesas400

import java.time.Instant
import java.time.ZoneId

data class Punto(val fecha: Long, val valor: Double)

enum class Tipo {
    PESO, FUERZA, AYUDA, REPETICIONES, MAXIMO, BRAZO, MUSLO, CADERA, CINTURA, MUSCULO_ESQUELETICO, MASA_MUSCULAR, GRASA, AGUA, PROTEINA, HUESO, METABOLISMO, IMC, PULSO
}

data class Indicador(
    val tipo: Tipo,
    val nombre: String,
    val unidad: String,
    val puntos: List<Punto>,
    val decimales: Int = 1,
    val estimado: Boolean = false,
) {
    val clave: String get() = "$tipo $nombre"
}

/** Series de tiempo de cada indicador que tiene al menos un dato, ordenadas por fecha. */
fun indicadores(historial: List<Registro>, medidas: List<Medidas>, perfil: Perfil): List<Indicador> {
    val detalles = historial.map { r ->
        val fecha = Instant.ofEpochSecond(r.fecha).atZone(ZoneId.systemDefault()).toLocalDate()
        r to calcular(r, perfil, null, null, fecha)
    }

    fun medida(tipo: Tipo, nombre: String, campo: (Medidas) -> Double?) =
        Indicador(tipo, nombre, "cm", medidas.mapNotNull { m -> campo(m)?.let { Punto(m.fecha, it) } })

    fun estimado(tipo: Tipo, nombre: String, unidad: String, decimales: Int = 1, campo: (Composicion) -> Double) = Indicador(
        tipo, nombre, unidad,
        detalles.mapNotNull { (r, d) -> d.composicion?.let { Punto(r.fecha, campo(it)) } },
        decimales, estimado = true,
    )

    val lista = listOf(
        Indicador(Tipo.PESO, "Peso", "kg", historial.map { Punto(it.fecha, it.pesoKg) }),
        medida(Tipo.BRAZO, "Brazo") { it.brazoCm },
        medida(Tipo.MUSLO, "Muslo") { it.musloCm },
        medida(Tipo.CADERA, "Cadera") { it.caderaCm },
        medida(Tipo.CINTURA, "Cintura") { it.cinturaCm },
        estimado(Tipo.MUSCULO_ESQUELETICO, "Músculo esquelético", "kg") { it.musculoEsqueleticoKg },
        estimado(Tipo.MASA_MUSCULAR, "Masa muscular", "kg") { it.masaMuscularKg },
        estimado(Tipo.GRASA, "Grasa", "%") { it.grasaPct },
        estimado(Tipo.AGUA, "Agua", "kg") { it.aguaKg },
        estimado(Tipo.PROTEINA, "Proteína", "kg") { it.proteinaKg },
        estimado(Tipo.HUESO, "Mineral óseo", "kg") { it.mineralOseoKg },
        estimado(Tipo.METABOLISMO, "Metabolismo basal", "kcal", 0) { it.metabolismoKcal },
        Indicador(Tipo.IMC, "IMC", "", detalles.map { (r, d) -> Punto(r.fecha, d.imc) }),
        Indicador(Tipo.PULSO, "Pulso", "lpm", historial.mapNotNull { r -> r.pulso?.let { Punto(r.fecha, it.toDouble()) } }, 0),
    )
    return lista.filter { it.puntos.isNotEmpty() }.map { it.copy(puntos = it.puntos.sortedBy { p -> p.fecha }) }
}

/** Límites del eje vertical. Abarcan al menos un 6 % del valor medio para que la variación diaria no parezca un cambio grande. */
fun limites(valores: List<Double>): ClosedFloatingPointRange<Double> {
    val medio = (valores.min() + valores.max()) / 2
    val mitad = maxOf((valores.max() - valores.min()) * 0.6, medio * 0.03)
    return medio - mitad..medio + mitad
}
