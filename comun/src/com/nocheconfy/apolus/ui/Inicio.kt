// Inicio: el Oráculo (aleatorio de toda tu música, con el aura del color de lo que suena) arriba, la tarjeta de lo que
// suena con la letra en directo, y debajo Eco (lo último), Olimpo (lo que más), «En la órbita de» tu artista y lo
// recién llegado al móvil. Todo entra en cascada al abrir la pantalla.
package com.nocheconfy.apolus.ui

import com.nocheconfy.apolus.plataforma.Dispositivo

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.produceState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import com.nocheconfy.apolus.letras.Letra
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.animation.core.EaseInOutSine
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.plataforma.IconoApolus
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.musica.EstadoMusica
import com.nocheconfy.apolus.musica.Mando

@Composable
fun InicioPantalla(nav: Navegacion, estado: EstadoMusica) {
    val canciones by Biblioteca.canciones.collectAsState()
    val escuchas by Escuchas.datos.collectAsState()
    // cada canción una vez: dos versiones de la misma (vídeo y audio, la tuya y la de internet) suman juntas
    // lo escuchado cambia cada 15 s: si Eco y Olimpo quedan igual, las filas no se vuelven a pintar (ver estable)
    val eco = estable(remember(canciones, escuchas) { Escuchas.eco(escuchas, 40) })
    val olimpo = estable(remember(canciones, escuchas) { Escuchas.olimpo(escuchas, 10) })
    val favs by com.nocheconfy.apolus.datos.Favoritas.datos.collectAsState()
    // tus «Me gusta», también los de internet (los de las mezclas)
    val musas = remember(canciones, favs) { favs.mapNotNull { Biblioteca.cancion(it) }.sortedBy { it.titulo.lowercase() } }
    val recientes = remember(canciones) { canciones.sortedByDescending { it.anadida }.take(30) }
    val artista = remember(canciones, escuchas) {
        val porMs = HashMap<String, Long>()
        for ((id, e) in escuchas) Biblioteca.cancion(id)?.let { porMs[it.artistaPrincipal] = (porMs[it.artistaPrincipal] ?: 0) + e.ms }
        porMs.maxByOrNull { it.value }?.key ?: canciones.groupingBy { it.artistaPrincipal }.eachCount().maxByOrNull { it.value }?.key
    }
    val delArtista = remember(canciones, artista) { canciones.filter { it.artistaPrincipal == artista }.shuffled().take(20) }
    val muestra = remember(canciones) { canciones.shuffled().take(3) }

    // Una columna normal, no perezosa: Inicio tiene pocas secciones, y así se montan una vez al entrar y al bajar solo
    // se mueven (en una LazyColumn cada carrusel se volvía a montar entero al asomar, y daba tirones con la rueda)
    val bajada = rememberScrollState()
    Column(Modifier.fillMaxSize().verticalScroll(bajada).padding(bottom = RellenoAbajo)) {
        Oraculo(nav, canciones, muestra, estado, bajada)
        if (estado.cancion != null) AhoraSuena(nav, estado)
        // lo último de tu Biblioteca, a un toque
        key("accesos") { AccesosInicio(nav, estado, Modifier.padding(top = 14.dp)) }
        // del 1 de diciembre al 6 de enero: tu Odisea
        TarjetaAbrirOdisea(Modifier.padding(start = 16.dp, end = 16.dp, top = 22.dp).entrada())
        FilaMezclas(nav)
        key("amigos") { FilaAmigosInicio(nav) }
        if (canciones.isEmpty()) Vacio("Aún no hay música en tu ${Dispositivo.nombre}")
        if (eco.isNotEmpty()) Carrusel("Escuchadas hace poco", "Eco", eco, nav, estado)
        if (musas.isNotEmpty()) Carrusel("Tus favoritas", "Musas", musas, nav, estado)
        if (olimpo.isNotEmpty()) {
            Encabezado("Tus más escuchadas", "Olimpo", Modifier.padding(top = 30.dp, bottom = 10.dp)) {
                nav.abrir(Pagina.Lista("Tus más escuchadas", "Olimpo", olimpo))
            }
            olimpo.take(5).forEachIndexed { i, c ->
                key(c.id) {
                    FilaCancion(c, estado.cancion?.id == c.id, Modifier.padding(horizontal = 10.dp), numero = i + 1) {
                        Mando.tocar(olimpo, i, nombre = "Olimpo")
                    }
                }
            }
        }
        if (artista != null && delArtista.size >= 2) Carrusel("En la órbita de", artista, delArtista, nav, estado, circular = true)
        if (recientes.isNotEmpty()) Carrusel("Lo nuevo en tu ${Dispositivo.nombre}", "Recién llegadas", recientes, nav, estado)
    }
}

/** Buenos días, buenas tardes o buenas noches, según la hora (como el saludo de Elysium). */
fun saludo(): String = Temporada.saludo() ?: when (java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)) {
    in 6..13 -> "Buenos días"
    in 14..20 -> "Buenas tardes"
    else -> "Buenas noches"
}

/**
 * El Oráculo (aleatorio de toda tu música): el aura del color de lo que suena (o de una portada al azar) moviéndose
 * despacio, tres portadas flotando y el saludo. En el móvil, al bajar, la cabecera se queda atrás y se apaga.
 */
@Composable
private fun Oraculo(nav: Navegacion, canciones: List<Cancion>, muestra: List<Cancion>, estado: EstadoMusica, bajada: ScrollState) {
    // el vaivén de las portadas va con el reloj de las auras (15 veces por segundo y quieto sin foco): 10 idas y vueltas
    // por vuelta del reloj, para que empalme sin salto
    val reloj = LocalRelojAura.current
    val tinte by rememberTinte(estado.cancion ?: muestra.firstOrNull())
    val escritorio = LocalEscritorio.current
    val fondo = LocalFondo.current
    val densidad = LocalDensity.current
    // lo que se ha bajado (solo cuenta mientras se ve la cabecera)
    val bajado = { bajada.value.toFloat().coerceAtMost(4000f) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(if (escritorio) 430.dp else 470.dp).clipToBounds()) {
        // las portadas flotantes se colocan según el ancho (en la tablet y el PC quedan a la derecha, no en medio)
        val ancho = maxWidth
        // con un tema de temporada, su cielo (detrás de todo) hace de fondo de la cabecera
        if (Temporada.tema == null) {
            Aura(tinte, Modifier.fillMaxSize().graphicsLayer { translationY = bajado() * 0.45f }, fuerza = 1.15f)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x40000000), Color(0x00000000), fondo.copy(alpha = 0.5f), fondo))))
        } else AdornoTemporada(estado.sonando, Modifier.fillMaxSize().graphicsLayer { translationY = bajado() * 0.3f })

        Row(
            Modifier.statusBarsPadding().padding(horizontal = 20.dp, vertical = 14.dp).fillMaxWidth().entrada(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                IconoApolus(com.nocheconfy.apolus.datos.Op.icono.v, Modifier.size(54.dp))
            }
            val hola = saludo()
            Text(hola, style = titulo(if (hola.length > 15) 26 else 30), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp).weight(1f))
            BotonTu(nav)
        }

        // tres portadas apiladas a la derecha, flotando (cada una a su ritmo al bajar: profundidad)
        if (muestra.isNotEmpty()) {
            val datos = listOf(Triple(0.61f, 96, 8f), Triple(0.52f, 140, -6f), Triple(0.65f, 206, 4f))
            val base = if (ancho > 900.dp) ancho * 0.9f else if (ancho > 600.dp) ancho * 0.72f else ancho
            muestra.forEachIndexed { i, c ->
                val (x, top, giro) = datos[i]
                val lado = if (i == 2) 132.dp else 150.dp
                Portada(
                    c,
                    Modifier.offset(base * x, top.dp).entrada(28.dp)
                        .graphicsLayer {
                            val y = -9f * (0.5f - 0.5f * kotlin.math.cos((reloj?.value ?: 0f) * 2f * kotlin.math.PI.toFloat() * 10f))
                            translationY = with(densidad) { (y * (if (i % 2 == 0) 1f else -0.7f)).dp.toPx() } + bajado() * (0.12f + 0.12f * i)
                        }
                        .size(lado).rotate(giro).shadow(26.dp, esquinas(22), ambientColor = Color.Black, spotColor = Color.Black),
                    lado = 256, forma = esquinas(22),
                )
            }
        }

        Column(
            Modifier.align(Alignment.BottomStart).padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
                .graphicsLayer { alpha = (1f - bajado() / (size.height * 2.2f + 1f)).coerceIn(0f, 1f) },
        ) {
            val deFuera = com.nocheconfy.apolus.datos.Oraculo.conDeFuera
            Text(if (deFuera) "Tu música y más, al azar" else "Aleatorio de toda tu música",
                style = cuerpo(13, Color(0xFFE2E2E6)), modifier = Modifier.entrada(10.dp))
            Text("Oráculo", style = titulo(if (escritorio) 60 else 46), modifier = Modifier.entrada(18.dp))
            Row(Modifier.padding(top = 14.dp).entrada(10.dp).zona("oraculo"), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val ctx = com.nocheconfy.apolus.plataforma.LocalContexto.current
                BotonPastilla("Girar", Ic.Dado) {
                    // con internet, mezclada con canciones de fuera según tus gustos (ver Oraculo); ya va barajada
                    if (deFuera) Mando.tocar(com.nocheconfy.apolus.datos.Oraculo.cola(ctx), 0, nombre = "Oráculo")
                    else Mando.tocar(canciones, aleatorio = true, nombre = "Oráculo")
                }
                // «Tu 2026»: en su época, tu Odisea; el resto del año, tu año en «Tú»
                BotonPastilla("Tu ${com.nocheconfy.apolus.datos.Odisea.anio()}", blanco = false) {
                    if (com.nocheconfy.apolus.datos.Odisea.abierta()) OdiseaVista.abrir() else nav.ir(Seccion.Tu)
                }
            }
        }
    }
}

/**
 * Lo que suena, en grande (como la tarjeta de Elysium): el color de la portada con su aura de fondo, la portada, el
 * título, la línea de la letra que se canta ahora mismo y el play; abajo, el tiempo en un hilo. Al tocarla se abre el
 * reproductor.
 */
@Composable
private fun AhoraSuena(nav: Navegacion, estado: EstadoMusica) {
    val c = estado.cancion ?: return
    val ctx = LocalContexto.current
    val tinte by rememberTinte(c)
    val letra by produceState<Letra?>(null, c.id) { value = Letras.de(ctx, c)?.takeIf { it.sincronizada } }
    val escritorio = LocalEscritorio.current
    Box(
        Modifier.padding(horizontal = if (escritorio) 20.dp else 14.dp).padding(top = 8.dp).fillMaxWidth().entrada()
            .pulsable(hundir = 0.985f) { nav.vista = Vista.Reproductor; nav.reproductor = true }
            .clip(RoundedCornerShape(26.dp)).background(fondoDe(tinte, 0.66f)),
    ) {
        Aura(tinte, Modifier.matchParentSize(), fuerza = 0.8f)
        Row(Modifier.padding(start = 14.dp, end = 16.dp, top = 14.dp, bottom = 17.dp), verticalAlignment = Alignment.CenterVertically) {
            Fundido(c, clave = { it.id }) { s ->
                Portada(s, Modifier.size(if (escritorio) 116.dp else 100.dp).shadow(20.dp, esquinas(16), ambientColor = Color.Black, spotColor = Color.Black),
                    lado = 256, forma = esquinas(16))
            }
            Column(Modifier.weight(1f).padding(start = 16.dp, end = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (estado.sonando) {
                        Ecualizador(Modifier.size(11.dp), luzDe(tinte))
                        Spacer(Modifier.width(7.dp))
                    }
                    val en = sonandoEn()
                    Text(
                        (if (estado.sonando) "Sonando ahora" else "En pausa") +
                            (if (en != null) " · en «${en.substringAfter('«').substringBeforeLast('»')}»"
                            else if (escritorio && estado.desde.isNotBlank()) " · desde ${entreComillas(estado.desde)}" else ""),
                        style = cuerpo(12, Color.White.copy(alpha = 0.78f), FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                Relevo(c, Modifier.padding(top = 3.dp), clave = { it.id }) { s ->
                    Column {
                        Text(s.titulo, style = titulo(if (escritorio) 26 else 21), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.artista, style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                val l = letra
                if (l != null) LineaConRelevo(l, c, estado.sonando, Modifier.padding(top = 10.dp).fillMaxWidth(), tam = if (escritorio) 18 else 15)
            }
            BotonPlay(estado.sonando, if (escritorio) 56.dp else 50.dp) { Mando.alternar() }
        }
        HiloTiempo(estado, luzDe(tinte), Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp))
    }
}

/** La línea de la letra que se canta ahora, con relevo al pasar a la siguiente (la vieja sube y se va). */
@Composable
fun LineaConRelevo(l: Letra, c: Cancion, sonando: Boolean, modifier: Modifier = Modifier, tam: Int = 16, maxLineas: Int = 1) {
    val pos by rememberPosicion(sonando)
    val p = pos - desfaseDe(c)
    val i = l.indice(p)
    Relevo(i, modifier) { k ->
        if (k == i) LineaViva(l, p, tam = tam, maxLineas = maxLineas)
        else {
            val ln = l.lineas.getOrNull(k)
            Text(if (ln == null || ln.pausa) "• • •" else ln.texto, style = titulo(tam), maxLines = maxLineas, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** El tiempo de la canción como un hilo de su color (solo repinta, no recompone). */
@Composable
private fun HiloTiempo(estado: EstadoMusica, color: Color, modifier: Modifier) {
    val pos = rememberPosicion(estado.sonando)
    val dur = estado.duracion
    Spacer(
        modifier.drawBehind {
            drawRect(Color.White.copy(alpha = 0.12f))
            val f = if (dur > 0) (pos.value.toFloat() / dur).coerceIn(0f, 1f) else 0f
            drawRect(color, size = Size(size.width * f, size.height))
        }
    )
}

@Composable
private fun Carrusel(kicker: String, nombre: String, lista: List<Cancion>, nav: Navegacion, estado: EstadoMusica, circular: Boolean = false) {
    val fila = androidx.compose.foundation.lazy.rememberLazyListState()
    SeguirAlPrincipio(fila, lista.firstOrNull()?.id)
    Column(Modifier.padding(top = 30.dp)) {
        Encabezado(kicker, nombre, Modifier.padding(bottom = 14.dp)) { nav.abrir(Pagina.Lista(kicker, nombre, lista, circular)) }
        LazyRow(state = fila, contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(lista, key = { _, c -> c.id }) { i, c ->
                TarjetaCancion(c, estado.cancion?.id == c.id, estado.sonando) { Mando.tocar(lista, i, nombre = nombre) }
            }
        }
    }
}

/**
 * Una canción del carrusel: entra en cascada, se hunde al tocarla y, en el PC, al pasar el ratón crece un pelo y le
 * sube un play blanco desde abajo; la que suena lleva su ecualizador (o el play, si está en pausa).
 */
@Composable
fun TarjetaCancion(c: Cancion, esta: Boolean, sonando: Boolean, alTocar: () -> Unit) {
    val toque = remember { MutableInteractionSource() }
    val encima by toque.collectIsHoveredAsState()
    Column(Modifier.width(148.dp).entrada().menuCancion(c).pulsable(hundir = 0.96f, crecer = 1.025f, toque = toque, alTocar = alTocar)) {
        Box {
            Portada(c, Modifier.size(148.dp), lado = 256, forma = esquinas(20))
            androidx.compose.animation.AnimatedVisibility(
                esta || encima, Modifier.align(Alignment.BottomEnd).padding(10.dp),
                enter = fadeIn(tween(160)) + slideInVertically(tween(340, easing = Salida)) { it / 2 },
                exit = fadeOut(tween(140)) + slideOutVertically(tween(200)) { it / 3 },
            ) {
                Box(Modifier.size(38.dp).shadow(10.dp, CircleShape).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                    if (esta && sonando && !encima) Ecualizador(Modifier.size(15.dp), Color.Black)
                    else Icon(Ic.PlayR, null, Modifier.size(17.dp), tint = Color.Black)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(c.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(c.artista, style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
