// Lo criptográfico del Enlace, con lo que ya trae Java (nada de librerías):
//  · al enlazar, cada aparato crea una clave EC P-256 de un solo uso y las dos se mezclan (ECDH): de ahí sale un
//    secreto que nadie más en la Wi-Fi puede calcular, y un código de 6 cifras que sale igual en las dos pantallas
//    (como al emparejar unos cascos Bluetooth). Si no coincide, hay alguien en medio y no se acepta.
//  · cada vez que se conectan, los dos demuestran que tienen el secreto (HMAC sobre dos números al azar) sin enviarlo.
//  · y todo lo que se dicen después va cifrado con AES-GCM (con un contador: un mensaje repetido no vale).
package com.nocheconfy.apolus.enlace

import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object Cifra {
    private val azar = SecureRandom()

    fun b64(b: ByteArray): String = Base64.getEncoder().encodeToString(b)
    fun deB64(s: String): ByteArray = Base64.getDecoder().decode(s)

    fun alAzar(n: Int = 16): String = ByteArray(n).also { azar.nextBytes(it) }.let(::b64)

    fun parClaves(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    fun publica(kp: KeyPair): String = b64(kp.public.encoded)

    /** El secreto que sale de mezclar mi clave privada con la pública del otro (el mismo en los dos lados). */
    fun mezclar(mia: PrivateKey, suya: String): ByteArray {
        val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(deB64(suya)))
        return KeyAgreement.getInstance("ECDH").run { init(mia); doPhase(pub, true); generateSecret() }
    }

    private fun sha(vararg partes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").run {
        partes.forEach { update(it) }
        digest()
    }

    /** Las dos públicas siempre en el mismo orden, para que los dos calculen lo mismo. */
    private fun juntas(a: String, b: String): ByteArray = (if (a < b) a + b else b + a).toByteArray()

    /** El código que se enseña en las dos pantallas al enlazar («482 913»). */
    fun codigo(secreto: ByteArray, a: String, b: String): String {
        val h = sha("apolus-codigo".toByteArray(), secreto, juntas(a, b))
        val n = ((h[0].toLong() and 0xff) shl 24 or (h[1].toLong() and 0xff shl 16) or (h[2].toLong() and 0xff shl 8) or (h[3].toLong() and 0xff)) % 1_000_000
        return "%06d".format(n)
    }

    /** La clave que se guarda para siempre con ese aparato. */
    fun clave(secreto: ByteArray, a: String, b: String): ByteArray = sha("apolus-clave".toByteArray(), secreto, juntas(a, b))

    fun hmac(k: ByteArray, texto: String): ByteArray = Mac.getInstance("HmacSHA256").run {
        init(SecretKeySpec(k, "HmacSHA256"))
        doFinal(texto.toByteArray())
    }

    fun firma(k: ByteArray, texto: String): String = b64(hmac(k, texto))

    fun iguales(a: String, b: String): Boolean = MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

    /** La contraseña de las direcciones de audio y portadas (http://…/audio/12?t=…), fija para cada pareja. */
    fun token(k: ByteArray): String = hmac(k, "apolus-http").take(16).joinToString("") { "%02x".format(it) }

    /**
     * Un sentido de la conversación cifrado: cada mensaje lleva su número (el vector de AES-GCM es el sentido + ese
     * número), así que uno repetido o cambiado de orden no se acepta.
     */
    class Canal(clave: ByteArray, inicie: Boolean) {
        private val k = SecretKeySpec(clave, "AES")
        private val mio = if (inicie) 1 else 2
        private val suyo = if (inicie) 2 else 1
        private var enviados = 0L
        private var recibidos = 0L

        private fun vector(sentido: Int, n: Long) = ByteArray(12).also {
            it[0] = sentido.toByte()
            for (i in 0 until 8) it[4 + i] = (n ushr (56 - 8 * i)).toByte()
        }

        @Synchronized
        fun cifrar(texto: String): String {
            val n = ++enviados
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, k, GCMParameterSpec(128, vector(mio, n))) }
            val datos = c.doFinal(texto.toByteArray(Charsets.UTF_8))
            val todo = ByteArray(8 + datos.size)
            for (i in 0 until 8) todo[i] = (n ushr (56 - 8 * i)).toByte()
            System.arraycopy(datos, 0, todo, 8, datos.size)
            return b64(todo)
        }

        /** null si no es de quien dice ser (o es uno ya visto). */
        @Synchronized
        fun descifrar(linea: String): String? = runCatching {
            val todo = deB64(linea)
            if (todo.size < 8 + 16) return null
            var n = 0L
            for (i in 0 until 8) n = (n shl 8) or (todo[i].toLong() and 0xff)
            if (n <= recibidos) return null
            val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, vector(suyo, n))) }
            val texto = String(c.doFinal(todo, 8, todo.size - 8), Charsets.UTF_8)
            recibidos = n
            texto
        }.getOrNull()
    }
}
