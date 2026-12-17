// Qué canciones parecen hechas con inteligencia artificial. Tres pistas, de la más segura a la que menos:
//  1. YouTube: su etiqueta «Cómo se ha hecho → Creado con IA» (la pone quien sube la canción, o YouTube). Se mira una
//     vez por canción, al sonar, con una petición de ~1 KB (ver Red.mirarIa), y se apunta en ia.json;
//  2. su descripción de YouTube o su título: «Made with Suno», «AI-generated», «hecha con IA», «AI cover»…;
//  3. la lista abierta de artistas de IA de Spotify que mantiene la comunidad (CennoxX/spotify-ai-blocker, licencia
//     MIT, se renueva a diario): se baja cada 3 días a ia-artistas.csv. Va por nombres, y dos artistas pueden llamarse
//     igual (un DJ de verdad y uno de IA), así que no cuenta si la canción salió antes de 2023 (antes de Suno y Udio),
//     si el nombre es muy corto o si sale con alguien que no está en la lista.
// Y lo que digas tú: «No es IA» quita a ese artista para siempre (Op.noEsIa).
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

object Ia {
    enum class Motivo { YouTube, Descripcion, Lista }

    /** Por qué parece de IA: lo que dice YouTube, la frase de la descripción o el artista de la lista. */
    data class Veredicto(val motivo: Motivo, val texto: String)

    private const val LISTA = "https://raw.githubusercontent.com/CennoxX/spotify-ai-blocker/main/SpotifyAiArtists.csv"
    private const val CADA = 3 * 24 * 3600_000L
    private const val MAXIMO = 6000
    /** Antes de esto (Suno y Udio salieron en 2023–2024) casi no había canciones hechas con IA. */
    const val DESDE = 2023

    /** Lo que se sabe de un vídeo: su año, la frase de IA de su descripción, y si YouTube ya se ha mirado (y qué dice). */
    private class Info(val anio: Int, val clave: String?, val mirada: Boolean, val etiqueta: String?)

    private val videos = ConcurrentHashMap<String, Info>()
    private val mirando = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var artistas: Set<String> = emptySet()
    /** artistas tal como vienen en la canción → los de la lista que coinciden ("" si ninguno) */
    private val porArtista = ConcurrentHashMap<String, String>()
    @Volatile private var dir: File? = null
    private val escritor = Executors.newSingleThreadExecutor { r -> Thread(r, "apolus-ia").apply { isDaemon = true } }
    private val _cambios = MutableStateFlow(0)

    /** Sube cada vez que se sabe algo nuevo, para que las etiquetas se vuelvan a dibujar. */
    val cambios: StateFlow<Int> = _cambios.asStateFlow()

    /** Cuántos artistas tiene la lista (0: aún no se ha bajado). */
    val tamLista: Int get() = artistas.size

    fun cargar(ctx: Contexto) {
        synchronized(this) {
            if (dir != null) return
            dir = ctx.filesDir
        }
        val d = ctx.filesDir
        escritor.execute {
            runCatching { leerVideos(File(d, "ia.json")) }
            val csv = File(d, "ia-artistas.csv")
            runCatching { if (csv.exists()) leerLista(csv.readText()) }
            avisar()
            if (!csv.exists() || System.currentTimeMillis() - csv.lastModified() > CADA) {
                if (runCatching { bajarLista(csv) }.getOrDefault(false)) avisar()
            }
        }
    }

    // ------------------------------------------------------------ lo que dice YouTube

    /** Si hay que preguntar a YouTube por su etiqueta: una vez por canción, y no si salió antes de 2023. */
    fun hayQueMirar(video: String): Boolean {
        if (!Op.marcaIa.v) return false
        val i = videos[video]
        if (i?.mirada == true || (i != null && i.anio in 1 until DESDE)) return false
        return mirando.add(video)
    }

    /** Lo que ha dicho YouTube: su etiqueta de IA, "" si no tiene, null si no se ha podido saber (se volverá a mirar). */
    fun conEtiqueta(video: String, etiqueta: String?) {
        mirando.remove(video)
        if (etiqueta == null) return
        val antes = videos[video]
        videos[video] = Info(antes?.anio ?: 0, antes?.clave, true, etiqueta)
        guardar()
        if (etiqueta.isNotEmpty()) avisar()
    }

    /** Lee la descripción de YouTube de [video] (al sacar su audio): el año en que salió y si dice que es de IA. */
    fun deDescripcion(video: String, descripcion: String) {
        val anio = Regex("""Released on:\s*(\d{4})-""").find(descripcion)?.groupValues?.get(1)?.toIntOrNull() ?: 0
        val clave = fraseIa(descripcion)
        val antes = videos[video]
        if (antes != null && antes.anio == anio && antes.clave == clave) return
        videos[video] = Info(anio, clave, antes?.mirada ?: false, antes?.etiqueta)
        guardar()
        if (clave != null || (antes?.clave != null)) avisar()
    }

    // ------------------------------------------------------------ el veredicto

    /** Si [c] parece hecha con IA, y por qué; null si no (o si has dicho que su artista no es IA). */
    fun de(c: Cancion): Veredicto? {
        val blanca = permitidos()
        if (blanca.isNotEmpty() && partes(c.artista).any { normal(it) in blanca }) return null
        val info = c.red?.let { videos[it] }
        info?.etiqueta?.takeIf { it.isNotEmpty() }?.let { return Veredicto(Motivo.YouTube, it) }
        info?.clave?.let { return Veredicto(Motivo.Descripcion, it) }
        fraseTitulo(c.titulo)?.let { return Veredicto(Motivo.Descripcion, it) }
        if (info != null && info.anio in 1 until DESDE) return null
        val quien = porLista(c.artista)
        return if (quien.isEmpty()) null else Veredicto(Motivo.Lista, quien)
    }

    /** «No es IA»: apunta a los artistas de [c] para no volver a marcarlos. */
    fun noEs(c: Cancion) {
        val nuevos = partes(c.artista).map { normal(it) }.filter { it.isNotEmpty() }
        val todos = (permitidos() + nuevos).sorted()
        Op.noEsIa.poner(todos.joinToString("\n"))
        avisar()
    }

    /** Deja de nuevo que se marquen todos (lo que dijiste con «No es IA»). */
    fun olvidarPermitidos() {
        Op.noEsIa.poner("")
        avisar()
    }

    val cuantosPermitidos: Int get() = permitidos().size

    // ------------------------------------------------------------ por dentro

    private val MARCAS = Regex("\\p{Mn}+")
    private val RAROS = Regex("[^\\p{L}\\p{N}]+")
    /** cómo se separan los artistas de una canción (sin « y »: «Pepe y Vizio» es un dúo) */
    private val SEPARA = Regex("""\s*(?:,|&|;|/|\s+feat\.?\s+|\s+ft\.?\s+|\s+x\s+|\s+with\s+)\s*""", RegexOption.IGNORE_CASE)

    /** Como Biblioteca.normal, pero sin borrar las letras que no son latinas (chino, japonés, árabe…). */
    fun normal(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(MARCAS, "").replace(RAROS, " ").trim()

    /** Un nombre sirve para buscarlo en la lista si no es muy corto (los cortos los comparten muchos artistas). */
    private fun vale(n: String): Boolean = if (n.any { it.code >= 0x2E80 }) n.count { it != ' ' } >= 2 else n.length >= 5

    private fun partes(artista: String): List<String> = artista.split(SEPARA).map { it.trim() }.filter { it.isNotEmpty() }

    private fun porLista(artista: String): String {
        if (artistas.isEmpty() || artista.isBlank()) return ""
        porArtista[artista]?.let { return it }
        val lista = artistas
        val todo = normal(artista)
        val p = partes(artista)
        // vale si es uno de la lista, o si todos los que salen lo son (con alguien de verdad, no cuenta)
        val quien = when {
            vale(todo) && todo in lista -> artista.trim()
            p.size > 1 && p.all { normal(it).let { n -> vale(n) && n in lista } } -> p.joinToString(", ")
            else -> ""
        }
        if (porArtista.size > 20_000) porArtista.clear()
        porArtista[artista] = quien
        return quien
    }

    @Volatile private var blancaTexto = ""
    @Volatile private var blanca: Set<String> = emptySet()

    private fun permitidos(): Set<String> {
        val t = Op.noEsIa.v
        if (t != blancaTexto) {
            blanca = t.lines().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
            blancaTexto = t
        }
        return blanca
    }

    private val FRASES = listOf(
        Regex("""\b(?:made|created|generated|produced|composed|written)\s+(?:with|by|using)\s+(?:suno|udio|ai|a\.i\.|artificial intelligence)\b""", RegexOption.IGNORE_CASE),
        Regex("""\bai[- ](?:generated|made|created)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:hech[oa]s?|cread[oa]s?|generad[oa]s?|compuest[oa]s?|producid[oa]s?)\s+(?:con|por|mediante)\s+(?:la\s+)?(?:ia|i\.a\.|inteligencia artificial|suno|udio)\b""", RegexOption.IGNORE_CASE),
        Regex("""#(?:aimusic|aigenerated|aigeneratedmusic|aisong|aicover|sunoai|suno|udio|udiomusic|musicaia|musicaconia)\b""", RegexOption.IGNORE_CASE),
        Regex("""\b(?:suno\.ai|suno\.com|udio\.com|suno v\d|udio v\d)\b""", RegexOption.IGNORE_CASE),
    )

    private val TITULO = Regex("""\b(?:ai|ia)\s+(?:cover|version|versión)\b|\bcover\s+(?:ai|ia)\b|[(\[](?:ai|ia)[)\]]""", RegexOption.IGNORE_CASE)

    /** La frase de [texto] que dice que está hecha con IA (para enseñarla), o null. */
    internal fun fraseIa(texto: String): String? {
        if (texto.isBlank()) return null
        for (r in FRASES) r.find(texto)?.let { return it.value.trim().take(48) }
        return null
    }

    internal fun fraseTitulo(titulo: String): String? = TITULO.find(titulo)?.value?.trim()

    private fun avisar() { _cambios.value = _cambios.value + 1 }

    private fun leerLista(texto: String) {
        val s = HashSet<String>(32_768)
        texto.lineSequence().drop(1).forEach { l ->
            val crudo = l.substringBeforeLast(',', "").trim()
            val nombre = if (crudo.length >= 2 && crudo.startsWith('"') && crudo.endsWith('"')) crudo.substring(1, crudo.length - 1).replace("\"\"", "\"") else crudo
            val n = normal(nombre)
            if (vale(n)) s += n
        }
        if (s.size >= 500) {
            artistas = s
            porArtista.clear()
        }
    }

    /** Baja la lista de nuevo; si llega bien, la cambia por la que había. */
    private fun bajarLista(destino: File): Boolean {
        val c = URL(LISTA).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 30_000
        c.setRequestProperty("User-Agent", "Apolus")
        try {
            if (c.responseCode != 200) return false
            val texto = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            if (!texto.startsWith("artist,") || texto.length < 10_000) return false
            leerLista(texto)
            val tmp = File(destino.parentFile, destino.name + ".tmp")
            tmp.writeText(texto)
            reemplazar(tmp, destino)
            return true
        } finally {
            c.disconnect()
        }
    }

    private fun leerVideos(f: File) {
        if (!f.exists()) return
        val j = JSONObject(f.readText())
        for (k in j.keys()) {
            val o = j.optJSONObject(k) ?: continue
            videos[k] = Info(o.optInt("y"), o.optString("k").ifBlank { null }, o.optBoolean("m"), if (o.has("e")) o.optString("e") else null)
        }
    }

    @Volatile private var pendiente = false

    /** Escribe ia.json por detrás (y no más de una vez seguida). */
    private fun guardar() {
        val d = dir ?: return
        if (pendiente) return
        pendiente = true
        escritor.execute {
            pendiente = false
            runCatching {
                if (videos.size > MAXIMO) {
                    // primero se olvidan las que no dicen nada
                    val sobran = videos.size - MAXIMO
                    videos.entries.filter { it.value.clave == null && it.value.etiqueta.isNullOrEmpty() }.take(sobran).forEach { videos.remove(it.key) }
                }
                val j = JSONObject()
                for ((v, i) in videos) {
                    val o = JSONObject()
                    if (i.anio > 0) o.put("y", i.anio)
                    if (i.clave != null) o.put("k", i.clave)
                    if (i.mirada) o.put("m", true)
                    if (i.etiqueta != null) o.put("e", i.etiqueta)
                    j.put(v, o)
                }
                val tmp = File(d, "ia.json.tmp")
                tmp.writeText(j.toString())
                reemplazar(tmp, File(d, "ia.json"))
            }
        }
    }
}
