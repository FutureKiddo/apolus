// «Reproducción automática»: cuando se acaba lo que pusiste (un álbum, una lista, «Populares» de un artista…), Apolus
// no se para, sigue con canciones parecidas, como Spotify. Con internet, la mezcla de YouTube Music de las últimas que
// han sonado (tu versión, si la tienes guardada o en tu música), ordenada por lo que pega con lo que sonaba y contigo
// (ver Gustos): de una lista de Milo J sigue Trueno o Paulo Londra, no lo primero que meta la radio. Sin internet (o si
// falla), más de esos artistas y de lo que más escuchas. Los mandos (PC y móvil) las añaden a la cola cuando empieza la última, para que entren con el
// fundido como cualquier otra.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

object Continuar {
    /** Cuántas se añaden cada vez (al acabarse otra vez, se añaden más). */
    const val CUANTAS = 20

    /** Si toca seguir: el ajuste está puesto, no se repite nada y la que suena es la última de la cola. */
    fun toca(repetirNada: Boolean, esLaUltima: Boolean) = Op.seguirSonando.v && repetirNada && esLaUltima

    /**
     * Canciones para seguir después de [cola] (lo que ha sonado y suena; las últimas, las que más cuentan), sin repetir
     * ninguna de ella. Puede tardar (pide a YouTube Music): llamar fuera del hilo principal o en una corrutina.
     */
    suspend fun parecidas(cola: List<Cancion>, cuantas: Int = CUANTAS): List<Cancion> = withContext(Dispatchers.IO) {
        val fuera = HashSet<String>()
        // también por el título solo: la mezcla de YouTube trae a veces la misma en otra versión («Bailando - Reggaeton
        // Latino» de un canal de recopilaciones, además de la de Enrique Iglesias)
        val titulos = HashSet<String>()
        for (c in cola) { fuera += clave(c); titulos += titulo(c) }
        // los artistas de lo que estaba sonando: lo que siga tiene que ser de su escena (o de la tuya)
        val contexto = cola.takeLast(15).asReversed().map { it.artistaPrincipal }.filter { it.isNotBlank() }.distinctBy { Biblioteca.normal(it) }
        // tu versión de una de internet (la de tu música o la que ya guardaste), si la tienes
        val tuyas by lazy {
            (Biblioteca.canciones.value + EnRed.guardadas.value).associateBy { clave(it) }
        }
        val candidatas = LinkedHashMap<String, Pair<Cancion, Double>>()
        fun sumar(c: Cancion, p: Double) {
            val k = clave(c)
            if (k in fuera || RARO.containsMatchIn(c.artista) || PISTA.containsMatchIn(c.titulo)) return
            val antes = candidatas[k]
            candidatas[k] = (antes?.first ?: (tuyas[k] ?: c)) to ((antes?.second ?: 0.0) + p)
        }
        suspend fun radio(video: String, peso: Double) {
            runCatching { Red.mezcla(video) }.getOrNull()?.forEachIndexed { i, c -> sumar(c, peso / (1 + i / 15.0)) }
        }
        if (Red.disponible) {
            // los vecinos de lo que suena (si no se saben, se piden: una vez al mes por artista)
            runCatching { Gustos.completarVecinos(cuantos = 0, tambien = contexto.take(3)) }
            for ((k, s) in cola.asReversed().take(3).withIndex()) {
                val video = s.red ?: runCatching { Red.cancionPara(s.titulo, s.artista)?.red }.getOrNull() ?: continue
                radio(video, listOf(1.0, 0.8, 0.65)[k])
            }
            Gustos.aprender(candidatas.values.map { it.first })
            // su escena, siempre (la radio sola mete de todo): lo más conocido de los vecinos de lo que suena que más
            // te gustan (de Milo J: Trueno, Paulo Londra, Nicki Nicole…) y la radio del primero
            val vecinos = contexto.take(2).flatMap { Gustos.vecinosDe(it).take(8) }
                .filter { (n, _) -> contexto.none { c -> Biblioteca.normal(c) == Biblioteca.normal(n) } }
                .groupBy { Biblioteca.normal(it.first) }.map { (_, l) -> l.maxBy { it.second } }
                .sortedByDescending { (n, f) -> f * (0.4 + Gustos.afinidad(n)) }.take(3)
            for ((i, par) in vecinos.withIndex()) {
                val (v, f) = par
                val suyas = runCatching { Red.buscar(v, TipoRed.Canciones).canciones }.getOrDefault(emptyList())
                    .filter { Biblioteca.normal(it.artista).contains(Biblioteca.normal(v)) }.take(3)
                suyas.forEachIndexed { j, c -> sumar(c, 0.55 * f / (1 + j)) }
                if (i == 0) suyas.firstOrNull()?.red?.let { radio(it, 0.6 * f) }
            }
        }
        // lo que ya escuchas de esa escena (tus canciones de esos artistas y de sus vecinos), también
        Escuchas.olimpo(cuantas = 200).filter { Gustos.escena(it.artista, contexto) >= 0.5 }.shuffled().take(10)
            .forEach { sumar(it, 0.35 * Gustos.escena(it.artista, contexto)) }
        // lo que más pega primero: de la escena de lo que sonaba (lo que te gusta a ti cuenta, pero menos: de Milo J
        // no se salta a tu jazz); lo que no tiene que ver, los vídeos sin duración, fuera (si hay bastante)
        val notas = candidatas.values.map { (c, p) ->
            val af = max(Gustos.escena(c.artista, contexto), 0.6 * Gustos.afinidad(c.artista))
            Triple(c, p * (0.3 + 1.4 * af), af)
        }.sortedByDescending { it.second }
        val afines = notas.filter { it.third >= 0.15 && it.first.duracion > 0 }
        val usar = if (afines.size >= cuantas) afines else notas.filter { it.third >= 0.05 }.ifEmpty { notas }
        val r = LinkedHashMap<String, Cancion>()
        val porQuien = HashMap<String, Int>()
        // del artista de lo que sonaba, alguna más (4); de los demás, 3
        val elDeAntes = contexto.firstOrNull()?.let { Biblioteca.normal(it) }
        fun cabe(c: Cancion): Boolean {
            val a = Biblioteca.normal(c.artistaPrincipal)
            return (porQuien[a] ?: 0) < if (a == elDeAntes) 4 else 3
        }
        for ((c, _, _) in usar) {
            if (r.size >= cuantas) break
            if (!cabe(c)) continue
            if (!titulos.add(titulo(c))) continue
            porQuien.merge(Biblioteca.normal(c.artistaPrincipal), 1, Int::plus)
            r[clave(c)] = c
        }
        if (r.size < cuantas) for (c in deTuMusica(cola)) {
            if (r.size >= cuantas) break
            val k = clave(c)
            if (k in fuera || k in r || RARO.containsMatchIn(c.artista) || !cabe(c) || !titulos.add(titulo(c))) continue
            porQuien.merge(Biblioteca.normal(c.artistaPrincipal), 1, Int::plus)
            r[k] = c
        }
        // un poco revueltas (lo mejor no siempre delante) y sin dos del mismo artista seguidas
        val l = espaciar(r.values.toList().chunked(4).flatMap { it.shuffled() })
        EnRed.recordar(l.filter { it.red != null })
        l
    }

    /** Que no vayan dos seguidas del mismo artista (si hay otra cerca para poner en medio). */
    private fun espaciar(l: List<Cancion>): List<Cancion> {
        val quedan = l.toMutableList()
        val r = ArrayList<Cancion>(l.size)
        while (quedan.isNotEmpty()) {
            val antes = r.lastOrNull()?.let { Biblioteca.normal(it.artistaPrincipal) }
            val i = if (antes == null) 0 else (0 until minOf(6, quedan.size)).firstOrNull { Biblioteca.normal(quedan[it].artistaPrincipal) != antes } ?: 0
            r += quedan.removeAt(i)
        }
        return r
    }

    private fun clave(c: Cancion) = Biblioteca.mismaCancion(c.titulo, c.artista)

    /** El título sin lo de detrás («Bailando ft. …», «Bailando - Reggaeton Latino», «Bailando (Remix)», «EoO | DeBÍ
     *  TiRAR MáS FOToS» → bailando, eoo). */
    private fun titulo(c: Cancion) =
        Biblioteca.normal(c.titulo.split(" - ", " – ", " | ", "(", "[", " ft.", " feat.", " Ft.", " Feat.").first().ifBlank { c.titulo })

    /** Un vídeo con el título y el artista cruzados (de artista, «21. El Perdón»). */
    private val RARO = Regex("""^\d+\.\s""")

    /** Una pista subida a mano, con su número delante («01 Ohana - Ni Cielo Ni Infierno»). */
    private val PISTA = Regex("""^\d{1,2}\s*[-.]?\s+\S.*\s[-–]\s""")

    /** Sin internet: primero más de los artistas que sonaban, luego de lo que más escuchas y luego de toda tu música. */
    private fun deTuMusica(cola: List<Cancion>): List<Cancion> {
        val todas = (Biblioteca.canciones.value + EnRed.guardadas.value).distinctBy { it.id }
        val artistas = cola.takeLast(10).map { Biblioteca.normal(it.artistaPrincipal) }.toSet()
        val suyas = todas.filter { Biblioteca.normal(it.artistaPrincipal) in artistas }.shuffled().take(8)
        val masEscuchadas = Escuchas.olimpo(cuantas = 80).shuffled().take(8)
        val resto = todas.shuffled().take(40)
        // mezcladas de dos en dos, para que no suenen ocho del mismo artista seguidas
        val r = mutableListOf<Cancion>()
        val a = suyas.iterator()
        val b = masEscuchadas.iterator()
        while (a.hasNext() || b.hasNext()) {
            if (a.hasNext()) r += a.next()
            if (b.hasNext()) r += b.next()
        }
        return r + resto
    }
}
