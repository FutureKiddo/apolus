// Los nombres de los artistas que se pueden tocar: en las filas de la tabla del PC, en la barra de abajo, en el panel
// «Sonando» y en los reproductores. Cada artista de «Duki, Bizarrap & Milo J» lleva a su página.
package com.nocheconfy.apolus.ui

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import com.nocheconfy.apolus.datos.Biblioteca

/** La navegación de la app, para lo que está muy dentro (los nombres de artista) y quiere abrir una página. */
val LocalNav = staticCompositionLocalOf<Navegacion?> { null }

// lo que separa a los artistas (lo mismo que Biblioteca.principal): «, », « & », « feat. », « x », « y »…
private val SEPARADORES = Regex("""\s*(?:,|&|;|\bfeat\.|\bft\.|(?<=\s)[xX](?=\s)|(?<=\s)y(?=\s))\s*""")

/** Los trozos de «Duki, Bizarrap & Milo J»: los nombres (true) y lo de entre medias (false), en orden. */
fun partesArtistas(texto: String): List<Pair<String, Boolean>> {
    val r = mutableListOf<Pair<String, Boolean>>()
    var i = 0
    for (m in SEPARADORES.findAll(texto)) {
        if (m.range.first > i) r += texto.substring(i, m.range.first) to true
        r += m.value to false
        i = m.range.last + 1
    }
    if (i < texto.length) r += texto.substring(i) to true
    return r.filter { it.first.isNotEmpty() }.map { (t, si) -> if (si && t.isBlank()) t to false else t to si }
}

/** Abre la página del artista [nombre] (con lo tuyo de él si no hay internet). */
fun abrirArtistaPorNombre(nav: Navegacion, nombre: String) {
    val n = Biblioteca.normal(nombre)
    abrirArtista(nav, nombre, Biblioteca.canciones.value.filter { " ${Biblioteca.normal(it.artista)} ".contains(" $n ") })
}

/**
 * Los artistas de una canción, cada uno se puede tocar (al pasar el ratón se subraya). [antes]: lo que hay que hacer
 * antes de ir (cerrar el reproductor, salir de pantalla completa…).
 */
@Composable
fun TextoArtistas(texto: String, style: TextStyle, modifier: Modifier = Modifier, maxLines: Int = 1, antes: () -> Unit = {}) {
    val nav = LocalNav.current
    if (nav == null || texto.isBlank()) {
        Text(texto, style = style, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
        return
    }
    val previo by rememberUpdatedState(antes)
    val encima = style.color.copy(alpha = 1f).let { if (it == A.Texto) it else A.Texto }
    val anotado = remember(texto, encima) {
        buildAnnotatedString {
            for ((parte, esArtista) in partesArtistas(texto)) {
                if (!esArtista) { append(parte); continue }
                withLink(LinkAnnotation.Clickable(
                    parte, TextLinkStyles(hoveredStyle = SpanStyle(color = encima, textDecoration = TextDecoration.Underline)),
                ) { previo(); abrirArtistaPorNombre(nav, parte.trim()) }) { append(parte) }
            }
        }
    }
    Text(anotado, style = style, modifier = modifier, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
}
