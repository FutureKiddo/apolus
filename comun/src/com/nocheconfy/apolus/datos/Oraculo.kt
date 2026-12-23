// El Oráculo («Girar» en Inicio). Antes: toda tu música al azar. Ahora (con internet) tu música mezclada con canciones
// de fuera elegidas por tus gustos, para abrir el abanico: las de tus mezclas (tus ondas, que son los géneros que te
// gustan; tus artistas; Descubrimiento) y las filas de Buscar que salen de lo que escuchas («Porque escuchaste…»,
// «Descubre más de…»; las tendencias no, que no van por tus gustos). Van intercaladas, una tuya y una de fuera, y sin dos
// seguidas del mismo artista. Todo eso ya está guardado, así que suena al momento; sin internet (o en la versión de la
// tienda), como siempre: tu música al azar. Al acabarse, la «Reproducción automática» (Continuar) sigue.
package com.nocheconfy.apolus.datos

import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.red.Red

object Oraculo {
    /** Si «Girar» mezcla también canciones de fuera (solo con internet: la versión personal). */
    val conDeFuera: Boolean get() = Red.disponible

    /** La cola de «Girar», ya barajada. */
    fun cola(ctx: Contexto): List<Cancion> {
        val tuyas = Biblioteca.canciones.value.shuffled()
        if (!conDeFuera) return tuyas
        Descubrir.cargar(ctx)
        // las de fuera que ya tienes (en tu música) no se repiten: suena la tuya
        val vistas = HashSet<String>()
        for (c in tuyas) vistas += clave(c)
        val deFuera = buildList {
            for (m in Mezclas.mezclas.value) if (m.tipo == "onda" || m.tipo == "artista" || m.tipo == "descubrir") addAll(m.canciones)
            for (f in Descubrir.filas.value) if (f.clave != "tendencia") addAll(f.canciones)
        }.filter { it.red != null && vistas.add(clave(it)) }.shuffled()
        // aún no hay nada de fuera (no se han hecho tus mezclas ni las filas de Buscar): se piden para la próxima vez
        if (deFuera.isEmpty()) Descubrir.pedir(ctx)
        EnRed.recordar(deFuera)
        val juntas = ArrayList<Cancion>(tuyas.size + deFuera.size)
        val a = tuyas.iterator()
        val b = deFuera.iterator()
        while (a.hasNext() || b.hasNext()) {
            if (a.hasNext()) juntas += a.next()
            if (b.hasNext()) juntas += b.next()
        }
        return espaciar(juntas)
    }

    private fun clave(c: Cancion) = Biblioteca.mismaCancion(c.titulo, c.artista)

    /** Que no vayan dos seguidas del mismo artista (si hay otra cerca para poner en medio). */
    private fun espaciar(l: List<Cancion>): List<Cancion> {
        val quedan = l.toMutableList()
        val r = ArrayList<Cancion>(l.size)
        while (quedan.isNotEmpty()) {
            val antes = r.lastOrNull()?.artistaPrincipal
            val i = if (antes == null) 0 else (0 until minOf(12, quedan.size)).firstOrNull { quedan[it].artistaPrincipal != antes } ?: 0
            r += quedan.removeAt(i)
        }
        return r
    }
}
