package cl.pesas400

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val Fondo = Color(0xFF1A0047)
val Tarjeta = Color(0xFF2A1159)
val TarjetaAlta = Color(0xFF3B2272)
val Borde = Color(0xFF47307D)
val Primario = Color(0xFF5B61F6)
val Lavanda = Color(0xFFA993F8)
val Durazno = Color(0xFFFFD7B7)
val Lazo = Color(0xFFBBA8DE)
val TextoSuave = Color(0xFFE4DEF6)
val TextoTenue = Color(0xFFB7A9DC)

private fun estilo(familia: FontFamily, peso: FontWeight, tamano: Int, linea: Int) =
    TextStyle(fontFamily = familia, fontWeight = peso, fontSize = tamano.sp, lineHeight = linea.sp)

private val Letra = Typography(
    displaySmall = estilo(Poppins, FontWeight.SemiBold, 42, 50),
    headlineLarge = estilo(Poppins, FontWeight.Medium, 28, 36),
    headlineSmall = estilo(Poppins, FontWeight.SemiBold, 24, 31),
    titleLarge = estilo(Poppins, FontWeight.SemiBold, 20, 27),
    titleMedium = estilo(Poppins, FontWeight.Medium, 16, 22),
    bodyLarge = estilo(Montserrat, FontWeight.Normal, 16, 24),
    bodyMedium = estilo(Montserrat, FontWeight.Normal, 14, 21),
    bodySmall = estilo(Montserrat, FontWeight.Medium, 12, 17),
    labelLarge = estilo(Poppins, FontWeight.Medium, 14, 20),
    labelMedium = estilo(Poppins, FontWeight.Medium, 12, 16),
)

@Composable
fun Tema(contenido: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(
        primary = Lavanda,
        onPrimary = Fondo,
        background = Fondo,
        onBackground = Color.White,
        surface = Fondo,
        onSurface = Color.White,
        onSurfaceVariant = TextoTenue,
        surfaceContainerHigh = Tarjeta,
        surfaceContainerHighest = TarjetaAlta,
        outline = Borde,
        error = Durazno,
    ),
    typography = Letra,
    content = contenido,
)
