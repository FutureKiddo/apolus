// Los estilos del reproductor y su selector: se pasan de lado viendo cada uno en pequeño y en vivo (con tu canción),
// «Editar» abre los ajustes del estilo (la etiqueta del Vinilo) y «Elegir» lo deja puesto. Aquí están también dos
// estilos: Póster (la portada arriba con un corte curvo y la letra grande debajo) y Mesilla (para dejar el móvil en la
// mesilla: la canción arriba y un reloj enorme).
package com.nocheconfy.apolus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import com.nocheconfy.apolus.plataforma.pantalla
import com.nocheconfy.apolus.plataforma.LocalContexto
import androidx.compose.ui.platform.LocalDensity
import com.nocheconfy.apolus.plataforma.MantenerEncendida
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.absoluteValue

@Composable
fun EstilosPantalla(s: Sonando) {
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    val pager = rememberPagerState(ESTILOS.indexOfFirst { it.first == Preferencias.estilo }.coerceAtLeast(0)) { ESTILOS.size }
    var editar by remember { mutableStateOf(false) }
    val config = pantalla()
    val pantallaAncho = config.ancho.dp
    val pantallaAlto = config.altoReal.dp
    val actual = ESTILOS[pager.currentPage]
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                BotonIcono(Ic.Atras, "Volver", Modifier.align(Alignment.CenterStart)) { s.nav.vista = Vista.Reproductor }
                Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Estilos", style = titulo(22))
                    Text(actual.second, style = cuerpo(14, A.Suave))
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp)) {
                val vistaAlto = maxHeight
                val escala = vistaAlto / pantallaAlto
                val vistaAncho = pantallaAncho * escala
                HorizontalPager(
                    pager, Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = ((maxWidth - vistaAncho) / 2).coerceAtLeast(0.dp)),
                    pageSpacing = 14.dp,
                ) { i ->
                    val lejos = (pager.currentPage - i + pager.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
                    Box(
                        Modifier.size(vistaAncho, vistaAlto)
                            .graphicsLayer { scaleX = 1f - 0.08f * lejos; scaleY = 1f - 0.08f * lejos; alpha = 1f - 0.45f * lejos }
                            .clip(RoundedCornerShape(36.dp)).background(Color(0xFF0C0C0E))
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(36.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(Modifier.requiredSize(pantallaAncho, pantallaAlto).graphicsLayer { scaleX = escala; scaleY = escala }) {
                            Fondo(s.c, s.tinte)
                            Estilo(s.copy(arrastre = Modifier, previa = true), ESTILOS[i].first)
                        }
                        // la vista previa no se toca: tocarla la pone en el centro
                        Box(Modifier.matchParentSize().clickable { alcance.launch { pager.animateScrollToPage(i) } })
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                ESTILOS.indices.forEach { k ->
                    Box(Modifier.padding(horizontal = 4.dp).size(if (k == pager.currentPage) 8.dp else 7.dp).clip(CircleShape)
                        .background(if (k == pager.currentPage) Color.White else Color.White.copy(alpha = 0.3f)))
                }
            }
            Row(
                Modifier.navigationBarsPadding().padding(horizontal = 22.dp).padding(bottom = 14.dp).fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val editable = actual.first == "vinilo"
                Box(
                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).background(Color(0xFF1E1E21))
                        .clickable(enabled = editable) { editar = true },
                    contentAlignment = Alignment.Center,
                ) { Text("Editar", style = cuerpo(16, if (editable) A.Texto else A.Tenue, FontWeight.SemiBold)) }
                Box(
                    Modifier.weight(1f).height(54.dp).clip(RoundedCornerShape(27.dp)).background(Color.White)
                        .clickable { Preferencias.ponerEstilo(ctx, actual.first); s.nav.vista = Vista.Reproductor },
                    contentAlignment = Alignment.Center,
                ) { Text(if (Preferencias.estilo == actual.first) "Puesto" else "Elegir", style = cuerpo(16, Color.Black, FontWeight.SemiBold)) }
            }
        }
        HojaEtiqueta(editar, s.c) { editar = false }
    }
}

// ---------------------------------------------------------------- Póster

/** El borde de arriba del panel: sube en curva de izquierda a derecha. */
private val Curva = GenericShape { tam, _ ->
    val k = tam.height.coerceAtMost(tam.width) * 0.32f
    moveTo(0f, k)
    quadraticTo(tam.width * 0.62f, k * 0.95f, tam.width, 0f)
    lineTo(tam.width, tam.height)
    lineTo(0f, tam.height)
    close()
}

@Composable
fun EstiloPoster(s: Sonando) {
    val pos by rememberPosicionFina(s.estado.sonando)
    val desfase = desfaseDe(s.c)
    val l = (s.letra as? EstadoLetra.Lista)?.letra?.takeIf { it.sincronizada }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // apaisado (el PC, la tablet tumbada): la portada a la izquierda, de arriba abajo, y el panel de su color al lado
        if (maxWidth > maxHeight * 1.25f) {
            val panel = lerp(s.tinte, Color(0xFF2A2A2E), 0.55f)
            Row(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(panel, lerp(panel, Color.Black, 0.5f))))) {
                Portada(s.c, Modifier.fillMaxHeight().aspectRatio(1f).then(s.arrastre), lado = 720, forma = RectangleShape)
                Column(Modifier.weight(1f).fillMaxHeight().padding(start = 48.dp, end = 32.dp, top = 40.dp, bottom = 32.dp)) {
                    Row {
                        Spacer(Modifier.weight(1f))
                        BotonIcono(Ic.Abajo, "Cerrar", tam = 40.dp, iconoTam = 18.dp, fondo = Color(0x33000000)) { s.nav.reproductor = false }
                    }
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f).padding(end = 24.dp)) {
                            if (l != null) LineaViva(l, pos - desfase, Modifier.clickable { s.nav.vista = Vista.Letra }, tam = 44, maxLineas = 5)
                            else Text(s.c.titulo, style = titulo(52), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        }
                        MandosColumna(s, ancho = 64.dp, alto = 50.dp)
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Column(Modifier.weight(1f)) {
                            Text(s.c.artista, style = cuerpo(16, Color.White.copy(alpha = 0.7f), FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.c.titulo, style = titulo(30), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            return@BoxWithConstraints
        }
        // la portada cuadrada y entera (no se corta por los lados)
        val ancho = maxWidth
        val altoPortada = minOf(maxWidth, maxHeight * 0.56f)
        Portada(s.c, Modifier.fillMaxWidth().height(altoPortada).then(s.arrastre), lado = 720, forma = RectangleShape)
        // en el móvil de pie: la X a un lado y «⋯» al otro, como en los demás; si no, la flecha para bajarlo
        if (s.nav.movilDePie && !s.previa) {
            BotonCerrar(s, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 30.dp, start = 18.dp), fondo = Color(0x59000000))
            BotonIcono(Ic.Mas, "Más opciones", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 30.dp, end = 18.dp),
                tam = 40.dp, iconoTam = 18.dp, fondo = Color(0x59000000)) { s.nav.menu = true }
        } else BotonIcono(Ic.Abajo, "Cerrar", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 34.dp, end = 16.dp),
            tam = 40.dp, iconoTam = 18.dp, fondo = Color(0x59000000)) { s.nav.reproductor = false }
        // el panel del color de la portada, con el corte curvo
        val panel = lerp(s.tinte, Color(0xFF2A2A2E), 0.55f)
        Box(
            Modifier.fillMaxSize().padding(top = (altoPortada - ancho * 0.3f).coerceAtLeast(0.dp)).clip(Curva)
                .background(Brush.verticalGradient(listOf(panel, lerp(panel, Color.Black, 0.45f))))
        ) {
            // en los paneles del móvil, abajo asoma la letra
            val pie = if (s.asoma > 0.dp) Modifier.padding(bottom = s.asoma - 6.dp) else Modifier.navigationBarsPadding()
            Column(Modifier.fillMaxSize().padding(top = ancho * 0.34f).then(pie).padding(start = 26.dp, end = 18.dp, bottom = 18.dp)) {
                Row(Modifier.weight(1f)) {
                    Box(Modifier.weight(1f).padding(end = 12.dp)) {
                        if (l != null) LineaViva(l, pos - desfase, Modifier.clickable { s.nav.vista = Vista.Letra }, tam = 34, maxLineas = 4)
                        else Text(s.c.titulo, style = titulo(34), maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    MandosColumna(s, Modifier.align(Alignment.Bottom), ancho = 60.dp, alto = 46.dp)
                }
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(s.c.artista, style = cuerpo(14, Color.White.copy(alpha = 0.7f), FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.c.titulo, style = titulo(22), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Mesilla

@Composable
fun EstiloMesilla(s: Sonando) {
    val pos by rememberPosicion(s.estado.sonando)
    val ahora by produceState(System.currentTimeMillis()) {
        while (true) { value = System.currentTimeMillis(); delay(1000) }
    }
    // en la mesilla la pantalla no se apaga mientras está este estilo
    if (!s.previa) MantenerEncendida(true)
    val fecha = remember(ahora / 60_000) { SimpleDateFormat("EEE d", Locale("es", "ES")).format(Date(ahora)) }
    val horas = remember(ahora / 60_000) { SimpleDateFormat("HH", Locale.getDefault()).format(Date(ahora)) }
    val minutos = remember(ahora / 60_000) { SimpleDateFormat("mm", Locale.getDefault()).format(Date(ahora)) }
    Column(Modifier.fillMaxSize().background(Color.Black)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f).then(s.arrastre)) {
            Portada(s.c, Modifier.fillMaxSize(), lado = 720, forma = RectangleShape)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black)))
            // en el móvil de pie: la X a un lado y «⋯» al otro, como en los demás
            if (s.nav.movilDePie && !s.previa) {
                BotonCerrar(s, Modifier.align(Alignment.TopStart).statusBarsPadding().padding(top = 30.dp, start = 18.dp), fondo = Color(0x59000000))
                BotonIcono(Ic.Mas, "Más opciones", Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(top = 30.dp, end = 18.dp),
                    tam = 40.dp, iconoTam = 18.dp, fondo = Color(0x59000000)) { s.nav.menu = true }
            }
            Column(Modifier.align(Alignment.BottomCenter).padding(horizontal = 22.dp).padding(bottom = 4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Portada(s.c, Modifier.size(50.dp), lado = 128, forma = esquinas(12))
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(s.c.titulo, style = titulo(19), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(s.c.artista, style = cuerpo(14, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BotonCorazon(s.c, fondo = Color.Transparent)
                }
                BarraCancion(pos, s.estado.duracion)
                MandosGrandes(s.estado, tam = 46.dp)
            }
        }
        Spacer(Modifier.weight(1f))
        Text(fecha, style = cuerpo(21, A.Texto, FontWeight.SemiBold), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(horas, style = titulo(150).copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified), textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        Text(minutos, style = titulo(150).copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified), textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        Spacer(Modifier.weight(1f))
        // en los paneles del móvil, abajo asoma la letra
        Spacer(if (s.asoma > 0.dp) Modifier.height(s.asoma) else Modifier.navigationBarsPadding())
    }
}
