package cl.pesas400

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.io.IOException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONException

private sealed interface Paso {
    data class Inicio(val problema: String? = null) : Paso
    data class Esperando(val pagina: String?) : Paso
    data object Buscando : Paso
    data class Elegir(val pesas: List<Pesa>) : Paso
    data object Manual : Paso
}

@Composable
fun PantallaPesa(actual: Pesa?, alConectar: (Pesa) -> Unit, alVolver: () -> Unit) {
    var paso by remember { mutableStateOf<Paso>(Paso.Inicio()) }
    var tarea by remember { mutableStateOf<Job?>(null) }
    val alcance = rememberCoroutineScope()
    val navegador = LocalUriHandler.current

    fun entrar() {
        paso = Paso.Esperando(null)
        tarea = alcance.launch {
            paso = try {
                val acceso = iniciarAcceso()
                paso = Paso.Esperando(acceso.pagina)
                navegador.openUri(acceso.pagina)
                val sesion = esperarSesion(acceso)
                if (sesion == null) Paso.Inicio("El plazo para iniciar sesión terminó. Inténtalo de nuevo.")
                else {
                    paso = Paso.Buscando
                    val pesas = buscarPesas(sesion)
                    if (pesas.isEmpty()) Paso.Inicio(
                        "Esta cuenta no tiene una pesa S400 o S400 Pro vinculada. Vincúlala en Xiaomi Home y vuelve a intentarlo."
                    ) else Paso.Elegir(pesas)
                }
            } catch (_: IOException) {
                Paso.Inicio("No se pudo completar la conexión con Xiaomi. Revisa tu internet e inténtalo de nuevo.")
            } catch (_: JSONException) {
                Paso.Inicio("Xiaomi respondió algo inesperado. Inténtalo de nuevo o ingresa la clave a mano.")
            }
        }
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
                Caja {
                    Text("Conecta tu Xiaomi S400", style = MaterialTheme.typography.titleLarge)
                    Detalle("La pesa cifra sus mediciones. La clave para leerlas está en la cuenta de Xiaomi con la que la vinculaste.")
                    Detalle("1. Vincula la pesa en la app Xiaomi Home, si aún no lo haces.")
                    Detalle("2. Inicia sesión en la página de Xiaomi que se abrirá en tu navegador.")
                    Detalle("3. Vuelve aquí y elige tu pesa.")
                    Nota("También reconoce la S400 Pro, aún sin probar con una pesa real.")
                }
                BotonPrincipal("Iniciar sesión en Xiaomi", ::entrar, Modifier.fillMaxWidth())
                Nota("Tu contraseña se escribe solo en la página de Xiaomi. La clave de la pesa se guarda en este teléfono y la sesión no se guarda.")
                TextButton(onClick = { paso = Paso.Manual }) { Text("Ya tengo la clave") }
            }
            is Paso.Esperando -> {
                EnCurso("Esperando a Xiaomi", "Inicia sesión en la página que se abrió en tu navegador. Cuando termines, vuelve a esta app.")
                if (p.pagina != null) BotonPrincipal("Abrir la página de nuevo", { navegador.openUri(p.pagina) }, Modifier.fillMaxWidth())
                BotonSecundario("Cancelar", ::cancelar, Modifier.fillMaxWidth())
            }
            Paso.Buscando -> {
                EnCurso("Buscando tu pesa", "Revisando los dispositivos de tu cuenta.")
                BotonSecundario("Cancelar", ::cancelar, Modifier.fillMaxWidth())
            }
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
