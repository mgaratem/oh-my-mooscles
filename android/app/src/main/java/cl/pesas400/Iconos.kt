package cl.pesas400

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun icono(vararg trazos: String): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        trazos.forEach {
            addPath(
                pathData = addPathNodes(it),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()

/** Trazos de Lucide (licencia ISC, https://lucide.dev), salvo cintura, cadera y muslo, dibujados para esta app. */
object Iconos {
    val Pesa by lazy {
        icono(
            "M9 5a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
            "M6.5 8a2 2 0 0 0-1.905 1.46L2.1 18.5A2 2 0 0 0 4 21h16a2 2 0 0 0 1.925-2.54L19.4 9.5A2 2 0 0 0 17.48 8Z",
        )
    }
    val Brazo by lazy {
        icono(
            "M12.409 13.017A5 5 0 0 1 22 15c0 3.866-4 7-9 7-4.077 0-8.153-.82-10.371-2.462-.426-.316-.631-.832-.62-1.362C2.118 12.723 2.627 2 10 2a3 3 0 0 1 3 3 2 2 0 0 1-2 2c-1.105 0-1.64-.444-2-1",
            "M15 14a5 5 0 0 0-7.584 2",
            "M9.964 6.825C8.019 7.977 9.5 13 8 15",
        )
    }
    val Fuerza by lazy {
        icono(
            "M17.596 12.768a2 2 0 1 0 2.829-2.829l-1.768-1.767a2 2 0 0 0 2.828-2.829l-2.828-2.828a2 2 0 0 0-2.829 2.828l-1.767-1.768a2 2 0 1 0-2.829 2.829z",
            "m2.5 21.5 1.4-1.4",
            "m20.1 3.9 1.4-1.4",
            "M5.343 21.485a2 2 0 1 0 2.829-2.828l1.767 1.768a2 2 0 1 0 2.829-2.829l-6.364-6.364a2 2 0 1 0-2.829 2.829l1.768 1.767a2 2 0 0 0-2.828 2.829z",
            "m9.6 14.4 4.8-4.8",
        )
    }
    val Agua by lazy {
        icono(
            "M12 22a7 7 0 0 0 7-7c0-2-1-3.9-3-5.5s-3.5-4-4-6.5c-.5 2.5-2 4.9-4 6.5S5 13 5 15a7 7 0 0 0 7 7",
        )
    }
    val Hueso by lazy {
        icono(
            "M17 10c.7-.7 1.69 0 2.5 0a2.5 2.5 0 1 0 0-5 .5.5 0 0 1-.5-.5 2.5 2.5 0 1 0-5 0c0 .81.7 1.8 0 2.5l-7 7c-.7.7-1.69 0-2.5 0a2.5 2.5 0 0 0 0 5c.28 0 .5.22.5.5a2.5 2.5 0 1 0 5 0c0-.81-.7-1.8 0-2.5Z",
        )
    }
    val Fuego by lazy {
        icono(
            "M12 3q1 4 4 6.5t3 5.5a1 1 0 0 1-14 0 5 5 0 0 1 1-3 1 1 0 0 0 5 0c0-2-1.5-3-1.5-5q0-2 2.5-4",
        )
    }
    val Pulso by lazy {
        icono(
            "M2 9.5a5.5 5.5 0 0 1 9.591-3.676.56.56 0 0 0 .818 0A5.49 5.49 0 0 1 22 9.5c0 2.29-1.5 4-3 5.5l-5.492 5.313a2 2 0 0 1-3 .019L5 15c-1.5-1.5-3-3.2-3-5.5",
            "M3.22 13H9.5l.5-1 2 4.5 2-7 1.5 3.5h5.27",
        )
    }
    val Porcentaje by lazy {
        icono(
            "M19 5L5 19",
            "M4 6.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
            "M15 17.5a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0",
        )
    }
    val Proteina by lazy {
        icono(
            "M12 2C8 2 4 8 4 14a8 8 0 0 0 16 0c0-6-4-12-8-12",
        )
    }
    val Medidor by lazy {
        icono(
            "m12 14 4-4",
            "M3.34 19a10 10 0 1 1 17.32 0",
        )
    }
    val Progreso by lazy {
        icono(
            "M16 7h6v6",
            "m22 7-8.5 8.5-5-5L2 17",
        )
    }
    val Grafico by lazy {
        icono(
            "M3 3v16a2 2 0 0 0 2 2h16",
            "m19 9-5 5-4-4-3 3",
        )
    }
    val Tecnico by lazy {
        icono(
            "M6 18h8",
            "M3 22h18",
            "M14 22a7 7 0 1 0 0-14h-1",
            "M9 14h2",
            "M9 12a2 2 0 0 1-2-2V6h6v4a2 2 0 0 1-2 2Z",
            "M12 6V3a1 1 0 0 0-1-1H9a1 1 0 0 0-1 1v3",
        )
    }
    val Persona by lazy {
        icono(
            "M7 8a5 5 0 1 0 10 0a5 5 0 1 0 -10 0",
            "M20 21a8 8 0 0 0-16 0",
        )
    }
    val Editar by lazy {
        icono(
            "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.842 16.174a2 2 0 0 0-.5.83l-1.321 4.352a.5.5 0 0 0 .623.622l4.353-1.32a2 2 0 0 0 .83-.497z",
            "m15 5 4 4",
        )
    }
    val Eliminar by lazy {
        icono(
            "M10 11v6",
            "M14 11v6",
            "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6",
            "M3 6h18",
            "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2",
        )
    }
    val Volver by lazy {
        icono(
            "m12 19-7-7 7-7",
            "M19 12H5",
        )
    }
    val Cuerpo by lazy {
        icono(
            "M12 8v6",
            "m16 21-.59-1.27A32.6 32.6 0 0 0 12 14a32.6 32.6 0 0 0-3.41 5.73L8 21",
            "M5 6s3.5 2 7 2 7-2 7-2",
            "M11 4a1 1 0 1 0 2 0a1 1 0 1 0 -2 0",
        )
    }
    val Capas by lazy {
        icono(
            "M12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83z",
            "M2 12a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 12",
            "M2 17a1 1 0 0 0 .58.91l8.6 3.91a2 2 0 0 0 1.65 0l8.58-3.9A1 1 0 0 0 22 17",
        )
    }
    val Menos by lazy {
        icono(
            "M5 12h14",
        )
    }
    val Mas by lazy {
        icono(
            "M5 12h14",
            "M12 5v14",
        )
    }
    val Repetir by lazy {
        icono(
            "m17 2 4 4-4 4",
            "M3 11v-1a4 4 0 0 1 4-4h14",
            "m7 22-4-4 4-4",
            "M21 13v1a4 4 0 0 1-4 4H3",
        )
    }
    val Hecho by lazy {
        icono(
            "M20 6 9 17l-5-5",
        )
    }
    val Disco by lazy {
        icono(
            "M2 12a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "M10 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
        )
    }
    val Ayuda by lazy {
        icono(
            "M11 12h2a2 2 0 1 0 0-4h-3c-.6 0-1.1.2-1.4.6L3 14",
            "m7 18 1.6-1.4c.3-.4.8-.6 1.4-.6h4c1.1 0 2.1-.4 2.8-1.2l4.6-4.4a2 2 0 0 0-2.75-2.91l-4.2 3.9",
            "m2 13 6 6",
        )
    }
    val Maximo by lazy {
        icono(
            "m17 11-5-5-5 5",
            "m17 18-5-5-5 5",
        )
    }
    val Calendario by lazy {
        icono(
            "M8 2v3",
            "M16 2v3",
            "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1 -2 2h-14a2 2 0 0 1 -2 -2v-14a2 2 0 0 1 2 -2z",
            "M3 9h18",
        )
    }
    val Cintura by lazy {
        icono(
            "M7 3c0 4 3 5 3 9s-4 5-4 9",
            "M17 3c0 4-3 5-3 9s4 5 4 9",
            "M2 12h5",
            "M17 12h5",
        )
    }
    val Cadera by lazy {
        icono(
            "M9 3c0 4-4 6-4 11 0 3 2 5 2.5 7",
            "M15 3c0 4 4 6 4 11 0 3-2 5-2.5 7",
            "M12 21v-3",
            "M8.5 13.5h7",
        )
    }
    val Muslo by lazy {
        icono(
            "M5 3c0 6 2.5 9 3 13v5",
            "M18 3c0 6-4 9-4.5 13v5",
            "M6 9.5h10.5",
        )
    }
}
