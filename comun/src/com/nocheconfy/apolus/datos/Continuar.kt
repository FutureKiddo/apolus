// «Reproducción automática»: cuando se acaba lo que pusiste (un álbum, una lista, «Populares» de un artista…), Apolus
// no se para, sigue con canciones parecidas, como Spotify. Con internet, la mezcla de YouTube Music de las últimas que
// han sonado (tu versión, si la tienes guardada o en tu música); sin internet (o si falla), más de esos artistas y de
// lo que más escuchas. Los mandos (PC y móvil) las añaden a la cola cuando empieza la última, para que entren con el
// fundido como cualquier otra.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.red.Red
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
        val r = LinkedHashMap<String, Cancion>()
        fun meter(c: Cancion) {
            val k = clave(c)
            if (r.size >= cuantas || k in fuera || k in r || RARO.containsMatchIn(c.artista)) return
            if (!titulos.add(titulo(c))) return
            r[k] = c
        }
        // tu versión de una de internet (la de tu música o la que ya guardaste), si la tienes
        val tuyas by lazy {
            (Biblioteca.canciones.value + EnRed.guardadas.value).associateBy { clave(it) }
        }
        if (Red.disponible) {
            for (s in cola.asReversed().take(3)) {
                if (r.size >= cuantas) break
                val video = s.red ?: runCatching { Red.cancionPara(s.titulo, s.artista)?.red }.getOrNull() ?: continue
                runCatching { Red.mezcla(video) }.getOrNull()?.forEach { c -> meter(tuyas[clave(c)] ?: c) }
            }
        }
        if (r.size < cuantas) for (c in deTuMusica(cola)) meter(c)
        val l = r.values.toList()
        EnRed.recordar(l.filter { it.red != null })
        l
    }

    private fun clave(c: Cancion) = Biblioteca.mismaCancion(c.titulo, c.artista)

    /** El título sin lo de detrás («Bailando ft. …», «Bailando - Reggaeton Latino», «Bailando (Remix)», «EoO | DeBÍ
     *  TiRAR MáS FOToS» → bailando, eoo). */
    private fun titulo(c: Cancion) =
        Biblioteca.normal(c.titulo.split(" - ", " – ", " | ", "(", "[", " ft.", " feat.", " Ft.", " Feat.").first().ifBlank { c.titulo })

    /** Un vídeo con el título y el artista cruzados (de artista, «21. El Perdón»). */
    private val RARO = Regex("""^\d+\.\s""")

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
