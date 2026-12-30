package cl.pesas400

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONException

private sealed interface Paso {
    data class Inicio(val problema: String? = null) : Paso
    data class Esperando(val abierta: Boolean, val nueva: Boolean) : Paso
    data object BuscandoEnCuenta : Paso
    data object BuscandoNueva : Paso
    data object Vinculando : Paso
    data class Elegir(val pesas: List<Pesa>) : Paso
    data object Manual : Paso
}

@Composable
fun PantallaPesa(actual: Pesa?, alConectar: (Pesa) -> Unit, alVolver: () -> Unit) {
    var paso by remember { mutableStateOf<Paso>(Paso.Inicio()) }
    var tarea by remember { mutableStateOf<Job?>(null) }
    var sesionPrevia by remember { mutableStateOf<Sesion?>(null) }
    val alcance = rememberCoroutineScope()
    val contexto = LocalContext.current

    suspend fun iniciarSesion(nueva: Boolean): Sesion? {
        paso = Paso.Esperando(abierta = false, nueva)
        val acceso = iniciarAcceso()
        paso = Paso.Esperando(abierta = true, nueva)
        abrirPagina(contexto, acceso.pagina)
        return esperarSesion(acceso).also { cerrarPagina(contexto) }
    }

    suspend fun buscarEnCuenta(sesion: Sesion): Paso {
        paso = Paso.BuscandoEnCuenta
        val pesas = buscarPesas(sesion)
        return if (pesas.isEmpty()) Paso.Inicio(
            "Esta cuenta no tiene una pesa S400 o S400 Pro vinculada. Si tu S400 es nueva, elige «Mi pesa es nueva»."
        ) else Paso.Elegir(pesas)
    }

    suspend fun vincularNueva(sesion: Sesion): Paso {
        paso = Paso.BuscandoNueva
        return try {
            alConectar(vincularPesaNueva(contexto, sesion) { paso = Paso.Vinculando })
            Paso.Inicio()
        } catch (e: FallaAlVincular) {
            // Un nuevo intento usa la misma sesión, salvo que Xiaomi la haya rechazado.
            sesionPrevia = if (e is SinAutorizacion) null else sesion
            Paso.Inicio(e.message)
        }
    }

    fun conectar(nueva: Boolean) {
        tarea?.cancel()
        tarea = alcance.launch {
            paso = try {
                val sesion = (if (nueva) sesionPrevia else null) ?: iniciarSesion(nueva)
                if (sesion == null) Paso.Inicio("El plazo de 5 minutos para iniciar sesión terminó. Inténtalo de nuevo.")
                else if (nueva) vincularNueva(sesion) else buscarEnCuenta(sesion)
            } catch (_: IOException) {
                Paso.Inicio("No se pudo completar la conexión con Xiaomi. Revisa tu internet e inténtalo de nuevo.")
            } catch (_: JSONException) {
                Paso.Inicio("Xiaomi respondió algo inesperado. Inténtalo de nuevo o ingresa la clave a mano.")
            }
        }
    }

    val pedirPermisos = rememberLauncherForActivityResult(RequestMultiplePermissions()) { permisos ->
        if (permisos.values.all { it }) conectar(nueva = true)
        else paso = Paso.Inicio("Para vincular la pesa, permite el acceso a dispositivos cercanos en los ajustes del teléfono.")
    }

    fun cancelar() {
        tarea?.cancel()
        paso = Paso.Inicio()
    }

    Encabezado("Tu pesa", alVolver)
    Desplazable {
        when (val p = paso) {
            is Paso.Inicio -> {
                if (p.problema != null) Aviso("No se conectó la pesa", p.problema)
                if (actual != null) Aviso("Pesa conectada", "${actual.nombre}, ${actual.mac}")
                Ilustracion("Vamos a conectar tu pesa", "Necesito tu cuenta de Xiaomi solo esta vez.", buscando = false)
                BotonPrincipal(
                    "Mi pesa es nueva",
                    { pedirPermisos.launch(arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)) },
                    Modifier.fillMaxWidth(),
                )
                BotonSecundario("Ya la usé con otra app", { conectar(nueva = false) }, Modifier.fillMaxWidth())
                TextButton(onClick = { paso = Paso.Manual }, Modifier.align(Alignment.CenterHorizontally)) { Text("Ya tengo la clave") }
            }
            is Paso.Esperando -> {
                MantenerConexion()
                EnCurso("Esperando a Xiaomi", "Inicia sesión en la página que se abrió en tu navegador y vuelve a esta app. Xiaomi da 5 minutos: si dice que el código caducó, abre una página nueva.")
                if (p.abierta) BotonPrincipal("Abrir una página nueva", { conectar(p.nueva) }, Modifier.fillMaxWidth())
                BotonSecundario("Cancelar", ::cancelar, Modifier.fillMaxWidth())
                Nota("Tu contraseña se escribe solo en la página de Xiaomi. La clave de la pesa se guarda en este teléfono y la sesión no se guarda.")
            }
            Paso.BuscandoEnCuenta -> {
                Ilustracion("Buscando tu pesa", "Revisando los dispositivos de tu cuenta.", buscando = true)
                BotonSecundario("Cancelar", ::cancelar, Modifier.fillMaxWidth())
            }
            Paso.BuscandoNueva -> {
                Ilustracion("Buscando tu pesa", "Súbete un momento para despertarla y bájate. Deja el teléfono cerca.", buscando = true)
                BotonSecundario("Cancelar", ::cancelar, Modifier.fillMaxWidth())
            }
            Paso.Vinculando -> Ilustracion("Vinculando tu pesa", "Tarda unos segundos. Deja el teléfono cerca y esta pantalla abierta.", buscando = true)
            is Paso.Elegir -> {
                Text("Elige tu pesa", style = MaterialTheme.typography.titleLarge)
                p.pesas.forEach { pesa ->
                    Caja {
                        Text(pesa.nombre, style = MaterialTheme.typography.titleMedium)
                        Nota(pesa.mac)
                        BotonPrincipal("Usar esta pesa", { alConectar(pesa) }, Modifier.fillMaxWidth())
                    }
                }
            }
            Paso.Manual -> ClaveManual(alConectar, ::cancelar)
        }
    }
}

@Composable
private fun Ilustracion(titulo: String, detalle: String, buscando: Boolean) = Column(
    Modifier.fillMaxWidth().padding(bottom = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    DibujoPesa(buscando, Modifier.fillMaxWidth().height(if (buscando) 330.dp else 270.dp))
    Text(titulo, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
    Text(detalle, color = TextoSuave, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
}

/** Pesa vista desde arriba. Mientras busca, emite ondas que se alejan. */
@Composable
private fun DibujoPesa(buscando: Boolean, modifier: Modifier) {
    val avance = if (buscando) rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing))) else null
    Canvas(modifier) {
        val lado = size.minDimension * if (buscando) 0.46f else 0.72f
        if (avance != null) repeat(3) { i ->
            val fase = (avance.value + i / 3f) % 1f
            drawCircle(Lavanda.copy(alpha = 0.7f * (1 - fase)), size.minDimension * (0.3f + 0.2f * fase), style = Stroke(3.dp.toPx()))
        }
        fun punto(x: Float, y: Float) = Offset(center.x + (x - 0.5f) * lado, center.y + (y - 0.5f) * lado)
        val esquina = CornerRadius(lado * 0.17f)
        drawRoundRect(Brush.linearGradient(listOf(Color.White, Color(0xFFE9E7F2)), punto(0f, 0f), punto(1f, 1f)), punto(0f, 0f), Size(lado, lado), esquina)
        drawRoundRect(Color(0xFFC9C5D8), punto(0f, 0f), Size(lado, lado), esquina, style = Stroke(lado * 0.012f))
        for (x in listOf(0.2f, 0.8f)) for (y in listOf(0.2f, 0.8f)) {
            drawCircle(Color(0xFF9E99B3), lado * 0.098f, punto(x + 0.004f, y + 0.008f))
            drawCircle(Brush.linearGradient(listOf(Color(0xFFDEDBE8), Color(0xFFBDB8CD)), punto(x - 0.07f, y - 0.07f), punto(x + 0.07f, y + 0.07f)), lado * 0.098f, punto(x, y))
        }
        // La pantalla muestra 0.0, como la pesa recién encendida.
        val trazo = lado * 0.013f
        fun segmento(x1: Float, y1: Float, x2: Float, y2: Float) = drawLine(Primario, punto(x1, y1), punto(x2, y2), trazo, StrokeCap.Round)
        for (x in listOf(0.432f, 0.522f)) {
            for (y in listOf(0.107f, 0.187f)) segmento(x + 0.012f, y, x + 0.034f, y)
            for (lateral in listOf(x, x + 0.046f)) {
                segmento(lateral, 0.118f, lateral, 0.138f)
                segmento(lateral, 0.156f, lateral, 0.176f)
            }
        }
        drawCircle(Primario, trazo * 0.7f, punto(0.5f, 0.187f))
    }
}

@Composable
private fun ClaveManual(alConectar: (Pesa) -> Unit, alCancelar: () -> Unit) {
    var mac by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    val pesa = crearPesa("Xiaomi S400", mac, clave)
    Text("Ingresa los datos de tu pesa", style = MaterialTheme.typography.titleLarge)
    Campo("Dirección MAC", mac, "Con el formato AA:BB:CC:DD:EE:FF", mac.length >= 17 && !macValida(mac), teclado = KeyboardType.Ascii) { mac = it }
    Campo("Clave Bluetooth", clave, "32 caracteres, del 0 al 9 y de la A a la F", clave.length >= 32 && !claveValida(clave), teclado = KeyboardType.Ascii) { clave = it }
    BotonPrincipal("Conectar", { alConectar(pesa!!) }, Modifier.fillMaxWidth(), activo = pesa != null)
    BotonSecundario("Cancelar", alCancelar, Modifier.fillMaxWidth())
}

@Composable
private fun Detalle(texto: String) = Text(texto, color = TextoSuave, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun EnCurso(titulo: String, detalle: String) = Caja {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        Text(titulo, style = MaterialTheme.typography.titleLarge)
    }
    Detalle(detalle)
}
