// Elysium (la isla, la ventana pequeña de la letra…) le pide aquí a Apolus la letra que suena, con la sincronía de
// Apolus (lo que ajustaste a mano y lo que encuentra solo al escuchar el vídeo): así enseña la misma línea que Apolus,
// sin buscarla por su cuenta ni adivinar el desfase. Solo escucha en 127.0.0.1 (nada de fuera del PC).
//   GET /letra            → la canción, el desfase y la letra (líneas y palabras, en ms de la letra)
//   GET /letra?desfase    → solo el título y el desfase (Elysium lo pregunta cada pocos segundos mientras suena)
// La línea que empieza en t (ms de la letra) suena en t + desfase (ms de la canción), como en Apolus.
package com.nocheconfy.apolus.pc

import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Contexto
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.Executors

object PuenteElysium {
    const val PUERTO = 47763

    fun iniciar(ctx: Contexto) {
        runCatching {
            val s = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), PUERTO), 8)
            s.createContext("/letra") { ex -> responder(ex) { if (ex.requestURI.query?.contains("desfase") == true) desfase() else letra(ctx) } }
            s.executor = Executors.newSingleThreadExecutor { Thread(it, "puente-elysium").apply { isDaemon = true } }
            s.start()
        }
    }

    private fun responder(ex: HttpExchange, hacer: () -> JSONObject) {
        val cuerpo = runCatching(hacer).getOrElse { JSONObject().put("error", it.message ?: "fallo") }.toString().toByteArray()
        ex.responseHeaders.add("Content-Type", "application/json; charset=utf-8")
        ex.sendResponseHeaders(200, cuerpo.size.toLong())
        ex.responseBody.use { it.write(cuerpo) }
    }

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
