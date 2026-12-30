package cl.pesas400

import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid

/** Escucha los anuncios Bluetooth de la pesa. Requiere el permiso BLUETOOTH_SCAN concedido. */
@SuppressLint("MissingPermission")
class Escaner(
    contexto: Context,
    private val pesa: Pesa,
    private val alRecibir: (Trama) -> Unit,
    private val alFallar: (Int) -> Unit,
) {
    private val adaptador = contexto.getSystemService(BluetoothManager::class.java).adapter
    private val servicio = ParcelUuid.fromString("0000fe95-0000-1000-8000-00805f9b34fb")
    private val mac = hexABytes(pesa.mac)
    private val clave = hexABytes(pesa.clave)

    private val respuesta = object : ScanCallback() {
        override fun onScanResult(tipo: Int, r: ScanResult) {
            if (!r.device.address.equals(pesa.mac, ignoreCase = true)) return
            val datos = r.scanRecord?.getServiceData(servicio) ?: return
            val trama = interpretar(datos, mac, clave)
            if (trama != Trama.OtroDispositivo) alRecibir(trama)
        }

        override fun onScanFailed(codigo: Int) = alFallar(codigo)
    }

    val encendido: Boolean get() = adaptador?.isEnabled == true

    fun iniciar() {
        val opciones = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        adaptador?.bluetoothLeScanner?.startScan(null, opciones, respuesta)
    }

    fun detener() {
        if (encendido) adaptador?.bluetoothLeScanner?.stopScan(respuesta)
    }
}
