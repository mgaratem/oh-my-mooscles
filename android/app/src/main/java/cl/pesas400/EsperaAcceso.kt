package cl.pesas400

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext

/** Mantiene la conexión a internet de la app mientras la página de Xiaomi está al frente. */
class EsperaAcceso : Service() {
    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java)
            .createNotificationChannel(NotificationChannel(CANAL, "Conexión de la pesa", NotificationManager.IMPORTANCE_LOW))
        val aviso = Notification.Builder(this, CANAL)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Esperando tu inicio de sesión en Xiaomi")
            .build()
        startForeground(1, aviso, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        return START_NOT_STICKY
    }

    private companion object {
        const val CANAL = "acceso"
    }
}

/** Activa [EsperaAcceso] mientras este elemento está en pantalla. */
@Composable
fun MantenerConexion() {
    val contexto = LocalContext.current
    DisposableEffect(Unit) {
        val servicio = Intent(contexto, EsperaAcceso::class.java)
        contexto.startService(servicio)
        onDispose { contexto.stopService(servicio) }
    }
}
