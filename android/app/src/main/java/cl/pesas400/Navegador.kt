package cl.pesas400

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * Abre la página en una pestaña del navegador que queda sobre la app, dentro de la misma tarea.
 * El extra de sesión es el que identifica a una Custom Tab.
 */
fun abrirPagina(contexto: Context, url: String) = contexto.startActivity(
    Intent(Intent.ACTION_VIEW, Uri.parse(url))
        .putExtras(Bundle().apply { putBinder("android.support.customtabs.extra.SESSION", null) })
)

/** Cierra la pestaña abierta con [abrirPagina] y vuelve a mostrar la app. */
fun cerrarPagina(contexto: Context) = contexto.startActivity(
    Intent(contexto, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
)
