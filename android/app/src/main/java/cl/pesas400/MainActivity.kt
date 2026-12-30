package cl.pesas400

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay

enum class Pantalla(val pestana: String? = null) {
    PROGRESO("Progreso"), GIMNASIO("Gimnasio"), HISTORIAL("Historial"), DETALLE("Detalle"), PERFIL("Perfil"),
    MEDIDAS, EJERCICIO, EDITAR_EJERCICIO, PESA
}

class MainActivity : ComponentActivity() {
    override fun onCreate(estado: Bundle?) {
        super.onCreate(estado)
        val barra = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(barra, barra)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            Tema {
                var portada by rememberSaveable { mutableStateOf(true) }
                App()
                if (portada) Portada { portada = false }
            }
        }
    }
}

@Composable
private fun App() {
    val contexto = LocalContext.current
    val datos = remember { Datos(contexto) }
    var perfil by remember { mutableStateOf(datos.leerPerfil()) }
    var pesa by remember { mutableStateOf(datos.leerPesa()) }
    var historial by remember { mutableStateOf(datos.leerHistorial()) }
    var medidas by remember { mutableStateOf(datos.leerMedidas()) }
    var gimnasio by remember { mutableStateOf(Gimnasio(datos.leerEjercicios(), datos.leerSeries())) }
    var zona by remember {
        mutableStateOf(gimnasio.ejercicios.firstOrNull { it.id == gimnasio.series.lastOrNull()?.ejercicio }?.zona ?: Zona.SUPERIOR)
    }
    var ejercicio by remember { mutableStateOf<Long?>(null) }
    var pantalla by remember { mutableStateOf(Pantalla.PROGRESO) }
    var indicador by remember { mutableStateOf<String?>(null) }
    var estado by remember { mutableStateOf("Buscando la pesa…") }
    var permitido by remember {
        mutableStateOf(
            contexto.checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
        )
    }
    val pedirPermiso = rememberLauncherForActivityResult(RequestPermission()) { permitido = it }

    fun guardar(lista: List<Registro>) {
        historial = lista
        datos.guardarHistorial(lista)
    }

    var recibida by remember { mutableStateOf<Long?>(null) }
    var vencida by remember { mutableStateOf(false) }
    val descartadas = remember { mutableSetOf<Long>() }
    fun eliminar(r: Registro) {
        descartadas += r.marcaPesa
        guardar(historial.filter { it != r })
    }

    val escaner = remember(pesa) {
        val conectada = pesa ?: return@remember null
        Escaner(
            contexto,
            conectada,
            alRecibir = { trama ->
                when (trama) {
                    is Trama.Medicion -> {
                        val nueva = incorporar(
                            historial,
                            trama.lectura,
                            System.currentTimeMillis() / 1000,
                            perfil?.confirmarSiempre == true,
                            descartadas,
                        )
                        if (nueva !== historial) {
                            guardar(nueva)
                            if (recibida != nueva.last().marcaPesa) {
                                recibida = nueva.last().marcaPesa
                                vencida = false
                                if (pantalla in setOf(Pantalla.GIMNASIO, Pantalla.HISTORIAL, Pantalla.DETALLE)) pantalla = Pantalla.PROGRESO
                            }
                            estado = "Pesa detectada"
                        }
                    }
                    Trama.ClaveIncorrecta -> estado = "La clave de la pesa no coincide. Conéctala de nuevo en Perfil."
                    else -> if (estado == "Buscando la pesa…") estado = "Pesa detectada. Súbete sin zapatos ni calcetines y espera el aviso de medición completa."
                }
            },
            alFallar = { estado = "No se pudo iniciar el Bluetooth (código $it)" },
        )
    }

    LaunchedEffect(perfil != null && pesa != null) {
        if (perfil != null && pesa != null && !permitido) pedirPermiso.launch(Manifest.permission.BLUETOOTH_SCAN)
    }
    LifecycleResumeEffect(permitido, escaner) {
        if (escaner == null) estado = "Falta conectar tu pesa"
        else if (permitido) {
            if (escaner.encendido) {
                estado = "Buscando la pesa…"
                escaner.iniciar()
            } else estado = "Enciende el Bluetooth y vuelve a abrir la app"
        } else estado = "Falta el permiso de dispositivos cercanos"
        onPauseOrDispose { if (permitido) escaner?.detener() }
    }

    fun guardarMedidas(lista: List<Medidas>) {
        medidas = lista
        datos.guardarMedidas(lista)
    }

    fun guardarEjercicios(lista: List<Ejercicio>) {
        gimnasio = gimnasio.copy(ejercicios = lista)
        datos.guardarEjercicios(lista)
    }

    fun guardarSeries(lista: List<Serie>) {
        gimnasio = gimnasio.copy(series = lista)
        datos.guardarSeries(lista)
    }

    val volver = {
        pantalla = when (pantalla) {
            Pantalla.EJERCICIO -> Pantalla.GIMNASIO
            Pantalla.EDITAR_EJERCICIO -> if (ejercicio == null) Pantalla.GIMNASIO else Pantalla.EJERCICIO
            Pantalla.PESA -> Pantalla.PERFIL
            else -> Pantalla.PROGRESO
        }
    }
    val medicion = historial.firstOrNull { it.marcaPesa == recibida } ?: historial.firstOrNull { it.porConfirmar }
    val fase = medicion?.let { faseDe(it, vencida || it.marcaPesa != recibida) }
    LaunchedEffect(recibida) {
        if (recibida != null) {
            delay(ESPERA_SEGUNDA_LECTURA_MS)
            vencida = true
        }
    }
    val abierto = gimnasio.ejercicios.firstOrNull { it.id == ejercicio }
    val actual = perfil
    val confirmados = historial.filter { !it.porConfirmar }
    Scaffold(
        containerColor = Fondo,
        bottomBar = { if (actual != null && pantalla.pestana != null) Barra(pantalla) { pantalla = it } },
    ) { margen ->
        Column(Modifier.padding(margen).consumeWindowInsets(margen).padding(horizontal = 20.dp)) {
            if (actual == null) {
                PantallaPerfil(null, pesa, alConectarPesa = {}) {
                    datos.guardarPerfil(it)
                    perfil = it
                    if (pesa == null) pantalla = Pantalla.PESA
                }
                return@Column
            }
            if (pantalla != Pantalla.PROGRESO) BackHandler(onBack = volver)
            when (pantalla) {
                Pantalla.PROGRESO -> PantallaProgreso(
                    historial = confirmados,
                    medicion = medicion,
                    fase = fase,
                    medidas = medidas,
                    gimnasio = gimnasio,
                    perfil = actual,
                    estado = estado,
                    faltaPesa = pesa == null,
                    faltaPermiso = pesa != null && !permitido,
                    alPedirPermiso = { pedirPermiso.launch(Manifest.permission.BLUETOOTH_SCAN) },
                    alConfirmar = { r -> guardar(historial.map { if (it == r) it.copy(porConfirmar = false) else it }) },
                    alDescartar = ::eliminar,
                    alCerrarMedicion = { recibida = null },
                    alAbrir = { pantalla = it },
                    alVerIndicador = {
                        indicador = it
                        pantalla = Pantalla.HISTORIAL
                    },
                    alVerZona = {
                        zona = it
                        pantalla = Pantalla.GIMNASIO
                    },
                )
                Pantalla.GIMNASIO -> PantallaGimnasio(
                    gimnasio = gimnasio,
                    zona = zona,
                    alElegirZona = { zona = it },
                    alAbrir = {
                        ejercicio = it.id
                        pantalla = Pantalla.EJERCICIO
                    },
                    alAgregar = {
                        ejercicio = null
                        pantalla = Pantalla.EDITAR_EJERCICIO
                    },
                )
                Pantalla.EJERCICIO -> if (abierto != null) PantallaEjercicio(
                    ejercicio = abierto,
                    series = gimnasio.seriesDe(abierto),
                    pesos = confirmados,
                    alGuardar = {
                        guardarSeries(gimnasio.series + it)
                        volver()
                    },
                    alEditar = { pantalla = Pantalla.EDITAR_EJERCICIO },
                    alEliminarSerie = { borrada -> guardarSeries(gimnasio.series.filter { it != borrada }) },
                    alVolver = volver,
                )
                Pantalla.EDITAR_EJERCICIO -> PantallaEditarEjercicio(
                    inicial = abierto,
                    existentes = gimnasio.ejercicios,
                    zonaInicial = zona,
                    alGuardar = { e ->
                        val lista = gimnasio.ejercicios
                        guardarEjercicios(if (abierto == null) lista + e else lista.map { if (it.id == e.id) e else it })
                        zona = e.zona
                        ejercicio = e.id
                        pantalla = if (e.pausado) Pantalla.GIMNASIO else Pantalla.EJERCICIO
                    },
                    alEliminar = {
                        guardarSeries(gimnasio.series.filter { it.ejercicio != ejercicio })
                        guardarEjercicios(gimnasio.ejercicios.filter { it.id != ejercicio })
                        pantalla = Pantalla.GIMNASIO
                    },
                    alVolver = volver,
                )
                Pantalla.HISTORIAL -> PantallaHistorial(
                    historial = confirmados,
                    medidas = medidas,
                    perfil = actual,
                    indicador = indicador,
                    alElegirIndicador = { indicador = it },
                    alAgregarMedidas = { pantalla = Pantalla.MEDIDAS },
                    alEliminarPeso = ::eliminar,
                    alEliminarMedidas = { borrado -> guardarMedidas(medidas.filter { it != borrado }) },
                )
                Pantalla.DETALLE -> PantallaDetalle(confirmados.lastOrNull(), medidas, actual)
                Pantalla.PERFIL -> PantallaPerfil(actual, pesa, alConectarPesa = { pantalla = Pantalla.PESA }) {
                    datos.guardarPerfil(it)
                    perfil = it
                    volver()
                }
                Pantalla.PESA -> PantallaPesa(
                    actual = pesa,
                    alConectar = {
                        datos.guardarPesa(it)
                        pesa = it
                        pantalla = Pantalla.PROGRESO
                    },
                    alVolver = volver,
                )
                Pantalla.MEDIDAS -> PantallaMedidas(
                    alGuardar = {
                        guardarMedidas(medidas + it)
                        recibida = null
                        volver()
                    },
                    alVolver = volver,
                )
            }
        }
    }
}

@Composable
private fun Barra(actual: Pantalla, alElegir: (Pantalla) -> Unit) = NavigationBar(containerColor = Tarjeta) {
    Pantalla.entries.filter { it.pestana != null }.forEach { p ->
        NavigationBarItem(
            selected = p == actual,
            onClick = { alElegir(p) },
            icon = {
                Icon(
                    when (p) {
                        Pantalla.GIMNASIO -> Iconos.Fuerza
                        Pantalla.HISTORIAL -> Iconos.Grafico
                        Pantalla.DETALLE -> Iconos.Tecnico
                        Pantalla.PERFIL -> Iconos.Persona
                        else -> Iconos.Progreso
                    },
                    null,
                )
            },
            label = { Text(p.pestana!!) },
            colors = NavigationBarItemDefaults.colors(
                selectedIconColor = Fondo, selectedTextColor = Color.White, indicatorColor = Lavanda,
                unselectedIconColor = TextoTenue, unselectedTextColor = TextoTenue,
            ),
        )
    }
}
