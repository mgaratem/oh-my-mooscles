package cl.pesas400

import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.delay

// Protocolo de registro: https://github.com/kbpk/xiaomi-s400-homeassistant (licencia MIT)
const val ORDENES = 0x10
const val DATOS = 0x19
const val INFO = 0x1C
private val CONSULTAS = listOf("00", "01", "080100", "03")
private val NONCE_DID = hexABytes("101112131415161718191a1b")

/** Conexión con la pesa. Cada característica se nombra por su identificador corto. */
interface Canal {
    suspend fun suscribir(caracteristica: Int)
    suspend fun escribir(caracteristica: Int, datos: ByteArray)

    /** Espera la siguiente notificación. Lanza [IOException] si la pesa se desconecta o el plazo termina. */
    suspend fun recibir(caracteristica: Int, plazoMs: Long = 12_000): ByteArray
}

/** Autorización de Xiaomi para registrar una pesa con la clave que se acaba de acordar con ella. */
class Credencial(val did: String, val firma: ByteArray, val utc: Long, val certificado: ByteArray)

/** Falla al vincular, con un mensaje para mostrar en pantalla. */
open class FallaAlVincular(mensaje: String) : IOException(mensaje)

class VersionNoCompatible : FallaAlVincular(
    "La app aún no puede vincular esta versión de la pesa. Vincúlala en Xiaomi Home y elige «Ya la usé con otra app»."
)

class SinAutorizacion : FallaAlVincular("Xiaomi no autorizó la vinculación. Revisa tu internet e inténtalo de nuevo.")

/** Nombre que da Xiaomi a cada S400 según el identificador que anuncia. */
private val MODELOS = mapOf(
    0x30D9 to "yunmai.scales.ms103",
    0x3BD5 to "yunmai.scales.ms104",
    0x48CF to "yunmai.scales.ms107",
    0x4FC2 to "xiaomi.scales.ms115",
)

/** Anuncio de una S400 al alcance. [vinculada] indica que ya está registrada en una cuenta. */
data class Anuncio(val mac: String, val modelo: String, val vinculada: Boolean)

fun leerAnuncio(mac: String, d: ByteArray): Anuncio? {
    if (d.size < 5) return null
    return Anuncio(mac, MODELOS[u16(d, 2)] ?: return null, vinculada = u16(d, 0) and 0x100 != 0)
}

/**
 * Registra una pesa nueva y devuelve su clave Bluetooth.
 * [autorizar] recibe el identificador que informe la pesa, el token y la clave, y obtiene la firma de Xiaomi.
 */
suspend fun vincular(canal: Canal, autorizar: suspend (did: String?, token: String, clave: String) -> Credencial): String {
    listOf(0x1B, 0x1A, INFO, DATOS).forEach { canal.suscribir(it) }
    for (consulta in CONSULTAS) {
        canal.escribir(INFO, hexABytes(consulta))
        try {
            canal.recibir(INFO, 2_000)
        } catch (_: IOException) {
            // La respuesta a estas consultas es opcional.
        }
    }
    val tamano = acordarTamano(canal)
    listOf(ORDENES, 0x17, 0x18).forEach { canal.suscribir(it) }

    canal.escribir(ORDENES, hexABytes("a2000000"))
    val info = canal.recibirPaquete(0x00)
    if (info.size < 4 || u16(info, 0) != 2 || u16(info, 2) != 0) throw VersionNoCompatible()
    val did = if (info.size == 24) String(info.copyOfRange(4, 24)).trimStart('\u0000').ifEmpty { null } else null

    val par = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    val publica = par.public as ECPublicKey
    canal.escribir(ORDENES, hexABytes("15000000"))
    canal.enviarPaquete(0x03, coordenada(publica.w.affineX) + coordenada(publica.w.affineY), tamano)
    val ajena = canal.recibirPaquete(0x03)
    if (ajena.size != 64) throw IOException("Clave pública de ${ajena.size} bytes")
    val punto = ECPoint(BigInteger(1, ajena.copyOf(32)), BigInteger(1, ajena.copyOfRange(32, 64)))
    val secreto = KeyAgreement.getInstance("ECDH").run {
        init(par.private)
        doPhase(KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(punto, publica.params)), true)
        generateSecret()
    }
    val derivada = derivar(secreto)
    val token = derivada.copyOfRange(0, 12)
    val clave = derivada.copyOfRange(12, 28)
    val claveDid = derivada.copyOfRange(28, 44)

    val c = autorizar(did, token.toHexString(), clave.toHexString())
    val texto = c.did.toByteArray()
    if (texto.size > 20 || c.firma.size != 64) throw IOException("Credencial de Xiaomi con otro formato")
    val claro = ByteArray(20 - texto.size) + texto + c.firma + ByteArray(4) { (c.utc shr (8 * it)).toByte() }
    canal.escribir(ORDENES, hexABytes("13000000"))
    canal.enviarPaquete(0x00, cifrarCcm(claro, NONCE_DID, claveDid, "devID".toByteArray()), tamano)
    canal.enviarPaquete(0x07, c.certificado, tamano)
    val resultado = canal.recibir(ORDENES)
    if (!resultado.contentEquals(hexABytes("11000000"))) throw IOException("La pesa rechazó el registro: ${resultado.toHexString()}")
    return clave.toHexString()
}

/** Acuerda con la pesa cuántos bytes lleva cada fragmento. */
private suspend fun acordarTamano(canal: Canal): Int {
    canal.escribir(ORDENES, hexABytes("a4"))
    val oferta = canal.recibir(DATOS)
    if (!oferta.empiezaCon("00000400") || oferta.size < 6) throw IOException("Oferta inesperada: ${oferta.toHexString()}")
    canal.escribir(DATOS, hexABytes("00000500") + oferta.drop(4))
    val prueba = canal.recibir(DATOS)
    val tamano = oferta[5].toInt() and 0xFF
    if (!prueba.empiezaCon("00000401") || prueba.size - 2 != tamano) throw IOException("La pesa no confirmó el tamaño $tamano")
    canal.escribir(DATOS, hexABytes("00000501") + prueba.drop(4))
    return tamano
}

private suspend fun Canal.enviarPaquete(tipo: Int, datos: ByteArray, tamano: Int) {
    val partes = datos.toList().chunked(tamano) { it.toByteArray() }
    escribir(DATOS, byteArrayOf(0, 0, 0, tipo.toByte()) + dosBytes(partes.size))
    val listo = recibir(DATOS)
    if (!listo.contentEquals(hexABytes("00000101"))) throw IOException("La pesa no aceptó el paquete $tipo: ${listo.toHexString()}")
    var pendientes = (1..partes.size).toList()
    repeat(8) {
        for (n in pendientes) {
            escribir(DATOS, dosBytes(n) + partes[n - 1])
            delay(120)
        }
        val r = recibir(DATOS)
        if (r.contentEquals(hexABytes("00000100"))) return
        if (!r.empiezaCon("00000105")) throw IOException("Respuesta inesperada al paquete $tipo: ${r.toHexString()}")
        pendientes = (4 until r.size - 1 step 2).map { u16(r, it) }.filter { it in 1..partes.size }
    }
    throw IOException("La pesa no recibió completo el paquete $tipo")
}

private suspend fun Canal.recibirPaquete(tipo: Int): ByteArray {
    val inicio = recibir(DATOS)
    if (inicio.size < 4 || inicio[3].toInt() != tipo) throw IOException("Se esperaba el paquete $tipo: ${inicio.toHexString()}")
    if (inicio.empiezaCon("000002")) {
        escribir(DATOS, hexABytes("00000300"))
        return inicio.copyOfRange(4, inicio.size)
    }
    if (!inicio.empiezaCon("000000") || inicio.size < 6) throw IOException("Paquete inesperado: ${inicio.toHexString()}")
    escribir(DATOS, hexABytes("00000101"))
    var datos = byteArrayOf()
    for (n in 1..u16(inicio, 4)) {
        val parte = recibir(DATOS)
        if (parte.size < 2 || u16(parte, 0) != n) throw IOException("Se esperaba el fragmento $n")
        datos += parte.drop(2)
    }
    escribir(DATOS, hexABytes("00000100"))
    return datos
}

/** HKDF-SHA256 sin sal, 64 bytes. */
fun derivar(secreto: ByteArray): ByteArray {
    fun hmac(clave: ByteArray, datos: ByteArray) =
        Mac.getInstance("HmacSHA256").run { init(SecretKeySpec(clave, "HmacSHA256")); doFinal(datos) }
    val base = hmac(ByteArray(32), secreto)
    val info = "mible-setup-info".toByteArray()
    val primero = hmac(base, info + 1)
    return primero + hmac(base, primero + info + 2)
}

/** Entero sin signo de 32 bytes. */
fun coordenada(n: BigInteger): ByteArray = n.toByteArray().let { if (it.size > 32) it.copyOfRange(it.size - 32, it.size) else ByteArray(32 - it.size) + it }

private fun u16(d: ByteArray, i: Int) = (d[i].toInt() and 0xFF) or ((d[i + 1].toInt() and 0xFF) shl 8)

private fun dosBytes(n: Int) = byteArrayOf(n.toByte(), (n shr 8).toByte())

private fun ByteArray.empiezaCon(hex: String) = hexABytes(hex).let { size >= it.size && copyOf(it.size).contentEquals(it) }
