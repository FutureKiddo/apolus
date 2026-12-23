// Para que Apolus entre en internet como el navegador, también en las redes de institutos y oficinas:
//  · por el proxy que tenga puesto Windows (si no, Java sale directo y esas redes no le dejan);
//  · fiándose también de los certificados que Windows da por buenos: hay redes que revisan las conexiones con un
//    certificado suyo, instalado en sus ordenadores; el navegador lo acepta (usa la lista de Windows) y Java, con la
//    suya, no.
// No se salta nada: es la misma salida, con las mismas reglas de esa red, que tiene el navegador. Lo que la red
// bloquee para el navegador, también lo está para Apolus.
package com.nocheconfy.apolus.pc

import java.net.Socket
import java.security.KeyStore
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLEngine
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509ExtendedTrustManager

object RedDeWindows {
    /** Si alguna conexión solo valió con un certificado de Windows: de quién (la red que revisa las conexiones). */
    @Volatile var certificadoDeLaRed: String? = null
        private set

    /** Lo antes posible, antes de la primera conexión. */
    fun usar() {
        if (System.getProperty("java.net.useSystemProxies") == null) System.setProperty("java.net.useSystemProxies", "true")
        runCatching {
            val java = gestor(null)
            val windows = gestor(KeyStore.getInstance("Windows-ROOT").apply { load(null, null) })
            val ctx = SSLContext.getInstance("TLS")
            ctx.init(null, arrayOf(Ambos(java, windows)), null)
            SSLContext.setDefault(ctx)
            HttpsURLConnection.setDefaultSSLSocketFactory(ctx.socketFactory)
        }.onFailure { System.err.println("Apolus: sin los certificados de Windows (${it.message})") }
    }

    // ------------------------------------------------------------ «Comprobar la conexión» (Ajustes del PC)

    /** Un paso de la comprobación: [bien] null mientras se prueba. */
    data class Paso(val titulo: String, val bien: Boolean?, val detalle: String)

    private val PRUEBAS = listOf(
        Triple("Internet", "https://www.google.com/generate_204", "Llega a internet"),
        Triple("YouTube Music", "https://music.youtube.com/", "Puede buscar canciones"),
        Triple("El audio de las canciones", "https://redirector.googlevideo.com/report_mapping", "Puede bajar el sonido"),
        Triple("Letras", "https://lrclib.net/api/search?q=apolus", "Puede buscar letras"),
        Triple("Portadas", "https://itunes.apple.com/search?term=apolus&limit=1", "Puede bajar portadas"),
    )

    /** Por dónde sale (directo o por el proxy de Windows). */
    fun salida(): String = runCatching {
        val p = java.net.ProxySelector.getDefault()?.select(java.net.URI("https://music.youtube.com/"))?.firstOrNull()
        if (p == null || p.type() == java.net.Proxy.Type.DIRECT) "Directa, sin proxy"
        else "Por el proxy de Windows: " + (p.address() as? java.net.InetSocketAddress)?.let { "${it.hostString}:${it.port}" }
    }.getOrDefault("No se sabe")

    /** Prueba cada cosa por orden y va contando ([alAvanzar] con la lista hasta ahora). */
    fun comprobar(alAvanzar: (List<Paso>) -> Unit) {
        val hechos = mutableListOf(Paso("Salida a internet", true, salida()))
        alAvanzar(hechos.toList())
        for ((titulo, url, bien) in PRUEBAS) {
            alAvanzar(hechos + Paso(titulo, null, "Probando…"))
            hechos += probarUna(titulo, url, bien)
            alAvanzar(hechos.toList())
        }
        certificadoDeLaRed?.let {
            hechos += Paso("Certificado de la red", true,
                "Esta red revisa las conexiones con su propio certificado («$it»). Apolus lo acepta porque Windows lo acepta.")
            alAvanzar(hechos.toList())
        }
    }

    private fun probarUna(titulo: String, url: String, bien: String): Paso {
        val host = java.net.URI(url).host
        return try {
            val c = (java.net.URL(url).openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 8_000; readTimeout = 8_000; instanceFollowRedirects = false
                setRequestProperty("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)")
            }
            try {
                val codigo = c.responseCode
                val a = c.getHeaderField("Location")?.let { runCatching { java.net.URI(it).host }.getOrNull() }
                when {
                    codigo == 407 -> Paso(titulo, false, "El proxy de la red pide usuario y contraseña (Apolus aún no sabe dárselos).")
                    codigo in 300..399 && a != null && !deGoogle(a) && a != host ->
                        Paso(titulo, false, "La red lo manda a otra página ($a): suele ser su aviso de «bloqueado».")
                    codigo in 200..399 -> Paso(titulo, true, bien)
                    codigo == 403 || codigo == 451 -> Paso(titulo, false, "La red no lo deja: contesta «prohibido» ($codigo).")
                    else -> Paso(titulo, false, "Contesta con un error ($codigo).")
                }
            } finally {
                c.disconnect()
            }
        } catch (e: java.net.UnknownHostException) {
            Paso(titulo, false, "No encuentra $host: no hay internet o la red no deja buscar ese nombre (bloqueado).")
        } catch (e: javax.net.ssl.SSLException) {
            Paso(titulo, false, "No se fía de la conexión segura: la red cambia el certificado y ni Java ni Windows lo reconocen.")
        } catch (e: java.net.SocketTimeoutException) {
            Paso(titulo, false, "$host no contesta: la red no deja llegar (bloqueado o cortafuegos).")
        } catch (e: java.net.ConnectException) {
            Paso(titulo, false, "No deja conectar con $host: la red lo bloquea (o el cortafuegos de este ordenador).")
        } catch (e: java.io.IOException) {
            Paso(titulo, false, "No llega a $host (${e.javaClass.simpleName}${e.message?.let { ": " + it.take(80) } ?: ""}).")
        }
    }

    private fun deGoogle(host: String) = listOf("google.com", "youtube.com", "googlevideo.com", "google.es", "gstatic.com")
        .any { host == it || host.endsWith(".$it") }

    /** El resultado en texto, para copiarlo y mandarlo. */
    fun texto(pasos: List<Paso>) = "Apolus · comprobar la conexión\n" + pasos.joinToString("\n") {
        (if (it.bien == true) "[bien] " else if (it.bien == false) "[mal] " else "[…] ") + it.titulo + ": " + it.detalle
    }

    private fun gestor(almacen: KeyStore?): X509ExtendedTrustManager =
        TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply { init(almacen) }
            .trustManagers.filterIsInstance<X509ExtendedTrustManager>().first()

    /** Vale lo que valga para Java o, si no, para Windows (como el navegador). */
    private class Ambos(val java: X509ExtendedTrustManager, val windows: X509ExtendedTrustManager) : X509ExtendedTrustManager() {
        private inline fun probar(cadena: Array<X509Certificate>, f: (X509ExtendedTrustManager) -> Unit) {
            try {
                f(java)
            } catch (e: CertificateException) {
                try {
                    f(windows)
                } catch (e2: CertificateException) {
                    throw e
                }
                certificadoDeLaRed = cadena.lastOrNull()?.issuerX500Principal?.name
                    ?.split(',')?.firstOrNull { it.trim().startsWith("CN=") }?.substringAfter("CN=") ?: "?"
            }
        }

        override fun checkServerTrusted(c: Array<X509Certificate>, t: String) = probar(c) { it.checkServerTrusted(c, t) }
        override fun checkServerTrusted(c: Array<X509Certificate>, t: String, s: Socket?) = probar(c) { it.checkServerTrusted(c, t, s) }
        override fun checkServerTrusted(c: Array<X509Certificate>, t: String, e: SSLEngine?) = probar(c) { it.checkServerTrusted(c, t, e) }
        override fun checkClientTrusted(c: Array<X509Certificate>, t: String) = probar(c) { it.checkClientTrusted(c, t) }
        override fun checkClientTrusted(c: Array<X509Certificate>, t: String, s: Socket?) = probar(c) { it.checkClientTrusted(c, t, s) }
        override fun checkClientTrusted(c: Array<X509Certificate>, t: String, e: SSLEngine?) = probar(c) { it.checkClientTrusted(c, t, e) }
        override fun getAcceptedIssuers(): Array<X509Certificate> = java.acceptedIssuers + windows.acceptedIssuers
    }
}
