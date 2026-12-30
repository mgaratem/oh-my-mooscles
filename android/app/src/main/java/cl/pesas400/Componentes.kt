package cl.pesas400

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Locale
import kotlin.math.abs

private val ES = Locale.forLanguageTag("es-CL")
val FORMATO_DIA: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)
val FORMATO_FECHA: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM uuuu", ES)
val FORMATO_DIA_MES: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", ES)
val FORMATO_HORA: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM uuuu, HH:mm", ES)

fun num(v: Double, decimales: Int = 1): String = String.format(ES, "%.${decimales}f", v)
fun conSigno(v: Double, unidad: String, decimales: Int = 1): String {
    val texto = num(abs(v), decimales)
    return if (texto == num(0.0, decimales)) "Sin cambio" else "${if (v > 0) "+" else "−"}$texto $unidad".trim()
}
fun momento(fecha: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochSecond(fecha), ZoneId.systemDefault())
fun ahora() = System.currentTimeMillis() / 1000

val ESQUINA = 24.dp

fun iconoDe(tipo: Tipo): ImageVector = when (tipo) {
    Tipo.PESO -> Iconos.Pesa
    Tipo.FUERZA -> Iconos.Fuerza
    Tipo.AYUDA -> Iconos.Ayuda
    Tipo.REPETICIONES -> Iconos.Repetir
    Tipo.MAXIMO -> Iconos.Maximo
    Tipo.BRAZO -> Iconos.Brazo
    Tipo.MUSLO -> Iconos.Muslo
    Tipo.CADERA -> Iconos.Cadera
    Tipo.CINTURA -> Iconos.Cintura
    Tipo.MUSCULO_ESQUELETICO -> Iconos.Cuerpo
    Tipo.MASA_MUSCULAR -> Iconos.Capas
    Tipo.GRASA -> Iconos.Porcentaje
    Tipo.AGUA -> Iconos.Agua
    Tipo.PROTEINA -> Iconos.Proteina
    Tipo.HUESO -> Iconos.Hueso
    Tipo.METABOLISMO -> Iconos.Fuego
    Tipo.IMC -> Iconos.Medidor
    Tipo.PULSO -> Iconos.Pulso
}

@Composable
fun Encabezado(titulo: String, alVolver: (() -> Unit)? = null, accion: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 64.dp), verticalAlignment = Alignment.CenterVertically) {
        if (alVolver != null) IconButton(onClick = alVolver) { Icon(Iconos.Volver, "Volver") }
        Text(titulo, Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
        accion()
    }
}

@Composable
fun Desplazable(contenido: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(16.dp),
    content = contenido,
)

@Composable
fun Caja(modifier: Modifier = Modifier, relleno: Dp = 20.dp, contenido: @Composable ColumnScope.() -> Unit) = Surface(
    modifier.fillMaxWidth(), shape = RoundedCornerShape(ESQUINA), color = Tarjeta,
) {
    Column(Modifier.padding(relleno), verticalArrangement = Arrangement.spacedBy(8.dp), content = contenido)
}

@Composable
fun Titulo(texto: String) = Text(texto, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge)

@Composable
fun Nota(texto: String, modifier: Modifier = Modifier) =
    Text(texto, modifier, color = TextoTenue, style = MaterialTheme.typography.bodySmall)

@Composable
fun Aviso(titulo: String, detalle: String) = Caja {
    Text(titulo, style = MaterialTheme.typography.titleMedium)
    Text(detalle, color = TextoSuave, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun IconoEnCaja(icono: ImageVector) = Box(
    Modifier.size(40.dp).background(TarjetaAlta, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center,
) { Icon(icono, null, Modifier.size(22.dp), tint = Lavanda) }

class Dato(val icono: ImageVector, val nombre: String, val valor: String, val detalle: String? = null)

@Composable
fun FilaDato(d: Dato, final: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconoEnCaja(d.icono)
    Column(Modifier.weight(1f)) {
        Text(d.nombre, style = MaterialTheme.typography.bodyMedium)
        if (d.detalle != null) Nota(d.detalle)
    }
    Text(d.valor, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.End)
    final()
}

@Composable
fun ListaDatos(datos: List<Dato>) = Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(ESQUINA), color = Tarjeta) {
    Column(Modifier.padding(vertical = 4.dp)) {
        datos.forEachIndexed { i, d ->
            if (i > 0) Separador()
            FilaDato(d)
        }
    }
}

@Composable
fun Separador() = HorizontalDivider(Modifier.padding(start = 68.dp, end = 16.dp), color = Borde.copy(alpha = 0.6f))

@Composable
fun BotonPrincipal(texto: String, alTocar: () -> Unit, modifier: Modifier = Modifier, activo: Boolean = true) = Button(
    onClick = alTocar,
    modifier = modifier.heightIn(min = 52.dp),
    enabled = activo,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    shape = RoundedCornerShape(16.dp),
    colors = ButtonDefaults.buttonColors(
        containerColor = Primario, contentColor = Color.White, disabledContainerColor = Tarjeta, disabledContentColor = TextoTenue,
    ),
) { Text(texto, textAlign = TextAlign.Center) }

@Composable
fun BotonSecundario(texto: String, alTocar: () -> Unit, modifier: Modifier = Modifier) = OutlinedButton(
    onClick = alTocar,
    modifier = modifier.heightIn(min = 52.dp),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    shape = RoundedCornerShape(16.dp),
    border = BorderStroke(1.dp, Lavanda),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
) { Text(texto, textAlign = TextAlign.Center) }

@Composable
fun Opcion(texto: String, elegida: Boolean, icono: ImageVector? = null, modifier: Modifier = Modifier, alTocar: () -> Unit) = Surface(
    onClick = alTocar,
    modifier = modifier.semantics { selected = elegida },
    shape = CircleShape,
    color = if (elegida) Lavanda else Tarjeta,
    contentColor = if (elegida) Fondo else TextoSuave,
) {
    Row(
        Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) Icon(icono, null, Modifier.size(18.dp))
        Text(texto, style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
fun Campo(
    nombre: String,
    valor: String,
    ayuda: String,
    error: Boolean,
    icono: ImageVector? = null,
    teclado: KeyboardType = KeyboardType.Decimal,
    alCambiar: (String) -> Unit,
) = OutlinedTextField(
    value = valor,
    onValueChange = alCambiar,
    label = { Text(nombre) },
    supportingText = { Text(ayuda) },
    leadingIcon = icono?.let { { Icon(it, null, tint = Lavanda) } },
    isError = error,
    singleLine = true,
    shape = RoundedCornerShape(16.dp),
    colors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Tarjeta, unfocusedContainerColor = Tarjeta, errorContainerColor = Tarjeta,
    ),
    keyboardOptions = KeyboardOptions(keyboardType = teclado),
    modifier = Modifier.fillMaxWidth(),
)
