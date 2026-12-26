// Elysium (la isla, la ventana pequeña de la letra, las teclas del Stream Dock…) habla aquí con Apolus. Solo escucha en
// 127.0.0.1 (nada de fuera del PC).
//   GET  /letra            → la canción, el desfase y la letra (líneas y palabras, en ms de la letra)
//   GET  /letra?desfase    → solo el título y el desfase (Elysium lo pregunta cada pocos segundos mientras suena)
//   GET  /estado           → {"cancion": {"id","titulo","artista"} | null, "sonando", "meGusta", "version"} (barato: no toca
//                            el hilo de la ventana; se puede preguntar cada 2–3 s)
//   GET  /portada?lado=144 → la portada de ahora en JPEG, cuadrada, de ese lado (16–1024); 404 si no lleva
//   POST /mando?accion=X   → X = alternar | siguiente | anterior | megusta | girar | mostrar; responde como /estado, ya
//                            cambiado, o {"error": …}. Exige la cabecera «X-Apolus-Mando: 1».
// La línea que empieza en t (ms de la letra) suena en t + desfase (ms de la canción), como en Apolus.
//
// Para que una página abierta en el navegador no pueda usarlo:
//  · todas las rutas comprueban que Host sea 127.0.0.1:47763 o localhost:47763 (si no, 403: contra el DNS rebinding);
//  · /mando solo va por POST y con la cabecera propia: un navegador tendría que pedir permiso (CORS) para mandarla, y
//    aquí no se contesta a OPTIONS ni se pone ningún Access-Control-Allow-*, así que nunca se lo damos.
package com.nocheconfy.apolus.pc

import androidx.compose.ui.graphics.asSkiaBitmap
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Favoritas
import com.nocheconfy.apolus.datos.Oraculo
import com.nocheconfy.apolus.datos.Portadas
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Contexto
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors
import javax.swing.SwingUtilities

object PuenteElysium {
    const val PUERTO = 47763
    private val HOSTS = setOf("127.0.0.1:$PUERTO", "localhost:$PUERTO")

    /** Traer la ventana delante (lo mismo que cuando se abre Apolus otra vez); lo pone Main. */
    @Volatile private var alMostrar: (() -> Unit)? = null

    /** La última portada servida (la misma canción y el mismo lado no se vuelven a hacer). */
    @Volatile private var ultimaPortada: Triple<Long, Int, ByteArray>? = null

    private class Rechazo(val codigo: Int, mensaje: String) : Exception(mensaje)

    fun iniciar(ctx: Contexto, mostrar: () -> Unit = {}) {
        alMostrar = mostrar
        runCatching {
            val s = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), PUERTO), 8)
            s.createContext("/letra") { ex -> json(ex) { if (ex.requestURI.query?.contains("desfase") == true) desfase() else letra(ctx) } }
            s.createContext("/estado") { ex -> json(ex) { soloGet(ex); estado() } }
            s.createContext("/portada") { ex -> portada(ex, ctx) }
            s.createContext("/mando") { ex -> json(ex) { mando(ex, ctx) } }
            s.createContext("/") { ex -> json(ex) { throw Rechazo(404, "No existe") } }
            // varios a la vez: /estado (cada 2–3 s) no espera a que /letra encuentre una letra (hasta 9 s)
            s.executor = Executors.newFixedThreadPool(3) { Thread(it, "puente-elysium").apply { isDaemon = true } }
            s.start()
        }
    }

    // ---------------------------------------------------------------- respuestas

    /** Comprueba el Host, hace [hacer] y responde su JSON (o {"error"} con su código). */
    private fun json(ex: HttpExchange, hacer: () -> JSONObject) {
        val (codigo, j) = try {
            comprobarHost(ex)
            200 to hacer()
        } catch (r: Rechazo) {
            r.codigo to JSONObject().put("error", r.message)
        } catch (e: Throwable) {
            500 to JSONObject().put("error", e.message ?: "fallo")
        }
        enviar(ex, codigo, "application/json; charset=utf-8", j.toString().toByteArray())
    }

    private fun enviar(ex: HttpExchange, codigo: Int, tipo: String, cuerpo: ByteArray) {
        runCatching {
            ex.responseHeaders.add("Content-Type", tipo)
            ex.responseHeaders.add("Cache-Control", "no-store")
            ex.sendResponseHeaders(codigo, if (cuerpo.isEmpty()) -1 else cuerpo.size.toLong())
            if (cuerpo.isNotEmpty()) ex.responseBody.use { it.write(cuerpo) } else ex.close()
        }
    }

    private fun comprobarHost(ex: HttpExchange) {
        val host = ex.requestHeaders.getFirst("Host")?.trim()?.lowercase()
        if (host !in HOSTS) throw Rechazo(403, "Host no permitido")
    }

    private fun soloGet(ex: HttpExchange) {
        if (ex.requestMethod != "GET") throw Rechazo(405, "Solo GET")
    }

    // ---------------------------------------------------------------- /estado

    /** Lo que suena ahora (solo lee estados ya hechos: no espera a la ventana). */
    private fun estado(): JSONObject {
        val e = Mando.estado.value
        val c = e.cancion
        return JSONObject()
            // el id va como texto: son Long (los de internet, negativos) y en JavaScript se perderían cifras
            .put("cancion", c?.let { JSONObject().put("id", it.id.toString()).put("titulo", it.titulo).put("artista", it.artista) } ?: JSONObject.NULL)
            .put("sonando", c != null && e.sonando)
            .put("meGusta", c != null && c.id in Favoritas.datos.value)
            .put("version", com.nocheconfy.apolus.ui.VERSION_PC)
    }

    // ---------------------------------------------------------------- /portada

    private fun portada(ex: HttpExchange, ctx: Contexto) {
        try {
            comprobarHost(ex)
            soloGet(ex)
        } catch (r: Rechazo) {
            enviar(ex, r.codigo, "application/json; charset=utf-8", JSONObject().put("error", r.message).toString().toByteArray())
            return
        }
        val lado = Regex("(?:^|&)lado=(\\d+)").find(ex.requestURI.query.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
            ?.coerceIn(16, 1024) ?: 144
        val c = Mando.estado.value.cancion
        val jpg = c?.let { cancion ->
            ultimaPortada?.takeIf { it.first == cancion.id && it.second == lado }?.third
                ?: runCatching { jpegCuadrado(ctx, cancion, lado) }.getOrNull()?.also { ultimaPortada = Triple(cancion.id, lado, it) }
        }
        if (jpg == null) enviar(ex, 404, "application/json; charset=utf-8", JSONObject().put("error", "Sin portada").toString().toByteArray())
        else enviar(ex, 200, "image/jpeg", jpg)
    }

    /** La portada de [c] recortada al cuadrado del centro y escalada a [lado] × [lado], en JPEG. */
    private fun jpegCuadrado(ctx: Contexto, c: com.nocheconfy.apolus.datos.Cancion, lado: Int): ByteArray? {
        val bmp = runBlocking { withTimeoutOrNull(6000) { Portadas.cargar(ctx, c, if (lado <= 256) 256 else 640) } } ?: return null
        val img = Image.makeFromBitmap(bmp.asSkiaBitmap())
        val s = minOf(img.width, img.height).toFloat()
        val origen = Rect.makeXYWH((img.width - s) / 2f, (img.height - s) / 2f, s, s)
        val sup = Surface.makeRasterN32Premul(lado, lado)
        sup.canvas.clear(0xFF000000.toInt())
        sup.canvas.drawImageRect(img, origen, Rect.makeWH(lado.toFloat(), lado.toFloat()), SamplingMode.MITCHELL, null, true)
        return sup.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, 90)?.bytes
    }

    // ---------------------------------------------------------------- /mando

    private fun mando(ex: HttpExchange, ctx: Contexto): JSONObject {
        if (ex.requestMethod != "POST") throw Rechazo(403, "Solo POST")
        if (ex.requestHeaders.getFirst("X-Apolus-Mando")?.trim() != "1") throw Rechazo(403, "Falta X-Apolus-Mando")
        runCatching { ex.requestBody.use { it.readAllBytes() } }
        val accion = Regex("(?:^|&)accion=([a-z]+)").find(ex.requestURI.query.orEmpty())?.groupValues?.get(1)
        val antes = Mando.estado.value
        // lo mismo que hacen los botones de Apolus, en el hilo de la ventana (como las teclas de música de Windows)
        val cambia = runBlocking(Dispatchers.Main) {
            withTimeoutOrNull(8000) {
                when (accion) {
                    "alternar" -> { Mando.alternar(); true }
                    "siguiente" -> { Mando.siguiente(); true }
                    "anterior" -> { Mando.anterior(); true }
                    "megusta" -> {
                        val c = Mando.estado.value.cancion ?: throw Rechazo(409, "No suena ninguna canción")
                        Favoritas.alternar(c.id)
                        false
                    }
                    "girar" -> {
                        // igual que «Girar» en Inicio: con internet, tu música mezclada con canciones de fuera a tu gusto
                        if (Oraculo.conDeFuera) {
                            val cola = Oraculo.cola(ctx)
                            if (cola.isEmpty()) throw Rechazo(409, "No hay canciones para girar")
                            Mando.tocar(cola, 0, nombre = "Oráculo")
                        } else {
                            val tuyas = Biblioteca.canciones.value
                            if (tuyas.isEmpty()) throw Rechazo(409, "No hay canciones para girar")
                            Mando.tocar(tuyas, aleatorio = true, nombre = "Oráculo")
                        }
                        true
                    }
                    "mostrar" -> {
                        val m = alMostrar ?: throw Rechazo(503, "La ventana aún no está lista")
                        SwingUtilities.invokeLater { m() }
                        false
                    }
                    else -> throw Rechazo(400, "Acción desconocida: ${accion ?: "(ninguna)"}")
                }
            } ?: throw Rechazo(504, "Apolus no ha respondido a tiempo")
        }
        // lo que suena en otro aparato (Enlace) o una canción de internet cambian un poco después: se espera un poco
        if (cambia) runBlocking { withTimeoutOrNull(800) { Mando.estado.first { it != antes } } }
        return estado()
    }

    // ---------------------------------------------------------------- /letra

    private fun desfase(): JSONObject {
        val c = Mando.estado.value.cancion ?: return JSONObject().put("titulo", JSONObject.NULL)
        return JSONObject().put("titulo", c.titulo).put("desfase", Sincronias.de(c))
    }

    private fun letra(ctx: Contexto): JSONObject {
        val c = Mando.estado.value.cancion ?: return JSONObject().put("cancion", JSONObject.NULL)
        // la misma letra que enseña Apolus (de su memoria si ya la tiene); en el hilo de la ventana, como la interfaz
        val l = runBlocking(Dispatchers.Main) { withTimeoutOrNull(9000) { Letras.de(ctx, c) } }
        val r = JSONObject()
            .put("cancion", JSONObject().put("titulo", c.titulo).put("artista", c.artista).put("duracion", c.duracion))
            .put("desfase", Sincronias.de(c))
        if (l == null || l.lineas.isEmpty()) return r.put("letra", JSONObject.NULL)
        val lineas = JSONArray()
        for (linea in l.lineas) {
            val o = JSONObject().put("t", linea.t).put("texto", linea.texto)
            linea.palabras?.takeIf { it.isNotEmpty() }?.let { ps ->
                o.put("palabras", JSONArray().apply { for (p in ps) put(JSONObject().put("t", p.t).put("texto", p.texto)) })
            }
            lineas.put(o)
        }
        return r.put("letra", JSONObject().put("sincronizada", l.sincronizada).put("fuente", l.fuente).put("lineas", lineas))
    }
}
