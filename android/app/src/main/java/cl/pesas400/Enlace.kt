package cl.pesas400

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException

private fun uuid(corto: Int) = UUID.fromString("%08x-0000-1000-8000-00805f9b34fb".format(corto))

private const val BUSQUEDA_MS = 60_000L
private const val ESPERA_OTRA_PESA_MS = 8_000L

/** Busca una pesa sin vincular, la registra en la cuenta y devuelve su clave. [alEncontrar] avisa que empieza el registro. */
suspend fun vincularPesaNueva(contexto: Context, sesion: Sesion, alEncontrar: () -> Unit): Pesa {
    var primeraVinculada: Long? = null
    val anuncio = withTimeoutOrNull(BUSQUEDA_MS) {
        anuncios(contexto).first {
            val ahora = System.currentTimeMillis()
            if (it.vinculada && primeraVinculada == null) primeraVinculada = ahora
            !it.vinculada || ahora - primeraVinculada!! > ESPERA_OTRA_PESA_MS
        }
    }
    if (anuncio?.vinculada ?: (primeraVinculada != null)) throw FallaAlVincular(
        "Encontré una S400 que ya está vinculada. Si es tuya, elige «Ya la usé con otra app». Si era de otra persona, restablécela: " +
            "mantén presionado 7 segundos el botón que está bajo la tapa de las pilas. Eso borra los datos guardados en la pesa."
    )
    if (anuncio == null) throw FallaAlVincular("No encontré ninguna S400. Súbete para despertarla, deja el teléfono cerca e inténtalo de nuevo.")
    alEncontrar()
    val clave = try {
        Enlace(contexto, anuncio.mac).use { enlace ->
            enlace.abrir()
            vincular(enlace) { did, token, clave ->
                try {
                    registrarPesa(sesion, anuncio, did, token, clave)
                } catch (_: IOException) {
                    throw SinAutorizacion()
                } catch (_: JSONException) {
                    throw SinAutorizacion()
                } catch (_: IllegalArgumentException) {
                    throw SinAutorizacion()
                }
            }
        }
    } catch (e: FallaAlVincular) {
        throw e
    } catch (_: IOException) {
        throw FallaAlVincular("La conexión con la pesa se interrumpió. Súbete para despertarla, deja el teléfono cerca e inténtalo de nuevo.")
    }
    return crearPesa("Xiaomi S400", anuncio.mac, clave)!!
}

/** Pesas S400 al alcance. Requiere el permiso BLUETOOTH_SCAN concedido. */
@SuppressLint("MissingPermission")
fun anuncios(contexto: Context): Flow<Anuncio> = callbackFlow {
    val radio = contexto.getSystemService(BluetoothManager::class.java).adapter?.bluetoothLeScanner
        ?: throw FallaAlVincular("Enciende el Bluetooth e inténtalo de nuevo.")
    val servicio = ParcelUuid(uuid(0xFE95))
    val respuesta = object : ScanCallback() {
        override fun onScanResult(tipo: Int, r: ScanResult) {
            r.scanRecord?.getServiceData(servicio)?.let { leerAnuncio(r.device.address, it) }?.let { trySend(it) }
        }

        override fun onScanFailed(codigo: Int) {
            close(FallaAlVincular("No se pudo iniciar la búsqueda Bluetooth (código $codigo)."))
        }
    }
    radio.startScan(null, ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), respuesta)
    awaitClose { radio.stopScan(respuesta) }
}

/** Conexión Bluetooth con una pesa. Requiere el permiso BLUETOOTH_CONNECT concedido. */
@SuppressLint("MissingPermission")
@Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
class Enlace(private val contexto: Context, private val mac: String) : BluetoothGattCallback(), Canal, AutoCloseable {
    private val estados = Channel<Int>(Channel.UNLIMITED)
    private val notificaciones = ConcurrentHashMap<UUID, Channel<ByteArray>>()
    private var gatt: BluetoothGatt? = null

    suspend fun abrir() {
        val adaptador = contexto.getSystemService(BluetoothManager::class.java).adapter ?: throw IOException("Este teléfono no tiene Bluetooth")
        operar { gatt = adaptador.getRemoteDevice(mac).connectGatt(contexto, false, this, BluetoothDevice.TRANSPORT_LE); gatt != null }
        operar { gatt!!.requestMtu(517) }
        operar { gatt!!.discoverServices() }
    }

    override suspend fun suscribir(caracteristica: Int) {
        val c = buscar(caracteristica)
        operar {
            val aviso = c.getDescriptor(uuid(0x2902)) ?: return@operar false
            aviso.value = if (c.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            else BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
            gatt!!.setCharacteristicNotification(c, true) && gatt!!.writeDescriptor(aviso)
        }
    }

    override suspend fun escribir(caracteristica: Int, datos: ByteArray) {
        val c = buscar(caracteristica)
        operar {
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
            c.value = datos
            gatt!!.writeCharacteristic(c)
        }
    }

    override suspend fun recibir(caracteristica: Int, plazoMs: Long): ByteArray =
        withTimeoutOrNull(plazoMs) { cola(uuid(caracteristica)).receive() } ?: throw IOException("La pesa no respondió")

    override fun close() {
        gatt?.disconnect()
        gatt?.close()
    }

    /** Android admite una operación a la vez: inicia una y espera su resultado. */
    private suspend fun operar(iniciar: () -> Boolean) {
        if (!iniciar()) throw IOException("El Bluetooth no aceptó la operación")
        val estado = withTimeoutOrNull(20_000) { estados.receive() } ?: throw IOException("La pesa no respondió")
        if (estado != BluetoothGatt.GATT_SUCCESS) throw IOException("Error de Bluetooth $estado")
    }

    private fun buscar(caracteristica: Int): BluetoothGattCharacteristic =
        gatt!!.services.firstNotNullOfOrNull { it.getCharacteristic(uuid(caracteristica)) } ?: throw VersionNoCompatible()

    private fun cola(id: UUID): Channel<ByteArray> = notificaciones.getOrPut(id) { Channel(Channel.UNLIMITED) }

    override fun onConnectionStateChange(g: BluetoothGatt, estado: Int, nuevo: Int) {
        if (nuevo == BluetoothProfile.STATE_CONNECTED) estados.trySend(estado)
        else {
            val corte = IOException("La pesa se desconectó ($estado)")
            estados.close(corte)
            listOf(ORDENES, DATOS, INFO).forEach { cola(uuid(it)).close(corte) }
        }
    }

    override fun onMtuChanged(g: BluetoothGatt, mtu: Int, estado: Int) {
        estados.trySend(estado)
    }

    override fun onServicesDiscovered(g: BluetoothGatt, estado: Int) {
        estados.trySend(estado)
    }

    override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, estado: Int) {
        estados.trySend(estado)
    }

    override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, estado: Int) {
        estados.trySend(estado)
    }

    // Android 13 y posteriores entregan el valor como argumento.
    override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, valor: ByteArray) {
        cola(c.uuid).trySend(valor)
    }

    override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
        cola(c.uuid).trySend(c.value.copyOf())
    }
}
