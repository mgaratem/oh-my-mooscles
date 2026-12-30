package cl.pesas400

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

// Protocolo de la cuenta de Xiaomi: https://github.com/PiotrMachowski/Xiaomi-cloud-tokens-extractor (licencia MIT)
private val REGIONES = listOf("cn", "de", "us", "ru", "tw", "sg", "in", "i2")
private const val AGENTE = "Android-ABCDEABCDEABC APP/com.xiaomi.mihome APPV/10.5.201"

/** Inicio de sesión pendiente: [pagina] se abre en el navegador y [espera] responde cuando la persona termina. */
class Acceso(val pagina: String, val espera: String, val venceMs: Long)

/** Sesión de Xiaomi. Se usa para buscar las pesas y permanece solo en memoria. */
class Sesion(val usuario: String, val secreto: String, val token: String)

suspend fun iniciarAcceso(): Acceso = withContext(Dispatchers.IO) {
    val parametros = mapOf(
        "_qrsize" to "240",
        "qs" to "%3Fsid%3Dxiaomiio%26_json%3Dtrue",
        "callback" to "https://sts.api.io.mi.com/sts",
        "_hasLogo" to "false",
        "sid" to "xiaomiio",
        "serviceParam" to "",
        "_locale" to "es_ES",
        "_dc" to System.currentTimeMillis().toString(),
    )
    val j = leerCuenta(conectar("https://account.xiaomi.com/longPolling/loginUrl?" + codificar(parametros)).texto())
    Acceso(j.getString("loginUrl"), j.getString("lp"), System.currentTimeMillis() + j.getLong("timeout") * 1000)
}

/** Espera a que la persona inicie sesión en el navegador. Devuelve null si el plazo de Xiaomi termina antes. */
suspend fun esperarSesion(acceso: Acceso): Sesion? = withContext(Dispatchers.IO) {
    while (System.currentTimeMillis() < acceso.venceMs) {
        val j = try {
            leerCuenta(conectar(acceso.espera).texto())
        } catch (_: IOException) {
            // Android corta la conexión mientras el navegador está al frente.
            delay(1000)
            continue
        }
        val final = conectar(j.getString("location"))
        final.texto()
        val token = final.headerFields.entries.filter { it.key.equals("Set-Cookie", ignoreCase = true) }
            .flatMap { it.value }
            .firstOrNull { it.startsWith("serviceToken=") }
            ?: throw IOException("Xiaomi no entregó la sesión")
        return@withContext Sesion(
            j.get("userId").toString(), j.getString("ssecurity"), token.substringAfter('=').substringBefore(';'),
        )
    }
    null
}

/** Busca en todas las regiones las pesas de la cuenta que tienen clave Bluetooth. */
suspend fun buscarPesas(s: Sesion): List<Pesa> = coroutineScope {
    val porRegion = REGIONES.map { region ->
        async(Dispatchers.IO) {
            try {
                pesasDe(s, region)
            } catch (_: IOException) {
                null
            } catch (_: JSONException) {
                null
            }
        }
    }.awaitAll()
    if (porRegion.all { it == null }) throw IOException("Ninguna región respondió")
    porRegion.filterNotNull().flatten().distinctBy { it.mac }
}

private fun pesasDe(s: Sesion, region: String): List<Pesa> {
    val propias = pedir(
        s, region, "/v2/homeroom/gethome",
        """{"fg": true, "fetch_share": true, "fetch_share_dev": true, "limit": 300, "app_ver": 7}""",
    ).optJSONArray("homelist").objetos().map { it.get("id") to s.usuario }
    val compartidas = pedir(s, region, "/v2/user/get_device_cnt", """{"fetch_own": true, "fetch_share": true}""")
        .optJSONObject("share")?.optJSONArray("share_family").objetos().map { it.get("home_id") to it.get("home_owner") }
    return (propias + compartidas).flatMap { (casa, propietario) ->
        pedir(
            s, region, "/v2/home/home_device_list",
            """{"home_owner": $propietario, "home_id": $casa, "limit": 200, "get_split_device": true, "support_smart_home": true}""",
        ).optJSONArray("device_info").objetos()
    }.filter { "scale" in it.optString("model") && "blt" in it.optString("did") }.mapNotNull { d ->
        val clave = pedir(s, region, "/v2/device/blt_get_beaconkey", """{"did":"${d.getString("did")}","pdid":1}""")
        crearPesa(d.optString("name"), d.optString("mac"), clave.optString("beaconkey"))
    }
}

/** Registra la pesa en la cuenta y devuelve la firma que la pesa exige para aceptar su clave. */
suspend fun registrarPesa(s: Sesion, a: Anuncio, did: String?, token: String, clave: String): Credencial = withContext(Dispatchers.IO) {
    val region = regionDe(s)
    val solicitud = JSONObject(mapOf("mac" to a.mac, "model" to a.modelo, "token" to token)).apply { if (did != null) put("did", did) }
    val asignado = pedir(s, region, "/device/bltapplydid", solicitud.toString()).getString("did")
    val r = pedir(s, region, "/v2/device/ble_standard_bind", datosDeRegistro(asignado, a.mac, token, clave))
    val base64Url = Base64.getUrlDecoder()
    Credencial(asignado, base64Url.decode(r.getString("cloud_sign")), r.getLong("utc"), base64Url.decode(r.getString("cloud_cert")))
}

fun datosDeRegistro(did: String, mac: String, token: String, clave: String): String {
    fun propiedad(nombre: String, valor: String) = JSONObject(mapOf("type" to "prop", "key" to nombre, "value" to valor))
    return JSONObject(mapOf("did" to did, "token" to token, "beacon_key" to clave))
        .put("props", JSONArray(listOf(propiedad("bind_key", clave), propiedad("smac", mac))))
        .toString()
}

/** Región con más dispositivos de la cuenta. Una cuenta sin dispositivos usa la de América. */
private suspend fun regionDe(s: Sesion): String = coroutineScope {
    REGIONES.map { region ->
        async(Dispatchers.IO) {
            region to try {
                pedir(s, region, "/v2/homeroom/gethome", """{"fg": true, "limit": 300, "app_ver": 7}""").optJSONArray("homelist").objetos()
                    .sumOf { casa -> (casa.optJSONArray("dids")?.length() ?: 0) + casa.optJSONArray("roomlist").objetos().sumOf { it.optJSONArray("dids")?.length() ?: 0 } }
            } catch (_: IOException) {
                0
            } catch (_: JSONException) {
                0
            }
        }
    }.awaitAll().filter { it.second > 0 }.maxByOrNull { it.second }?.first ?: "us"
}

private fun JSONArray?.objetos(): List<JSONObject> = if (this == null) emptyList() else List(length()) { getJSONObject(it) }

private fun pedir(s: Sesion, region: String, ruta: String, datos: String): JSONObject {
    val nonce = ByteBuffer.allocate(12).putLong(SecureRandom().nextLong()).putInt((System.currentTimeMillis() / 60_000).toInt())
    val campos = firmar(ruta, datos, s.secreto, base64(nonce.array()))
    val servidor = if (region == "cn") "api.io.mi.com" else "$region.api.io.mi.com"
    val c = conectar("https://$servidor/app$ruta?" + codificar(campos)) {
        requestMethod = "POST"
        setRequestProperty("User-Agent", AGENTE)
        setRequestProperty("Accept-Encoding", "identity")
        setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        setRequestProperty("x-xiaomi-protocal-flag-cli", "PROTOCAL-HTTP2")
        setRequestProperty("MIOT-ENCRYPT-ALGORITHM", "ENCRYPT-RC4")
        setRequestProperty(
            "Cookie",
            "userId=${s.usuario}; yetAnotherServiceToken=${s.token}; serviceToken=${s.token}; locale=en_GB; channel=MI_APP_STORE",
        )
    }
    return JSONObject(descifrar(claveDe(s.secreto, campos.getValue("_nonce")), c.texto())).optJSONObject("result") ?: JSONObject()
}

/** Cifra [datos] y agrega las firmas que exige la API. El orden de los campos forma parte de la firma. */
fun firmar(ruta: String, datos: String, secreto: String, nonce: String): Map<String, String> {
    val clave = claveDe(secreto, nonce)
    fun firma(campos: Map<String, String>): String {
        val texto = (listOf("POST", ruta) + campos.map { "${it.key}=${it.value}" } + base64(clave)).joinToString("&")
        return base64(MessageDigest.getInstance("SHA-1").digest(texto.toByteArray()))
    }
    val claros = linkedMapOf("data" to datos)
    claros["rc4_hash__"] = firma(claros)
    val cifrados = claros.mapValues { base64(rc4(clave, it.value.toByteArray())) }
    return cifrados + mapOf("signature" to firma(cifrados), "ssecurity" to secreto, "_nonce" to nonce)
}

fun claveDe(secreto: String, nonce: String): ByteArray =
    MessageDigest.getInstance("SHA-256").digest(Base64.getDecoder().decode(secreto) + Base64.getDecoder().decode(nonce))

fun descifrar(clave: ByteArray, texto: String) = String(rc4(clave, Base64.getDecoder().decode(texto.trim())))

private fun base64(b: ByteArray) = Base64.getEncoder().encodeToString(b)

/** RC4 descartando los primeros 1024 bytes de la secuencia. */
private fun rc4(clave: ByteArray, datos: ByteArray): ByteArray = Cipher.getInstance("RC4").run {
    init(Cipher.ENCRYPT_MODE, SecretKeySpec(clave, "RC4"))
    update(ByteArray(1024))
    doFinal(datos)
}

private fun codificar(campos: Map<String, String>) =
    campos.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }

private fun leerCuenta(texto: String) = JSONObject(texto.removePrefix("&&&START&&&"))

private fun conectar(url: String, ajustar: HttpURLConnection.() -> Unit = {}) =
    (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 30_000
        ajustar()
    }

private fun HttpURLConnection.texto(): String {
    if (responseCode != 200) throw IOException("HTTP $responseCode")
    return inputStream.bufferedReader().use { it.readText() }
}
