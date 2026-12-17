// Las letras: primero LyricsPlus (la fuente palabra a palabra que usa Mochy: Apple Music, Deezer, QQ…), si no LRCLIB
// (línea a línea). Gratis y sin cuenta. Cada canción se pide una vez y se guarda en el móvil (también el «no hay»,
// que se vuelve a probar a los 3 días).
package com.nocheconfy.apolus.letras
import com.nocheconfy.apolus.plataforma.conWifi

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Sincronias
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

data class Palabra(val t: Long, val texto: String)

/**
 * Una línea y cuándo empieza (ms). Sin texto: una pausa (un solo, una intro). [voz]: quién la canta, si se sabe
 * (v1, v2… o v1000, las dos); [coro]: lo que se canta de fondo en esa línea (se enseña debajo, en pequeño).
 */
data class Linea(val t: Long, val texto: String, val palabras: List<Palabra>? = null, val voz: String? = null,
                 val coro: List<Palabra>? = null) {
    val pausa: Boolean get() = texto.isBlank()
}

/** [duracion]: lo que dura la versión de la canción para la que se hizo la letra (0 si no se sabe). */
data class Letra(val lineas: List<Linea>, val sincronizada: Boolean, val fuente: String, val duracion: Long = 0) {
    val porPalabras: Boolean get() = lineas.any { it.palabras != null }

    /** Un dueto: cada voz va a un lado (como en Mochy); las dos a la vez, al centro. */
    val dueto: Boolean get() = lineas.mapNotNull { it.voz }.filter { it != "v1000" }.distinct().size >= 2

    /** La línea que suena en [ms] (-1 antes de la primera). */
    fun indice(ms: Long): Int {
        if (!sincronizada) return -1
        var lo = 0
        var hi = lineas.size - 1
        var r = -1
        while (lo <= hi) {
            val m = (lo + hi) / 2
            if (lineas[m].t <= ms) { r = m; lo = m + 1 } else hi = m - 1
        }
        return r
    }
}

object Letras {
    private const val AGENTE = "Apolus/0.1 (app de musica personal)"
    private val SERVIDORES = listOf("https://lyricsplus.binimum.org", "https://lyricsplus.prjktla.my.id")
    private val CORCHETES = Regex("\\s*[(\\[][^)\\]]*[)\\]]")
    /** «Canción - Live from…»: lo que va detrás de un guion al final del título. */
    private val GUION = Regex("\\s[-–—]\\s.+$")
    private val VARIANTE = Regex("\\b(mix(ed)?|remix|live|en vivo|ac[uú]stic[oa]?|acoustic|sped|slowed|karaoke|instrumental)\\b", RegexOption.IGNORE_CASE)
    private val memoria = HashMap<Long, Letra?>()

    private class Hallada(val lrc: String, val texto: String, val fuente: String, val dura: Long)

    suspend fun de(ctx: Contexto, c: Cancion): Letra? {
        if (memoria.containsKey(c.id)) return memoria[c.id]
        val r = withContext(Dispatchers.IO) { buscar(ctx, c) }
        // sin red permitida, no se apunta el «no hay»: se vuelve a probar cuando la haya
        if (r != null || redPermitida(ctx)) memoria[c.id] = r
        return r
    }

    /** Ajustes › Comportamiento: buscar letras por internet, y solo con Wi-Fi. */
    private fun redPermitida(ctx: Contexto): Boolean {
        if (!com.nocheconfy.apolus.datos.Op.letrasInternet.v) return false
        if (!com.nocheconfy.apolus.datos.Op.letrasSoloWifi.v) return true
        return conWifi(ctx)
    }

    /** Borra la letra recordada en memoria (al borrar las guardadas). */
    fun olvidar() = memoria.clear()

    private fun buscar(ctx: Contexto, c: Cancion): Letra? {
        val titulo = CORCHETES.replace(c.titulo, "").trim().ifBlank { c.titulo }
        val artista = c.artistaPrincipal
        // un directo, un remix, un acústico… tienen su propia letra: el Tiny Desk de una canción no se canta igual que
        // el disco, y antes compartían la guardada (la primera que sonaba se quedaba la letra para las dos)
        val variante = variante(c.titulo)
        val clave = "v3|" + Biblioteca.normal(artista) + "|" + Biblioteca.normal(titulo) + (if (variante.isNotEmpty()) "|$variante" else "")
        val carpeta = File(ctx.filesDir, "letras").apply { mkdirs() }
        val f = File(carpeta, sha(clave) + ".json")
        // la guardada si es de otra versión de la canción: se busca otra vez, y si no hay nada mejor se sigue usando
        var otraVersion: JSONObject? = null
        if (f.exists()) {
            try {
                val j = JSONObject(f.readText())
                if (j.optBoolean("no")) {
                    if (System.currentTimeMillis() - j.optLong("cuando") < 3L * 24 * 3600 * 1000) return null
                } else if (!deOtraVersion(j, c)) return construir(j.optString("lrc"), j.optString("texto"), j.optString("fuente"), j.optLong("dura"))
                else otraVersion = j
            } catch (e: Exception) {
            }
        }
        val vieja = otraVersion?.let { construir(it.optString("lrc"), it.optString("texto"), it.optString("fuente"), it.optLong("dura")) }
        if (!redPermitida(ctx)) return vieja
        var fallo = false
        val plus = try { lyricsPlus(titulo, artista, c) } catch (e: Exception) { fallo = true; null }
        // QQ Music (dentro de LyricsPlus) trae a veces otra versión y cabeceras con créditos; y si la letra es de una
        // versión que dura distinto (un videoclip con intro…), se mira si LRCLIB tiene una hecha para la tuya
        val debil = plus != null && plus.fuente.startsWith("QQ")
        val desfasada = plus != null && plus.dura > 0 && c.duracion > 0 && kotlin.math.abs(plus.dura - c.duracion) > 8000
        var h: Hallada? = if (plus != null && !debil && !desfasada) plus else null
        if (h == null) {
            val lib = try { lrclib(titulo, artista, c.duracion, variante.isNotEmpty()) } catch (e: Exception) { fallo = true; null }
            h = when {
                plus == null -> lib
                lib == null || lib.lrc.isBlank() -> plus
                debil -> lib
                else -> {
                    val mismaDuracion = lib.dura > 0 && kotlin.math.abs(lib.dura - c.duracion) < 3000
                    val primeraLib = leerLrc(lib.lrc).firstOrNull { !it.pausa }?.t ?: 0
                    val primeraPlus = leerLrc(plus.lrc).firstOrNull { !it.pausa }?.t ?: 0
                    if (mismaDuracion && kotlin.math.abs(primeraLib - primeraPlus) > 1500) lib else plus
                }
            }
        }
        if (h == null || (h.lrc.isBlank() && h.texto.isBlank())) {
            if (otraVersion != null) {
                // no hay otra: se queda la que había, apuntando que ya se miró para esta versión
                if (!fallo) f.writeText(otraVersion.put("para", c.duracion).toString())
                return vieja
            }
            if (!fallo) f.writeText(JSONObject().put("no", true).put("cuando", System.currentTimeMillis()).toString())
            return null
        }
        f.writeText(JSONObject().put("lrc", h.lrc).put("texto", h.texto).put("fuente", h.fuente).put("dura", h.dura).put("para", c.duracion).toString())
        // el ajuste de sincronía que tuviera era para la letra de antes
        if (otraVersion != null && otraVersion.optString("lrc") != h.lrc) Sincronias.poner(c, 0)
        return construir(h.lrc, h.texto, h.fuente, h.dura)
    }

    /** Lo que distingue una versión por su título (directo, remix, acústico…), normalizado; "" si es la de siempre. */
    private fun variante(titulo: String): String =
        (CORCHETES.findAll(titulo).map { it.value } + listOfNotNull(GUION.find(titulo)?.value))
            .filter { VARIANTE.containsMatchIn(it) }
            .joinToString(" ") { Biblioteca.normal(it) }

    /**
     * Si la letra guardada [j] es de otra versión de [c]: solo en las de internet, que son la versión oficial (un archivo
     * tuyo puede ser el videoclip con intro, y para eso está el ajuste automático). Dura claramente distinto y no se
     * buscó ya para esta duración.
     */
    private fun deOtraVersion(j: JSONObject, c: Cancion): Boolean {
        if (c.red == null || c.duracion <= 0) return false
        val dura = j.optLong("dura")
        if (dura <= 0 || kotlin.math.abs(dura - c.duracion) <= 4000) return false
        val para = j.optLong("para", -1)
        return para < 0 || kotlin.math.abs(para - c.duracion) > 3000
    }

    private fun construir(lrcCruda: String, textoCrudo: String, fuente: String, dura: Long): Letra? {
        val lrc = sinTraduccion(lrcCruda)
        val texto = sinTraduccion(textoCrudo)
        if (lrc.isNotBlank()) {
            val ls = leerLrc(lrc)
            if (ls.isNotEmpty()) return Letra(ls, true, fuente, dura)
        }
        if (texto.isNotBlank()) {
            val ls = texto.lines().map { Linea(0, it.trim()) }
            return Letra(ls.filterIndexed { i, l -> !(l.pausa && (i == 0 || ls[i - 1].pausa)) }, false, fuente, dura)
        }
        return null
    }

    /**
     * Algunas letras de LRCLIB traen la traducción pegada a cada línea con «^» («Si te quieres divertir^If you want to
     * have fun»): se queda solo lo que se canta. Una «^» suelta no cuenta (con dos líneas así, ya es una traducción).
     */
    internal fun sinTraduccion(s: String): String {
        if (s.isBlank() || s.lineSequence().count { '^' in it } < 2) return s
        return s.lines().joinToString("\n") { l -> l.indexOf('^').let { i -> if (i >= 0) l.substring(0, i).trimEnd() else l } }
    }

    // ------------------------------------------------------------------ LyricsPlus

    /** (LRC con tiempo por palabra, fuente) o null si no la tiene. */
    private fun lyricsPlus(titulo: String, artista: String, c: Cancion): Hallada? {
        val q = "title=${enc(titulo)}&artist=${enc(artista)}"
        var errores = 0
        for (s in SERVIDORES) {
            val (codigo, cuerpo) = try { pedir("$s/v2/lyrics/get?$q") } catch (e: Exception) { errores++; continue }
            if (codigo == 404) continue
            if (codigo != 200) { errores++; continue }
            val r = JSONObject(cuerpo)
            val lineas = r.optJSONArray("lyrics") ?: continue
            if (lineas.length() == 0) continue
            val meta = r.optJSONObject("metadata")
            val elegida = r.optJSONObject("processingTime")?.optJSONObject("selectedSongMetadata")
            val tituloEncontrado = elegida?.optString("title").orEmpty().ifBlank { meta?.optString("title").orEmpty() }
            val artistaEncontrado = elegida?.optString("artist").orEmpty().ifBlank { meta?.optString("artist").orEmpty() }
            if (!mismoTitulo(tituloEncontrado, titulo)) continue
            if (VARIANTE.containsMatchIn(tituloEncontrado) && !VARIANTE.containsMatchIn(c.titulo)) continue
            if (artistaEncontrado.isNotBlank() && !mismoArtista(artistaEncontrado, c.artista)) continue
            val dura = (((elegida?.optDouble("duration") ?: Double.NaN).takeIf { !it.isNaN() } ?: 0.0) * 1000).toLong()
            var fuente = meta?.optString("source").orEmpty()
            if (fuente.equals("Apple", true)) fuente = "Apple Music"
            return Hallada(aLrc(lineas, titulo, c.artista), "", (if (fuente.isNotBlank() && !fuente.contains('.')) "$fuente · " else "") + "LyricsPlus", dura)
        }
        if (errores == SERVIDORES.size) throw RuntimeException("LyricsPlus sin respuesta")
        return null
    }

    /** Las líneas de LyricsPlus como LRC mejorado: las sílabas se juntan en palabras con su tiempo. */
    private fun aLrc(lineas: JSONArray, titulo: String, artista: String): String {
        val sb = StringBuilder()
        var finAnterior = -1L
        for (i in 0 until lineas.length()) {
            val l = lineas.optJSONObject(i) ?: continue
            val t = l.optLong("time", -1)
            if (t < 0) continue
            if (esCabecera(l.optString("text"), i, titulo, artista)) continue
            val dura = l.optLong("duration")
            if (finAnterior > 0 && t - finAnterior >= 5000) sb.append(marca(finAnterior, '[', ']')).append('\n')
            finAnterior = if (dura > 0) t + dura else -1
            sb.append(marca(t, '[', ']'))
            l.optJSONObject("element")?.optString("singer")?.takeIf { it.isNotBlank() }?.let { sb.append('{').append(it).append('}') }
            val sil = l.optJSONArray("syllabus")
            val principal = mutableListOf<Pair<Long, String>>()
            val fondo = mutableListOf<Pair<Long, String>>()
            if (sil != null) for (k in 0 until sil.length()) {
                val so = sil.optJSONObject(k) ?: continue
                val st = so.optLong("time", -1)
                val tx = so.optString("text")
                if (st >= 0 && tx.isNotEmpty()) (if (so.optBoolean("isBackground")) fondo else principal) += st to tx
            }
            if (principal.isEmpty() && fondo.isEmpty()) {
                sb.append(l.optString("text").trim()).append('\n')
                continue
            }
            if (principal.isEmpty()) { principal += fondo; fondo.clear() }
            escribirPalabras(sb, principal)
            if (fondo.isNotEmpty()) {
                // el coro, sin los paréntesis de alrededor
                val limpio = fondo.mapIndexed { i, (st, tx) ->
                    var x = tx
                    if (i == 0) x = x.trimStart().removePrefix("(")
                    if (i == fondo.lastIndex) x = x.trimEnd().removeSuffix(")")
                    st to x
                }.filter { it.second.isNotBlank() }
                if (limpio.isNotEmpty()) { sb.append(" {coro}"); escribirPalabras(sb, limpio) }
            }
            sb.append('\n')
        }
        if (finAnterior > 0) sb.append(marca(finAnterior, '[', ']')).append('\n')
        return sb.toString()
    }

    /** Las sílabas juntadas en palabras, cada una con su tiempo: «<00:12.300>palabra». */
    private fun escribirPalabras(sb: StringBuilder, silabas: List<Pair<Long, String>>) {
        val conEspacios = silabas.dropLast(1).any { it.second.last().isWhitespace() }
        var palabra = ""
        for ((st, tx) in silabas) {
            if (palabra.isEmpty()) sb.append(marca(st, '<', '>'))
            palabra += tx
            if (!conEspacios || palabra.last().isWhitespace()) {
                sb.append(palabra.trim()).append(' ')
                palabra = ""
            }
        }
        if (palabra.isNotBlank()) sb.append(palabra.trim())
    }

    // ------------------------------------------------------------------ LRCLIB

    /** [variante]: la canción es un directo, un remix… (se prefieren las letras de esa versión; si no, se descartan). */
    private fun lrclib(titulo: String, artista: String, duracion: Long, variante: Boolean = false): Hallada? {
        val (codigo, cuerpo) = pedir("https://lrclib.net/api/search?track_name=${enc(titulo)}&artist_name=${enc(artista)}")
        if (codigo != 200) return null
        val lista = JSONArray(cuerpo)
        var mejor: JSONObject? = null
        var nota = Double.NEGATIVE_INFINITY
        for (i in 0 until lista.length()) {
            val o = lista.getJSONObject(i)
            val nombre = o.optString("trackName")
            if (!mismoTitulo(nombre, titulo)) continue
            // «Luciérnagas - Live from NPR's Tiny Desk» no es la letra de «Luciérnagas»
            val esVariante = VARIANTE.containsMatchIn(nombre)
            if (esVariante && !variante) continue
            val sync = o.optString("syncedLyrics").takeIf { it != "null" }.orEmpty()
            val plano = o.optString("plainLyrics").takeIf { it != "null" }.orEmpty()
            if (sync.isBlank() && plano.isBlank()) continue
            var n = if (sync.isNotBlank()) 4.0 else 0.0
            // con la traducción pegada (se le quita, pero mejor una limpia si la hay)
            if ((sync.ifBlank { plano }).lineSequence().count { '^' in it } >= 2) n -= 0.5
            if (variante && (esVariante || VARIANTE.containsMatchIn(o.optString("albumName")))) n += 2.0
            val d = o.optDouble("duration", 0.0)
            if (d > 0 && duracion > 0) {
                val dif = kotlin.math.abs(d - duracion / 1000.0)
                n += if (dif < 3) 3.0 else if (dif < 8) 1.5 else if (dif < 25) 0.5 else -1.0
            }
            if (n > nota) { nota = n; mejor = o }
        }
        val m = mejor ?: return null
        return Hallada(m.optString("syncedLyrics").takeIf { it != "null" }.orEmpty(),
            m.optString("plainLyrics").takeIf { it != "null" }.orEmpty(), "LRCLIB", (m.optDouble("duration", 0.0) * 1000).toLong())
    }

    // ------------------------------------------------------------------ LRC

    private val SELLO = Regex("\\[(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)]")
    private val SELLO_PALABRA = Regex("<(\\d{1,3}):(\\d{1,2}(?:[.:]\\d{1,3})?)>")

    fun leerLrc(lrc: String): List<Linea> {
        val r = mutableListOf<Linea>()
        for (cruda in lrc.lines()) {
            val linea = cruda.trim()
            val sellos = SELLO.findAll(linea).toList()
            if (sellos.isEmpty()) continue
            var resto = SELLO.replace(linea, "")
            var voz: String? = null
            VOZ.find(resto)?.let { v -> voz = v.groupValues[1]; resto = resto.substring(v.range.last + 1) }
            val trozos = resto.split("{coro}")
            val principal = trozos[0]
            val texto = SELLO_PALABRA.replace(principal, "").replace(Regex("\\s{2,}"), " ").trim()
            val palabras = palabrasDe(principal)
            val coro = trozos.getOrNull(1)?.let { palabrasDe(it) }
            for (s in sellos) r += Linea(ms(s.groupValues[1], s.groupValues[2]), texto,
                if (sellos.size == 1) palabras else null, voz, if (sellos.size == 1) coro else null)
        }
        r.sortBy { it.t }
        return r.filterIndexed { i, l -> !(l.pausa && i > 0 && r[i - 1].pausa) }
    }

    private val VOZ = Regex("^\\s*\\{(v\\d+)\\}")

    private fun palabrasDe(trozo: String): List<Palabra>? {
        val marcas = SELLO_PALABRA.findAll(trozo).toList()
        if (marcas.isEmpty()) return null
        return marcas.mapIndexedNotNull { i, m ->
            val fin = if (i + 1 < marcas.size) marcas[i + 1].range.first else trozo.length
            val w = trozo.substring(m.range.last + 1, fin).trim()
            if (w.isEmpty()) null else Palabra(ms(m.groupValues[1], m.groupValues[2]), w)
        }.takeIf { it.isNotEmpty() }
    }

    private fun ms(min: String, seg: String): Long = (min.toLong() * 60_000 + seg.replace(':', '.').toDouble() * 1000).toLong()

    private fun marca(ms: Long, a: Char, b: Char) = "%c%02d:%02d.%03d%c".format(a, ms / 60000, ms / 1000 % 60, ms % 1000, b)

    // ------------------------------------------------------------------ ayudas

    private val CREDITO = Regex("""^\s*(词|曲|作词|作曲|编曲|制作人?|混音|和声|监制|Lyrics( by)?|Lyricist|Written by|Composed by|Composer|Produced by|Producer|Arranged by)\s*[:：]""", RegexOption.IGNORE_CASE)

    /** Las líneas que no son letra: créditos («作词：…», «Written by: …») o, al principio, «Título - Artista». */
    private fun esCabecera(texto: String, i: Int, titulo: String, artista: String): Boolean {
        if (CREDITO.containsMatchIn(texto)) return true
        if (i > 3) return false
        val n = Biblioteca.normal(texto)
        val tit = Biblioteca.normal(titulo)
        val art = Biblioteca.normal(Biblioteca.principal(artista))
        return tit.length >= 3 && n.contains(tit) && (texto.contains(" - ") || (art.length >= 3 && n.contains(art)))
    }

    private fun mismoTitulo(encontrado: String, buscado: String): Boolean {
        val a = Biblioteca.normal(CORCHETES.replace(encontrado, "")).replace(" ", "")
        val b = Biblioteca.normal(buscado).replace(" ", "")
        return a.isNotEmpty() && b.isNotEmpty() && (a == b || (minOf(a.length, b.length) >= 5 && (a.startsWith(b) || b.startsWith(a))))
    }

    private fun mismoArtista(encontrado: String, artista: String): Boolean {
        val a = Biblioteca.normal(encontrado)
        val partes = artista.split(",", "&", " feat.", " ft.", " x ").map { Biblioteca.normal(it) }.filter { it.length >= 3 }
        return partes.any { a.contains(it) } || partes.isEmpty()
    }

    private fun pedir(url: String): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 8000
        c.readTimeout = 10000
        c.setRequestProperty("User-Agent", AGENTE)
        return try {
            val codigo = c.responseCode
            val cuerpo = (if (codigo >= 400) c.errorStream else c.inputStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            codigo to cuerpo
        } finally {
            c.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun sha(s: String) = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(20)
}
