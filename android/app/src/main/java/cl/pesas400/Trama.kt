package cl.pesas400

import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

// Formato de trama: https://github.com/Bluetooth-Devices/xiaomi-ble
private val IDS_S400 = setOf(0x30D9, 0x3BD5, 0x48CF, 0x4FC2)
private val IDS_S400_PRO = setOf(0x4B05, 0x78BD)

/** Valor con que la S400 Pro indica que la trama no trae peso. La S400 envía 0. */
private const val SIN_PESO = 0x7FF

/** Pesa conectada: [clave] descifra los anuncios que envía desde [mac]. */
data class Pesa(val nombre: String, val mac: String, val clave: String)

fun macValida(t: String) = Regex("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}").matches(t.trim())

fun claveValida(t: String) = Regex("[0-9A-Fa-f]{32}").matches(t.trim())

fun crearPesa(nombre: String, mac: String, clave: String): Pesa? =
    if (macValida(mac) && claveValida(clave)) Pesa(nombre.ifBlank { "Xiaomi S400" }, mac.trim().uppercase(), clave.trim().lowercase()) else null

data class Lectura(
    val pesoKg: Double?,
    val pulso: Int?,
    val impedanciaOhm: Double?,
    val marcaPesa: Long,
)

sealed interface Trama {
    data object OtroDispositivo : Trama
    data object SinMedicion : Trama
    data object ClaveIncorrecta : Trama
    data class Medicion(val lectura: Lectura) : Trama
}

fun hexABytes(hex: String): ByteArray =
    hex.replace(":", "").chunked(2).map { it.toInt(16).toByte() }.toByteArray()

fun interpretar(d: ByteArray, mac: ByteArray, clave: ByteArray): Trama {
    fun u8(b: ByteArray, i: Int) = b[i].toInt() and 0xFF
    if (d.size < 5 || (u8(d, 2) or (u8(d, 3) shl 8)) !in IDS_S400 + IDS_S400_PRO) return Trama.OtroDispositivo

    val control = u8(d, 0) or (u8(d, 1) shl 8)
    val cifrada = control and 0x08 != 0
    val conMac = control and 0x10 != 0
    val conCapacidad = control and 0x20 != 0
    val conObjeto = control and 0x40 != 0
    if (!cifrada || !conObjeto) return Trama.SinMedicion

    var i = if (conMac) 11 else 5
    if (conCapacidad) {
        if (d.size <= i) return Trama.SinMedicion
        i += if (u8(d, i) and 0x20 != 0) 2 else 1
    }
    if (d.size < i + 9) return Trama.SinMedicion

    val fin = d.size
    val nonce = mac.reversedArray() + d.copyOfRange(2, 5) + d.copyOfRange(fin - 7, fin - 4)
    val p = descifrarCcm(d.copyOfRange(i, fin - 7), d.copyOfRange(fin - 4, fin), nonce, clave)
        ?: return Trama.ClaveIncorrecta
    if (p.size != 12 || u8(p, 0) != 0x16 || u8(p, 1) != 0x6E || u8(p, 2) != 9) return Trama.SinMedicion

    fun u32(o: Int) = (0..3).fold(0L) { a, k -> a or (u8(p, o + k).toLong() shl (8 * k)) }
    val v = u32(4)
    val peso = (v and 0x7FF).toInt().let { if (it == SIN_PESO) 0 else it }
    val pulso = (v shr 11 and 0x7F).toInt()
    val impedancia = (v shr 18).toInt()
    if (peso == 0 && pulso == 0 && impedancia == 0) return Trama.SinMedicion
    return Trama.Medicion(
        Lectura(
            pesoKg = if (peso > 0) peso / 10.0 else null,
            pulso = if (pulso in 1..126) pulso + 50 else null,
            impedanciaOhm = if (impedancia > 0) impedancia / 10.0 else null,
            marcaPesa = u32(8),
        )
    )
}

/** AES-128-CCM con nonce de 12 bytes, tag de 4 y dato asociado 0x11. Devuelve null si el tag no coincide. */
private fun descifrarCcm(cifrado: ByteArray, tag: ByteArray, nonce: ByteArray, clave: ByteArray): ByteArray? {
    val claro = flujoCcm(cifrado, nonce, clave)
    return if (tagCcm(claro, nonce, clave, byteArrayOf(0x11)).contentEquals(tag)) claro else null
}

/** AES-128-CCM con nonce de 12 bytes. Devuelve el texto cifrado seguido del tag de 4 bytes. */
fun cifrarCcm(claro: ByteArray, nonce: ByteArray, clave: ByteArray, asociado: ByteArray): ByteArray =
    flujoCcm(claro, nonce, clave) + tagCcm(claro, nonce, clave, asociado)

private fun aes(clave: ByteArray) = Cipher.getInstance("AES/ECB/NoPadding").apply { init(Cipher.ENCRYPT_MODE, SecretKeySpec(clave, "AES")) }

private fun largo(n: Int) = byteArrayOf((n shr 16).toByte(), (n shr 8).toByte(), n.toByte())

private fun flujoCcm(datos: ByteArray, nonce: ByteArray, clave: ByteArray): ByteArray {
    val aes = aes(clave)
    fun contador(n: Int) = aes.doFinal(byteArrayOf(0x02) + nonce + largo(n))
    return ByteArray(datos.size) { (datos[it].toInt() xor contador(it / 16 + 1)[it % 16].toInt()).toByte() }
}

private fun tagCcm(claro: ByteArray, nonce: ByteArray, clave: ByteArray, asociado: ByteArray): ByteArray {
    val aes = aes(clave)
    fun rellenar(b: ByteArray) = b.copyOf((b.size + 15) / 16 * 16)
    val datos = byteArrayOf(0x4A) + nonce + largo(claro.size) + rellenar(byteArrayOf(0, asociado.size.toByte()) + asociado) + rellenar(claro)
    var mac = ByteArray(16)
    for (o in datos.indices step 16) {
        mac = aes.doFinal(ByteArray(16) { (mac[it].toInt() xor datos[o + it].toInt()).toByte() })
    }
    val s0 = aes.doFinal(byteArrayOf(0x02) + nonce + largo(0))
    return ByteArray(4) { (mac[it].toInt() xor s0[it].toInt()).toByte() }
}
