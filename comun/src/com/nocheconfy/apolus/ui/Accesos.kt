// Los accesos de Inicio: lo último que has escuchado o guardado de tu Biblioteca (Musas, tus listas, tus álbumes, los
// artistas que te gustan) en fichas de dos en dos, a un toque. Cada ficha lleva el color de su portada de lado a lado
// (como la cabecera de su página), y la que está sonando, su ecualizador.
package com.nocheconfy.apolus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import com.nocheconfy.apolus.datos.AspectoListas
import com.nocheconfy.apolus.musica.EstadoMusica

/** Las fichas de acceso de Inicio (nada si aún no hay dos cosas que poner). */
@Composable
fun AccesosInicio(nav: Navegacion, estado: EstadoMusica, modifier: Modifier = Modifier) {
    val cosas = rememberEstanteria()
    // lo de todo junto de la Biblioteca, por lo último escuchado; sin listas vacías (Musas sin «Me gusta»)
    val todas = remember(cosas) {
        ordenarCosas(cosas, null, false, "").filter { c -> (c.de as? Procedencia.DeApolus)?.canciones?.isNotEmpty() ?: true }
    }
    if (todas.size < 2) return
    val escritorio = LocalEscritorio.current
    BoxWithConstraints(modifier.fillMaxWidth().padding(horizontal = if (escritorio) 20.dp else 14.dp)) {
        // dos columnas en el móvil, tres en la tablet, cuatro en el PC; tres filas en el móvil, dos en lo ancho
        val columnas = when {
            maxWidth >= 860.dp -> 4
            maxWidth >= 560.dp -> 3
            else -> 2
        }
        val cuantas = columnas * (if (columnas == 2) 3 else 2)
        val elegidas = todas.take(cuantas).let { if (it.size % columnas != 0 && it.size > columnas) it.take(it.size - it.size % columnas) else it }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            elegidas.chunked(columnas).forEach { fila ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    fila.forEach { c -> key(c.clave) { FichaAcceso(c, nav, estado, Modifier.weight(1f)) } }
                    repeat(columnas - fila.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * Una ficha: la imagen de la cosa metida dentro (no pegada al borde), su nombre en dos líneas como mucho y el fondo de
 * su color, más vivo a la izquierda y apagándose hacia la derecha (no el gris de siempre).
 */
@Composable
private fun FichaAcceso(c: Cosa, nav: Navegacion, estado: EstadoMusica, modifier: Modifier) {
    val tinte = tinteCosa(c)
    val tono = tonoMini(tinte)
    val escritorio = LocalEscritorio.current
    val alto = if (escritorio) 64.dp else 58.dp
    val suena = estado.cancion != null && estado.desde == c.titulo
    Row(
        modifier.height(alto).entrada(10.dp)
            .pulsable(hundir = 0.965f, crecer = 1.015f) { abrirCosa(nav, c) }
            .clip(esquinas(14))
            .background(Brush.horizontalGradient(listOf(lerp(tono, Color.White, 0.04f), lerp(tono, Color(0xFF141416), 0.62f)))),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ImagenCosa(c, Modifier.padding(6.dp).size(alto - 12.dp))
        Text(
            c.titulo, style = cuerpo(if (escritorio) 14 else 13, A.Texto, FontWeight.Bold), maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(start = 6.dp, end = if (suena) 4.dp else 10.dp),
        )
        if (suena) {
            if (estado.sonando) Ecualizador(Modifier.padding(end = 12.dp).size(12.dp), luzDe(tinte))
            else Spacer(Modifier.size(8.dp))
        }
    }
}

/** El color de una cosa: el de su icono si le has puesto uno, el dibujo de las de Apolus, o el de su portada o foto. */
@Composable
private fun tinteCosa(c: Cosa): Color {
    val aspecto by AspectoListas.datos.collectAsState()
    val (claveAspecto, muestra, foto) = when (val o = c.de) {
        is Procedencia.DeApolus -> Triple(o.clave, o.canciones.firstOrNull(), null)
        is Procedencia.DeMezcla -> Triple(o.m.id, o.m.canciones.firstOrNull(), null)
        is Procedencia.DeAlbum -> Triple(null, o.a.canciones.firstOrNull(), null)
        is Procedencia.DeArtista -> Triple(null, o.canciones.firstOrNull(), o.foto)
    }
    val icono = claveAspecto?.let { aspecto[it]?.icono }
    val dibujo = (c.de as? Procedencia.DeApolus)?.let { dibujoApolus(it.clave)?.second }
    // las dos lecturas siempre (en el mismo orden), aunque solo se use una
    val deImagen by rememberTinteImagen(icono ?: foto?.let { "url:$it" }, Color(0xFF3A3A40))
    val deCancion by rememberTinte(muestra, Color(0xFF3A3A40))
    return when {
        icono != null || foto != null -> deImagen
        dibujo != null -> dibujo
        else -> deCancion
    }
}
