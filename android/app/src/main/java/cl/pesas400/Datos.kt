package cl.pesas400

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import org.json.JSONArray
import org.json.JSONObject

/** Guarda el perfil, la pesa y los registros en el almacenamiento privado de la app. */
class Datos(contexto: Context) {
    private val archivoPerfil = File(contexto.filesDir, "perfil.json")
    private val archivoPesa = File(contexto.filesDir, "pesa.json")
    private val archivoHistorial = File(contexto.filesDir, "historial.json")
    private val archivoMedidas = File(contexto.filesDir, "medidas.json")
    private val archivoEjercicios = File(contexto.filesDir, "ejercicios.json")
    private val archivoSeries = File(contexto.filesDir, "series.json")

    fun leerPerfil(): Perfil? {
        if (!archivoPerfil.exists()) return null
        val j = JSONObject(archivoPerfil.readText())
        return Perfil(
            sexo = Sexo.valueOf(j.getString("sexo")),
            nacimiento = LocalDate.parse(j.getString("nacimiento")),
            estaturaCm = j.getDouble("estaturaCm"),
            meta = Meta.valueOf(j.getString("meta")),
            confirmarSiempre = j.getBoolean("confirmarSiempre"),
        )
    }

    fun guardarPerfil(p: Perfil) = escribir(
        archivoPerfil,
        JSONObject()
            .put("sexo", p.sexo.name)
            .put("nacimiento", p.nacimiento.toString())
            .put("estaturaCm", p.estaturaCm)
            .put("meta", p.meta.name)
            .put("confirmarSiempre", p.confirmarSiempre)
            .toString(),
    )

    fun leerPesa(): Pesa? {
        if (!archivoPesa.exists()) return null
        val j = JSONObject(archivoPesa.readText())
        return crearPesa(j.getString("nombre"), j.getString("mac"), j.getString("clave"))
    }

    fun guardarPesa(p: Pesa) = escribir(
        archivoPesa,
        JSONObject().put("nombre", p.nombre).put("mac", p.mac).put("clave", p.clave).toString(),
    )

    fun leerHistorial(): List<Registro> = leerLista(archivoHistorial) { j ->
        Registro(
            fecha = j.getLong("fecha"),
            marcaPesa = j.getLong("marcaPesa"),
            pesoKg = j.getDouble("pesoKg"),
            pulso = if (j.has("pulso")) j.getInt("pulso") else null,
            impedancia1 = j.decimal("impedancia1"),
            impedancia2 = j.decimal("impedancia2"),
            porConfirmar = j.getBoolean("porConfirmar"),
        )
    }

    fun guardarHistorial(lista: List<Registro>) = guardarLista(archivoHistorial, lista) {
        JSONObject()
            .put("fecha", it.fecha)
            .put("marcaPesa", it.marcaPesa)
            .put("pesoKg", it.pesoKg)
            .put("pulso", it.pulso)
            .put("impedancia1", it.impedancia1)
            .put("impedancia2", it.impedancia2)
            .put("porConfirmar", it.porConfirmar)
    }

    fun leerMedidas(): List<Medidas> = leerLista(archivoMedidas) { j ->
        Medidas(
            fecha = j.getLong("fecha"),
            cinturaCm = j.decimal("cinturaCm"),
            caderaCm = j.decimal("caderaCm"),
            brazoCm = j.decimal("brazoCm"),
            musloCm = j.decimal("musloCm"),
        )
    }

    fun guardarMedidas(lista: List<Medidas>) = guardarLista(archivoMedidas, lista) {
        JSONObject()
            .put("fecha", it.fecha)
            .put("cinturaCm", it.cinturaCm)
            .put("caderaCm", it.caderaCm)
            .put("brazoCm", it.brazoCm)
            .put("musloCm", it.musloCm)
    }

    fun leerEjercicios(): List<Ejercicio> = leerLista(archivoEjercicios) { j ->
        Ejercicio(
            id = j.getLong("id"),
            nombre = j.getString("nombre"),
            zona = Zona.valueOf(j.getString("zona")),
            carga = Carga.valueOf(j.getString("carga")),
            barraKg = j.decimal("barraKg"),
            nota = j.getString("nota"),
            pausado = j.getBoolean("pausado"),
        )
    }

    fun guardarEjercicios(lista: List<Ejercicio>) = guardarLista(archivoEjercicios, lista) {
        JSONObject()
            .put("id", it.id)
            .put("nombre", it.nombre)
            .put("zona", it.zona.name)
            .put("carga", it.carga.name)
            .put("barraKg", it.barraKg)
            .put("nota", it.nota)
            .put("pausado", it.pausado)
    }

    fun leerSeries(): List<Serie> = leerLista(archivoSeries) { j ->
        Serie(j.getLong("fecha"), j.getLong("ejercicio"), j.decimal("kg"), j.getInt("repeticiones"), j.getInt("series"))
    }

    fun guardarSeries(lista: List<Serie>) = guardarLista(archivoSeries, lista) {
        JSONObject()
            .put("fecha", it.fecha)
            .put("ejercicio", it.ejercicio)
            .put("kg", it.kg)
            .put("repeticiones", it.repeticiones)
            .put("series", it.series)
    }

    private fun <T> leerLista(archivo: File, convertir: (JSONObject) -> T): List<T> {
        if (!archivo.exists()) return emptyList()
        val lista = JSONArray(archivo.readText())
        return List(lista.length()) { convertir(lista.getJSONObject(it)) }
    }

    private fun <T> guardarLista(archivo: File, lista: List<T>, convertir: (T) -> JSONObject) {
        val salida = JSONArray()
        lista.forEach { salida.put(convertir(it)) }
        escribir(archivo, salida.toString())
    }

    private fun JSONObject.decimal(clave: String) = if (has(clave)) getDouble(clave) else null

    /** Escribe en un archivo temporal, espera a que llegue al disco y lo renombra, para que un apagado no lo deje a medias. */
    private fun escribir(destino: File, texto: String) {
        val temporal = File(destino.path + ".tmp")
        FileOutputStream(temporal).use {
            it.write(texto.toByteArray())
            it.fd.sync()
        }
        check(temporal.renameTo(destino)) { "No se pudo guardar ${destino.name}" }
    }
}
