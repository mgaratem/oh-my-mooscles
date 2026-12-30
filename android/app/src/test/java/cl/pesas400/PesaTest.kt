package cl.pesas400

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PesaTest {
    private val macA = hexABytes("8C:D0:B2:F6:BE:EF")
    private val claveA = hexABytes("0728974d657a4b60964c1b1677f35f7c")
    private val macB = hexABytes("04:AE:47:67:C6:7C")
    private val claveB = hexABytes("02d2900363ef629c736a4549677acbee")
    private val trama1 = hexABytes("4859d53b0abc078ff2348c844138e930220000009e538599")
    private val trama2 = hexABytes("4859d53b0bd6ef0b25db72785e7e2f46d6000000d8642df6")

    private fun leer(d: ByteArray, mac: ByteArray, clave: ByteArray) =
        (interpretar(d, mac, clave) as Trama.Medicion).lectura

    @Test fun `lee peso, pulso e impedancia`() {
        val l = leer(trama1, macA, claveA)
        assertEquals(69.9, l.pesoKg!!, 0.0)
        assertEquals(92, l.pulso)
        assertEquals(543.2, l.impedanciaOhm!!, 0.0)
    }

    @Test fun `lee la segunda impedancia`() {
        val l = leer(trama2, macA, claveA)
        assertNull(l.pesoKg)
        assertNull(l.pulso)
        assertEquals(497.6, l.impedanciaOhm!!, 0.0)
    }

    @Test fun `lee la segunda impedancia de la S400 Pro sin tomar el relleno como peso`() {
        val l = leer(
            hexABytes("4859054b12a3bc6db82994e10dd162d0340000005e55f7e5"),
            hexABytes("D0:7B:6F:F6:BE:EF"), hexABytes("5b3c8a1e9d2f47c6b0a4e8d1c7f29a63"),
        )
        assertNull(l.pesoKg)
        assertNull(l.pulso)
        assertEquals(498.0, l.impedanciaOhm!!, 0.0)
    }

    @Test fun `con calcetines solo hay peso`() {
        val l = leer(hexABytes("4859d53b71530438b5894b242c209908da000000479ecda3"), macB, claveB)
        assertEquals(74.7, l.pesoKg!!, 0.0)
        assertNull(l.impedanciaOhm)
    }

    @Test fun `distingue pesa vacia, clave incorrecta y otros dispositivos`() {
        val vacia = hexABytes("4859d53b72036c6794355a19dbc864bfb3000000e4151dc8")
        assertEquals(Trama.SinMedicion, interpretar(vacia, macB, claveB))
        assertEquals(Trama.ClaveIncorrecta, interpretar(trama1, macA, claveB))
        assertEquals(Trama.OtroDispositivo, interpretar(hexABytes("4859010203"), macA, claveA))
        assertEquals(Trama.OtroDispositivo, interpretar(ByteArray(0), macA, claveA))
        assertEquals(Trama.SinMedicion, interpretar(hexABytes("1059bd7801"), macA, claveA))
    }

    @Test fun `une las dos tramas en un registro y descarta repetidas`() {
        val a = leer(trama1, macA, claveA)
        val b = leer(trama2, macA, claveA)
        fun incorporar(lista: List<Registro>, l: Lectura, ahora: Long) = incorporar(lista, l, ahora, false, emptySet())
        val uno = incorporar(emptyList(), a, 1000)
        assertSame(uno, incorporar(uno, a, 1001))
        val dos = incorporar(uno, b, 1002)
        assertEquals(1, dos.size)
        assertEquals(543.2, dos[0].impedanciaBaja!!, 0.0)
        assertEquals(497.6, dos[0].impedancia2!!, 0.0)
        assertSame(dos, incorporar(dos, b, 1003))
        assertSame(dos, incorporar(dos, a, 1004))
        assertEquals(2, incorporar(dos, a.copy(marcaPesa = a.marcaPesa + 600), 1600).size)
    }

    @Test fun `pide confirmar la primera medicion y las que se alejan mas de 2 kg`() {
        fun pesar(lista: List<Registro>, kg: Double, siempre: Boolean = false) =
            incorporar(lista, Lectura(kg, null, null, 500), 500, siempre, emptySet()).last().porConfirmar
        val propio = listOf(Registro(0, 0, 56.0, null, null, null))
        assertEquals(true, pesar(emptyList(), 56.0))
        assertEquals(false, pesar(propio, 58.0))
        assertEquals(true, pesar(propio, 58.1))
        assertEquals(true, pesar(propio, 53.9))
        assertEquals(true, pesar(propio, 56.0, siempre = true))
        // Un peso ajeno sin confirmar no cambia el peso de referencia.
        assertEquals(false, pesar(propio + Registro(1, 1, 80.0, null, null, null, true), 56.5))
    }

    @Test fun `una medicion descartada no vuelve ni deja su impedancia en otro registro`() {
        val propio = listOf(Registro(0, 400, 56.0, null, 600.0, null))
        assertSame(propio, incorporar(propio, Lectura(80.0, null, 500.0, 450), 450, false, setOf(450L)))
        assertSame(propio, incorporar(propio, Lectura(null, null, 450.0, 455), 455, false, setOf(450L)))
        assertEquals(540.0, incorporar(propio, Lectura(null, null, 540.0, 405), 405, false, setOf(300L)).last().impedancia2!!, 0.0)
    }

    private val hoy = LocalDate.of(2026, 12, 29)
    private val perfil = Perfil(Sexo.FEMENINO, LocalDate.of(1990, 1, 15), 165.0, Meta.GANAR_MUSCULO, false)
    private val registro = Registro(0, 0, 60.0, 80, 600.0, 540.0)

    @Test fun `calcula el detalle`() {
        val d = calcular(registro, perfil, 70.0, 95.0, hoy)
        assertEquals(22.0, d.imc, 0.0)
        assertEquals(0.74, d.cinturaCadera!!.valor, 0.0)
        assertEquals(0.42, d.cinturaEstatura!!.valor, 0.0)
        val c = d.composicion!!
        assertEquals(36.2, c.grasaPct, 0.0)
        assertEquals(38.28, c.masaLibreKg, 0.005)
        assertEquals(28.0, c.aguaKg, 0.05)
        assertEquals(20.7, c.musculoEsqueleticoKg, 0.05)
        assertEquals(1196.8, c.metabolismoKcal, 0.5)
        assertEquals(registro.pesoKg, c.grasaKg + c.masaMuscularKg + c.mineralOseoKg, 1e-9)
    }

    @Test fun `reproduce el promedio de mujeres del estudio de Wu`() {
        // Promedios del grupo: 60,2 kg, 34,7 años y h2/Z de 50,0. Su masa libre de grasa media ronda los 40 kg.
        val p = perfil.copy(estaturaCm = 160.2, nacimiento = hoy.minusYears(35))
        val r = Registro(0, 0, 60.2, null, 160.2 * 160.2 / 50.0, null)
        assertEquals(40.28, calcular(r, p, null, null, hoy).composicion!!.masaLibreKg, 0.01)
    }

    @Test fun `sin impedancia no hay composicion`() {
        val r = registro.copy(impedancia1 = null, impedancia2 = null)
        assertNull(calcular(r, perfil, null, null, hoy).composicion)
    }

    @Test fun `evaluacion combinada de adiposidad`() {
        fun evaluar(peso: Double, cintura: Double?, cadera: Double?, sexo: Sexo = Sexo.FEMENINO) =
            calcular(registro.copy(pesoKg = peso), perfil.copy(sexo = sexo), cintura, cadera, hoy).adiposidad
        assertEquals(Adiposidad.FALTAN_MEDIDAS, evaluar(60.0, null, null))
        assertEquals(Adiposidad.FALTAN_MEDIDAS, evaluar(60.0, 70.0, null))
        assertEquals(Adiposidad.SIN_EXCESO, evaluar(60.0, 70.0, 95.0))
        // Solo cintura/cadera elevada, con IMC normal y con IMC desde 30.
        assertEquals(Adiposidad.UNA_MEDIDA_ELEVADA, evaluar(60.0, 80.0, 92.0))
        assertEquals(Adiposidad.EXCESO, evaluar(84.0, 80.0, 92.0))
        // IMC desde 25 y desde 30 sin medidas elevadas.
        assertEquals(Adiposidad.SIN_EXCESO, evaluar(72.0, 74.0, 100.0))
        assertEquals(Adiposidad.SIN_EXCESO, evaluar(84.0, 80.0, 105.0))
        // Dos medidas elevadas con IMC normal.
        assertEquals(Adiposidad.EXCESO, evaluar(60.0, 86.0, 95.0))
        assertEquals(Adiposidad.EXCESO, evaluar(60.0, 88.0, null))
        assertEquals(Adiposidad.EXCESO, evaluar(115.0, null, null))
        // Umbrales de hombres.
        assertEquals(Adiposidad.SIN_EXCESO, evaluar(65.0, 81.0, 95.0, Sexo.MASCULINO))
        assertEquals(Adiposidad.UNA_MEDIDA_ELEVADA, evaluar(65.0, 81.0, 89.0, Sexo.MASCULINO))
        // Cintura/estatura se redondea a dos decimales antes de aplicar el límite: 82/165 = 0,497 pasa a 0,50.
        assertEquals(Adiposidad.UNA_MEDIDA_ELEVADA, evaluar(65.0, 82.0, 95.0, Sexo.MASCULINO))
    }

    private val dia = 86_400L
    private val ahora = 100 * dia
    private fun peso(hace: Int, kg: Double) = Registro(ahora - hace * dia, hace.toLong(), kg, null, null, null)
    private fun medida(hace: Int, cintura: Double?, brazo: Double? = null, muslo: Double? = null) =
        Medidas(ahora - hace * dia, cintura, null, brazo, muslo)
    private fun serie(hace: Int, kg: Double, rep: Int, ejercicio: Long = 1) =
        Serie(ahora - hace * dia, ejercicio, kg, rep)
    private fun ejercicio(id: Long, zona: Zona = Zona.INFERIOR, carga: Carga = Carga.PESO, barra: Double? = null) =
        Ejercicio(id, "E$id", zona, carga, barra)
    private fun gimnasio(series: List<Serie>) = Gimnasio(series.map { it.ejercicio }.distinct().map { ejercicio(it) }, series)
    private fun estado(pesos: List<Registro>, medidas: List<Medidas>, series: List<Serie> = emptyList(), meta: Meta = Meta.GANAR_MUSCULO) =
        evaluarProgreso(pesos, medidas, gimnasio(series), meta, ahora).estado

    @Test fun `los indicadores del grafico omiten los que no tienen datos y ordenan por fecha`() {
        val t = 1_798_545_600L // 29/12/2026
        val lista = indicadores(
            listOf(registro.copy(fecha = t), registro.copy(fecha = t - 100, pesoKg = 55.0, pulso = null, impedancia1 = null)),
            listOf(Medidas(t - 50, null, null, 27.0, null)),
            perfil,
        ).associateBy { it.nombre }
        assertEquals(listOf(55.0, 60.0), lista.getValue("Peso").puntos.map { it.valor })
        assertEquals(listOf(Punto(t, 36.2)), lista.getValue("Grasa").puntos)
        assertEquals(1, lista.getValue("Pulso").puntos.size)
        assertEquals(true, "Brazo" in lista)
        assertEquals(false, "Cintura" in lista)
    }

    @Test fun `el eje no exagera la variacion pequena`() {
        val chico = limites(listOf(56.0, 56.2))
        assertEquals(3.4, chico.endInclusive - chico.start, 0.05)
        val grande = limites(listOf(50.0, 60.0))
        assertEquals(49.0, grande.start, 1e-9)
        assertEquals(61.0, grande.endInclusive, 1e-9)
    }

    private val sube = listOf(peso(28, 56.0), peso(0, 57.5))
    private val igual = listOf(peso(28, 60.0), peso(0, 60.1))

    @Test fun `subir de peso con cintura estable y mas brazo, muslo o fuerza es compatible con musculo`() {
        assertEquals(Estado.MUSCULO, estado(sube, listOf(medida(28, 70.0, brazo = 27.0), medida(0, 71.0, brazo = 27.6))))
        assertEquals(Estado.MUSCULO, estado(sube, listOf(medida(28, 70.0, muslo = 52.0), medida(0, 70.0, muslo = 53.0))))
        assertEquals(Estado.MUSCULO, estado(sube, listOf(medida(28, 70.0), medida(0, 70.5)), listOf(serie(28, 40.0, 8), serie(0, 45.0, 8))))
        assertEquals(Estado.MUSCULO, estado(igual, listOf(medida(28, 70.0, brazo = 27.0), medida(0, 70.0, brazo = 27.6))))
    }

    @Test fun `la cintura que sube se informa junto con las senales de musculo`() {
        assertEquals(Estado.MUSCULO_Y_CINTURA, estado(sube, listOf(medida(28, 70.0, brazo = 27.0), medida(0, 72.5, brazo = 27.6))))
        assertEquals(Estado.CINTURA, estado(sube, listOf(medida(28, 70.0, brazo = 27.0), medida(0, 72.5, brazo = 27.1))))
        assertEquals(Estado.SIN_CAMBIO_CLARO, estado(igual, listOf(medida(28, 70.0, brazo = 27.0), medida(0, 70.5, brazo = 27.1))))
    }

    @Test fun `con la meta de bajar grasa se informa la baja de cintura y de fuerza`() {
        val baja = listOf(peso(28, 80.0), peso(0, 78.0))
        val cintura = listOf(medida(28, 95.0), medida(0, 93.0))
        assertEquals(Estado.CINTURA_BAJA, estado(baja, cintura, meta = Meta.BAJAR_GRASA))
        assertEquals(Estado.CINTURA_Y_FUERZA_BAJAN, estado(baja, cintura, listOf(serie(28, 50.0, 8), serie(0, 45.0, 8)), Meta.BAJAR_GRASA))
        assertEquals(Estado.PESO_BAJA, estado(baja, listOf(medida(28, 95.0), medida(0, 94.0)), meta = Meta.BAJAR_GRASA))
        assertEquals(Estado.PESO_BAJA, estado(baja, cintura))
    }

    @Test fun `avisa cuando baja el peso aunque falten medidas`() {
        assertEquals(Estado.PESO_BAJA, estado(listOf(peso(28, 57.0), peso(0, 56.0)), emptyList()))
    }

    @Test fun `faltan datos sin dos periodos, sin cintura o sin senales de musculo`() {
        val conBrazo = listOf(medida(28, 70.0, brazo = 27.0), medida(0, 70.0, brazo = 27.6))
        assertEquals(Estado.FALTAN_DATOS, estado(emptyList(), emptyList()))
        assertEquals(Estado.FALTAN_DATOS, estado(listOf(peso(0, 56.0)), conBrazo))
        assertEquals(Estado.FALTAN_DATOS, estado(listOf(peso(10, 56.0), peso(0, 57.0)), conBrazo))
        assertEquals(Estado.FALTAN_DATOS, estado(sube, listOf(medida(28, null, brazo = 27.0), medida(0, null, brazo = 27.6))))
        assertEquals(Estado.FALTAN_DATOS, estado(sube, listOf(medida(28, 70.0), medida(0, 70.0))))
        assertEquals(Estado.FALTAN_DATOS, estado(listOf(peso(80, 56.0), peso(50, 57.0)), conBrazo))
    }

    @Test fun `el peso se compara por promedios y la fuerza por el mejor registro de cada ejercicio`() {
        val p = evaluarProgreso(
            listOf(peso(35, 55.8), peso(28, 56.2), peso(18, 99.0), peso(7, 57.0), peso(0, 58.0)),
            emptyList(),
            gimnasio(listOf(serie(28, 40.0, 10), serie(7, 45.0, 10), serie(0, 30.0, 5), serie(0, 20.0, 1, 2))),
            Meta.GANAR_MUSCULO,
            ahora,
        )
        assertEquals(56.0, p.peso!!.antes, 1e-9)
        assertEquals(57.5, p.peso!!.ahora, 1e-9)
        assertEquals(setOf(Zona.INFERIOR), p.fuerza.keys)
        assertEquals(12.5, p.fuerza.getValue(Zona.INFERIOR).porcentaje, 1e-9)
        assertEquals(1, p.fuerza.getValue(Zona.INFERIOR).ejercicios)
    }

    @Test fun `la carga depende de como se anota el peso`() {
        val s = Serie(ahora, 1, 7.5, 1)
        val pesos = listOf(peso(40, 90.0), peso(3, 56.0), peso(0, 58.0))
        assertEquals(7.5, cargaKg(ejercicio(1), s, pesos)!!, 0.0)
        assertEquals(15.0, cargaKg(ejercicio(1, carga = Carga.POR_LADO), s, pesos)!!, 0.0)
        assertEquals(35.0, cargaKg(ejercicio(1, carga = Carga.POR_LADO, barra = 20.0), s, pesos)!!, 0.0)
        assertEquals(27.0, cargaKg(ejercicio(1, carga = Carga.AYUDA), s.copy(kg = 30.0), pesos)!!, 0.0)
        assertEquals(60.0, cargaKg(ejercicio(1, carga = Carga.AYUDA), s.copy(kg = 30.0), listOf(peso(40, 90.0)))!!, 0.0)
        assertNull(cargaKg(ejercicio(1, carga = Carga.AYUDA), s.copy(kg = 60.0), pesos))
        assertNull(cargaKg(ejercicio(1, carga = Carga.AYUDA), s, emptyList()))
        assertNull(cargaKg(ejercicio(1, carga = Carga.SIN_PESO), s, pesos))
    }

    @Test fun `el maximo se estima hasta 15 repeticiones`() {
        fun maximo(rep: Int) = maximoKg(ejercicio(1), Serie(ahora, 1, 60.0, rep), emptyList())
        assertEquals(60.0, maximo(1)!!, 1e-9)
        assertEquals(88.0, maximo(14)!!, 1e-9)
        assertEquals(90.0, maximo(15)!!, 1e-9)
        assertNull(maximo(16))
    }

    @Test fun `la fuerza de una zona es la mediana y un ejercicio aislado no la cambia`() {
        val cintura = listOf(medida(28, 70.0), medida(0, 70.0))
        val series = (1L..5L).flatMap { listOf(serie(28, 40.0, 10, it), serie(0, if (it == 1L) 50.0 else 40.0, 10, it)) }
        assertEquals(Estado.SIN_CAMBIO_CLARO, estado(igual, cintura, series))
        val varios = (1L..5L).flatMap { listOf(serie(28, 40.0, 10, it), serie(0, if (it <= 3) 45.0 else 40.0, 10, it)) }
        assertEquals(Estado.MUSCULO, estado(igual, cintura, varios))
    }

    @Test fun `cada zona se compara por separado y menos ayuda es mas fuerza`() {
        val g = Gimnasio(
            listOf(ejercicio(1), ejercicio(2, Zona.SUPERIOR, Carga.AYUDA), ejercicio(3, Zona.SUPERIOR, Carga.SIN_PESO)),
            listOf(serie(28, 40.0, 10), serie(0, 40.0, 10), serie(28, 30.0, 8, 2), serie(0, 25.0, 8, 2), serie(28, 1.0, 8, 3), serie(0, 1.0, 12, 3)),
        )
        val f = evaluarProgreso(listOf(peso(28, 55.0), peso(0, 55.0)), emptyList(), g, Meta.GANAR_MUSCULO, ahora).fuerza
        assertEquals(CambioFuerza(0.0, 1), f[Zona.INFERIOR])
        assertEquals(20.0, f.getValue(Zona.SUPERIOR).porcentaje, 1e-9)
        assertEquals(1, f.getValue(Zona.SUPERIOR).ejercicios)
    }

    @Test fun `la evolucion de un ejercicio toma el mejor valor de cada dia`() {
        val series = listOf(Serie(0, 1, 60.0, 12), Serie(100, 1, 65.0, 8), Serie(dia, 1, 65.0, 20))
        fun ver(carga: Carga) = indicadoresDe(ejercicio(1, carga = carga), series, listOf(peso(0, 90.0))) { LocalDate.ofEpochDay(it / dia) }
            .associate { it.tipo to it.puntos.map { p -> p.valor } }
        assertEquals(listOf(65.0, 65.0), ver(Carga.PESO)[Tipo.FUERZA])
        assertEquals(listOf(12.0, 20.0), ver(Carga.PESO)[Tipo.REPETICIONES])
        assertEquals(1, ver(Carga.PESO).getValue(Tipo.MAXIMO).size)
        assertEquals(listOf(60.0, 65.0), ver(Carga.AYUDA)[Tipo.AYUDA])
        assertEquals(setOf(Tipo.REPETICIONES), ver(Carga.SIN_PESO).keys)
    }

    @Test fun `la medicion esta completa cuando llega la segunda lectura`() {
        val r = Registro(ahora, 1, 60.0, 80, 600.0, null)
        assertEquals(Fase.RECIBIENDO, faseDe(r, vencida = false))
        assertEquals(Fase.INCOMPLETA, faseDe(r, vencida = true))
        assertEquals(Fase.COMPLETA, faseDe(r.copy(impedancia2 = 540.0), vencida = true))
        assertEquals(Fase.SOLO_PESO, faseDe(r.copy(impedancia1 = null), vencida = false))
    }

    @Test fun `las medidas se piden si faltan o si pasaron 4 semanas`() {
        assertEquals(true, tocaMedirse(emptyList(), ahora))
        assertEquals(true, tocaMedirse(listOf(medida(0, 70.0)), ahora))
        assertEquals(true, tocaMedirse(listOf(medida(0, null, brazo = 27.0)), ahora))
        assertEquals(false, tocaMedirse(listOf(medida(0, 70.0, muslo = 52.0)), ahora))
        assertEquals(false, tocaMedirse(listOf(medida(27, 70.0, brazo = 27.0)), ahora))
        assertEquals(true, tocaMedirse(listOf(medida(28, 70.0, brazo = 27.0)), ahora))
        assertEquals(false, tocaMedirse(listOf(medida(28, 70.0, brazo = 27.0), medida(3, 70.0, brazo = 27.0), medida(1, null, brazo = 27.0)), ahora))
    }

    @Test fun `firma y cifra las consultas a Xiaomi`() {
        // Valores generados con Xiaomi-cloud-tokens-extractor a partir de un secreto inventado.
        val secreto = "AAECAwQFBgcICQoLDA0ODw=="
        val nonce = "AAECAwQFBgcICQoL"
        val campos = firmar("/v2/device/blt_get_beaconkey", """{"did":"blt.3.abc","pdid":1}""", secreto, nonce)
        assertEquals(
            mapOf(
                "data" to "Gjc90s2TFXqbTeCR4TCCBJR6faYniTOPMNMGAA==",
                "rc4_hash__" to "Mk0fkNPnZj2NEdaOpUqXK74RB68vtTyMWLxuQA==",
                "signature" to "TRU/+xUmL3aQt8wA5RdnjcdPhS4=",
                "ssecurity" to secreto,
                "_nonce" to nonce,
            ),
            campos,
        )
        assertEquals(
            """{"code":0,"result":{"beaconkey":"00ff"}}""",
            descifrar(claveDe(secreto, nonce), "Gjc61M3UDWLJDbbNt22WCoN6a/91jz+KcYZZFjH5M1IwLtzt6u/Cyw=="),
        )
    }

    @Test fun `solo acepta una MAC y una clave completas`() {
        val clave = "00112233445566778899AABBCCDDEEFF"
        assertEquals(Pesa("Xiaomi S400", "AA:BB:CC:DD:EE:FF", clave.lowercase()), crearPesa("", " aa:bb:cc:dd:ee:ff ", clave))
        assertNull(crearPesa("Pesa", "AA:BB:CC:DD:EE", clave))
        assertNull(crearPesa("Pesa", "AA:BB:CC:DD:EE:FF", clave.dropLast(8)))
        assertNull(crearPesa("Pesa", "AA:BB:CC:DD:EE:FF", ""))
    }
}
