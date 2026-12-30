package cl.pesas400

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import javax.crypto.KeyAgreement
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private fun parEc(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

private fun puntoDe(k: KeyPair) = (k.public as ECPublicKey).w.let { coordenada(it.affineX) + coordenada(it.affineY) }

/** Pesa simulada: responde como la S400 con registro versión 2 y comprueba la firma antes de aceptar la clave. */
private class PesaSimulada(
    private val servidor: KeyPair,
    private val version: Int = 2,
    private val perderFragmento: Boolean = false,
) : Canal {
    var clave: String? = null
    var suscritas = listOf<Int>()
    private val tamano = 242
    private val propia = parEc()
    private val salida = mutableMapOf<Int, ArrayDeque<ByteArray>>()
    private var derivada = byteArrayOf()
    private var autorizada = false
    private var tipo = -1
    private var esperados = 0
    private val partes = sortedMapOf<Int, ByteArray>()
    private var perdido = false
    private var credencial = byteArrayOf()

    private fun responder(c: Int, hex: String) = responder(c, hexABytes(hex))
    private fun responder(c: Int, d: ByteArray) {
        check(c in suscritas) { "Notificación en $c sin suscripción" }
        salida.getOrPut(c) { ArrayDeque() }.add(d)
    }

    override suspend fun suscribir(caracteristica: Int) {
        suscritas += caracteristica
    }

    override suspend fun recibir(caracteristica: Int, plazoMs: Long) =
        salida[caracteristica]?.removeFirstOrNull() ?: throw IOException("sin respuesta")

    override suspend fun escribir(caracteristica: Int, datos: ByteArray) {
        val hex = datos.toHexString()
        when (caracteristica) {
            INFO -> if (hex != "03") responder(INFO, "00")
            ORDENES -> when (hex) {
                "a4" -> responder(DATOS, "000004000" + "6f2")
                "a2000000" -> responder(DATOS, "00000200" + "0${version}000000")
                "15000000" -> Unit
                "13000000" -> autorizada = true
                else -> error("Orden $hex")
            }
            DATOS -> when {
                hex.startsWith("00000500") -> {
                    assertEquals("0000050006f2", hex)
                    responder(DATOS, hexABytes("00000401") + ByteArray(tamano - 2) { tamano.toByte() })
                }
                hex.startsWith("00000501") -> assertEquals(tamano + 2, datos.size)
                hex == "00000300" -> Unit
                hex == "00000101" -> puntoDe(propia).toList().chunked(40).forEachIndexed { i, p ->
                    responder(DATOS, byteArrayOf((i + 1).toByte(), 0) + p)
                }
                hex == "00000100" -> Unit
                hex.startsWith("000000") && datos.size == 6 -> {
                    tipo = datos[3].toInt()
                    esperados = datos[4].toInt()
                    partes.clear()
                    responder(DATOS, "00000101")
                }
                else -> recibirParte(datos)
            }
        }
    }

    private fun recibirParte(d: ByteArray) {
        val n = d[0].toInt()
        if (perderFragmento && !perdido && tipo == 7 && n == 1) {
            perdido = true
            partes[-1] = byteArrayOf()
            return
        }
        partes[n] = d.copyOfRange(2, d.size)
        if (partes.size < esperados) return
        if (partes.remove(-1) != null) return responder(DATOS, "000001050100")
        responder(DATOS, "00000100")
        val paquete = partes.values.fold(byteArrayOf()) { a, b -> a + b }
        when (tipo) {
            3 -> {
                val punto = ECPoint(BigInteger(1, paquete.copyOf(32)), BigInteger(1, paquete.copyOfRange(32, 64)))
                derivada = derivar(KeyAgreement.getInstance("ECDH").run {
                    init(propia.private)
                    doPhase(KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(punto, (propia.public as ECPublicKey).params)), true)
                    generateSecret()
                })
                responder(DATOS, "000000030200")
            }
            0 -> credencial = paquete
            7 -> responder(ORDENES, if (autorizada && firmaValida(paquete)) "11000000".also { clave = derivada.copyOfRange(12, 28).toHexString() } else "12000000")
        }
    }

    private fun firmaValida(certificado: ByteArray): Boolean {
        assertArrayEquals(ByteArray(300) { it.toByte() }, certificado)
        assertEquals(92, credencial.size)
        val nonce = hexABytes("101112131415161718191a1b")
        val claveDid = derivada.copyOfRange(28, 44)
        // El cifrado de CCM es simétrico: cifrar de nuevo recupera el texto original.
        val claro = cifrarCcm(credencial.copyOf(88), nonce, claveDid, "devID".toByteArray()).copyOf(88)
        assertArrayEquals(credencial, cifrarCcm(claro, nonce, claveDid, "devID".toByteArray()))
        val firmado = claro.copyOf(20) + derivada.copyOfRange(12, 28) + claro.copyOfRange(84, 88)
        return Signature.getInstance("SHA256withECDSAinP1363Format").run {
            initVerify(servidor.public)
            update(firmado)
            verify(claro.copyOfRange(20, 84))
        }
    }
}

class VinculacionTest {
    private val servidor = parEc()

    private fun firmar(did: String, clave: String, utc: Long, llave: KeyPair = servidor): Credencial {
        val mensaje = ByteArrayOutputStream().apply {
            write(ByteArray(20 - did.length)); write(did.toByteArray()); write(hexABytes(clave))
            write(ByteArray(4) { (utc shr (8 * it)).toByte() })
        }.toByteArray()
        val firma = Signature.getInstance("SHA256withECDSAinP1363Format").run { initSign(llave.private); update(mensaje); sign() }
        return Credencial(did, firma, utc, ByteArray(300) { it.toByte() })
    }

    @Test fun `registra la pesa y devuelve la clave que ella guardó`() {
        val pesa = PesaSimulada(servidor)
        val clave = runBlocking {
            vincular(pesa) { did, token, clave ->
                assertNull(did)
                assertEquals(24, token.length)
                firmar("blt.3.1a2b3c4d5e6f7", clave, 1_790_000_000)
            }
        }
        assertTrue(claveValida(clave))
        assertEquals(pesa.clave, clave)
        assertEquals(listOf(0x1B, 0x1A, INFO, DATOS, ORDENES, 0x17, 0x18), pesa.suscritas)
    }

    @Test fun `reenvía el fragmento que la pesa perdió`() {
        val pesa = PesaSimulada(servidor, perderFragmento = true)
        val clave = runBlocking { vincular(pesa) { _, _, clave -> firmar("blt.3.abc", clave, 1_790_000_000) } }
        assertEquals(pesa.clave, clave)
    }

    @Test fun `falla si la firma no es de Xiaomi`() {
        val pesa = PesaSimulada(servidor)
        assertThrows(IOException::class.java) {
            runBlocking { vincular(pesa) { _, _, clave -> firmar("blt.3.abc", clave, 1_790_000_000, parEc()) } }
        }
        assertNull(pesa.clave)
    }

    @Test fun `no pide autorización si la pesa usa otra versión`() {
        assertThrows(VersionNoCompatible::class.java) {
            runBlocking { vincular(PesaSimulada(servidor, version = 1)) { _, _, _ -> error("No debe pedir la firma") } }
        }
    }

    // Vector de cryptography (Python): HKDF(SHA256, 64, salt=None, info="mible-setup-info") y AESCCM(tag_length=4).
    @Test fun `deriva y cifra igual que la implementación de referencia`() {
        val derivada = derivar(ByteArray(32) { it.toByte() })
        assertEquals("83d3ce31ee8ca124d82039c38f614b5c9e69bab29edee12148002a2b92cfd4e1f0507572fa38504ec3cd71d35cbc1d995d193db661c8bf46f6763e7bca55ee40", derivada.toHexString())
        val cifrado = cifrarCcm(ByteArray(88) { it.toByte() }, hexABytes("101112131415161718191a1b"), derivada.copyOfRange(28, 44), "devID".toByteArray())
        assertEquals("568d4a40eeef3a6845965575abe9504bfb11558295c298b90aaa6e9f21f5851d595f0bf485832e76f82858f212ea9ec79df6a6e256594e99c64ec0997646546e6055d09fca3544303971b1413613b8c97af5dd327cd68383f39960c1", cifrado.toHexString())
    }

    @Test fun `distingue una pesa nueva de una vinculada`() {
        val nueva = leerAnuncio("AA:BB:CC:DD:EE:FF", hexABytes("1058d53b01"))!!
        assertFalse(nueva.vinculada)
        assertEquals("yunmai.scales.ms104", nueva.modelo)
        assertTrue(leerAnuncio("AA:BB:CC:DD:EE:FF", hexABytes("4859d53b0abc078ff2348c844138e930220000009e538599"))!!.vinculada)
        assertNull(leerAnuncio("AA:BB:CC:DD:EE:FF", hexABytes("4859054b12")))
    }
}
