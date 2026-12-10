// «Spotify»: traer tus listas (por su enlace o de tus datos) y lo que has escuchado allí, con tus cifras de siempre y
// listas hechas con ellas (ver datos/Spotify.kt). Gratis y sin dar tu contraseña a nadie.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Mezclas
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.datos.Spotify
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.rememberElegirArchivos
import com.nocheconfy.apolus.plataforma.textoCopiado
import com.nocheconfy.apolus.red.Red
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Un enlace de Spotify que llega de fuera (compartido desde la app de Spotify en el móvil): la página lo trae sola. */
object SpotifyEntrante {
    var enlace by mutableStateOf<String?>(null)
}

private val ES = Locale("es", "ES")
private fun miles(n: Number) = "%,d".format(ES, n.toLong())
private fun anioDe(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).year

@Composable
fun SpotifyPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    val ambito = rememberCoroutineScope()
    LaunchedEffect(Unit) { Spotify.cargar(ctx) }
    val historial by Spotify.historial.collectAsState()
    val listas by Spotify.listas.collectAsState()
    val megusta by Spotify.megusta.collectAsState()
    val tarea by Spotify.tarea.collectAsState()
    var enlace by remember { mutableStateOf("") }
    var quitar by remember { mutableStateOf(false) }
    var cuenta by remember { mutableStateOf(Op.spotifyCuenta.v) }

    // al acabar: el aviso y, si sigues en esta página, la lista abierta
    val alHacer: (Mezclas.Mezcla?, String) -> Unit = { m, dicho ->
        Avisos.decir(dicho)
        ambito.launch { if (m != null && nav.pila.lastOrNull() == Pagina.Spotify) abrirMezcla(nav, m) }
    }
    fun traer(e: String) {
        if (e.isBlank()) return
        Spotify.traerEnlace(ctx, e.trim(), alHacer)
        enlace = ""
    }
    // compartida desde la app de Spotify: se trae sola
    LaunchedEffect(SpotifyEntrante.enlace) {
        SpotifyEntrante.enlace?.let { e -> SpotifyEntrante.enlace = null; traer(e) }
    }
    val elegir = rememberElegirArchivos { archivos -> Spotify.importar(ctx, archivos) { Avisos.decir(it) } }
    val web = LocalUriHandler.current

    Box(Modifier.fillMaxSize()) {
        PaginaAjuste(nav, "Spotify") {
            item {
                Text(
                    "Trae tus listas y todo lo que has escuchado allí. Gratis y sin dar tu contraseña: Apolus solo lee lo que tú le das.",
                    style = cuerpo(15, A.Suave), modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                )
            }

            // ── una lista por su enlace ──
            seccion("Una lista o un álbum", "En Spotify: Compartir › Copiar enlace, y pégalo aquí")
            item {
                Tarjeta(Modifier.entrada()) {
                    if (Red.disponible) {
                        Row(Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(25.dp)).background(BloqueClaro).padding(start = 18.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.weight(1f)) {
                                    if (enlace.isEmpty()) Text("open.spotify.com/playlist/…", style = cuerpo(15, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    BasicTextField(
                                        enlace, { enlace = it }, Modifier.fillMaxWidth(), singleLine = true,
                                        textStyle = cuerpo(15, A.Texto), cursorBrush = SolidColor(A.Texto),
                                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                        keyboardActions = KeyboardActions(onGo = { traer(enlace) }),
                                    )
                                }
                                if (enlace.isEmpty()) Text("Pegar", style = cuerpo(14, A.Texto, FontWeight.SemiBold),
                                    modifier = Modifier.clip(CircleShape).pulsable(hundir = 0.92f) { textoCopiado(ctx)?.let { enlace = it.trim() } }
                                        .background(A.VidrioFuerte).padding(horizontal = 14.dp, vertical = 8.dp))
                                else BotonIcono(Ic.Cerrar, "Borrar", tam = 34.dp, iconoTam = 14.dp) { enlace = "" }
                            }
                        }
                        Row(Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("Lee hasta 100 canciones de cada lista y busca cada una en tu música y en YouTube Music.",
                                style = cuerpo(13, A.Tenue), modifier = Modifier.weight(1f).padding(end = 12.dp))
                            BotonPastilla("Traer", Ic.Importar, modifier = Modifier.alpha(if (enlace.isBlank()) 0.45f else 1f)) { traer(enlace) }
                        }
                    } else FilaInfo(Ic.Globo, A.Tenue, "En tu versión personal", "Traer una lista por su enlace busca sus canciones en YouTube Music")
                }
            }

            // ── lo que has escuchado ──
            val h = historial
            seccion(
                "Lo que has escuchado",
                if (h == null) "Con tus datos de Spotify, que te da Spotify gratis"
                else (if (h.fuente == "ampliado") "Tu historial completo" else "Tu último año") + ", hasta ${fecha(h.hasta)}",
            )
            if (h == null) item { Pasos({ web.openUri("https://www.spotify.com/account/privacy/") }, elegir) }
            else {
                item { Resumen(h) }
                if (h.anios.size > 1) item { Anios(h) }
                if (h.artistas.isNotEmpty()) {
                    item { Encabezado("A quien más escuchas allí", "Tu coro", Modifier.padding(top = 26.dp, bottom = 12.dp).offset(x = (-16).dp)) }
                    item { Artistas(h) }
                }
                val top = h.top(10)
                if (top.isNotEmpty()) {
                    item { Encabezado("Las que más has puesto", "De siempre", Modifier.padding(top = 26.dp, bottom = 6.dp).offset(x = (-16).dp)) }
                    item {
                        Column {
                            top.forEachIndexed { i, o ->
                                FilaPista(i + 1, o.pista, "${miles(o.veces)} ${if (o.veces == 1) "vez" else "veces"}") {
                                    ambito.launch {
                                        val c = Spotify.encontrar(o.pista)
                                        if (c != null) Mando.tocar(listOf(c), 0, nombre = "Spotify") else Avisos.decir("No encuentro «${o.pista.titulo}»")
                                    }
                                }
                            }
                        }
                    }
                }
                // ── listas con eso ──
                seccion("Haz listas con esto", "Se guardan en tu Biblioteca, en Listas")
                item {
                    Tarjeta {
                        FilaIr(Ic.Barras, A.Amarillo, "Lo más tuyo", "Tus 50 más escuchadas de siempre", habilitada = tarea == null) {
                            Spotify.hacer(ctx, "siempre", alHacer)
                        }
                        val olvidadas = remember(h) { h.olvidadas(50).size }
                        if (olvidadas >= 5) FilaIr(Ic.Historial, A.Violeta, "Redescubre", "Las que ponías mucho y llevas meses sin escuchar", habilitada = tarea == null) {
                            Spotify.hacer(ctx, "olvidadas", alHacer)
                        }
                        for (y in h.listaAnios.take(6)) FilaIr(Ic.Sincronizar, A.Celeste, "Tu $y", "Lo que más pusiste en $y", habilitada = tarea == null) {
                            Spotify.hacer(ctx, "anio:$y", alHacer)
                        }
                    }
                }
            }

            // ── tus listas de allí ──
            if (listas.isNotEmpty() || megusta.isNotEmpty()) {
                seccion("Tus listas de Spotify", "Toca una para traerla (hasta ${Spotify.MAXIMO_LISTA} canciones)")
                item {
                    Tarjeta {
                        if (megusta.isNotEmpty()) FilaIr(Ic.Corazon, Color(0xFFE5486A), "Tus «Me gusta»", cuantas(megusta.size), valor = "Traer", habilitada = tarea == null) {
                            Spotify.hacer(ctx, "megusta", alHacer)
                        }
                        listas.forEachIndexed { i, l ->
                            FilaIr(Ic.Nota, A.VerdeVivo, l.nombre, cuantas(l.pistas.size), valor = "Traer", habilitada = tarea == null) {
                                Spotify.hacer(ctx, "lista:$i", alHacer)
                            }
                        }
                    }
                }
            }

            // ── ajustes ──
            if (h != null || listas.isNotEmpty() || megusta.isNotEmpty()) {
                seccion("Ajustes")
                item {
                    Tarjeta {
                        if (h != null) FilaSi(Ic.Ondas, A.VerdeVivo, "Contar lo de Spotify", "Olimpo, «Tú» y tus mezclas tienen en cuenta lo que escuchaste allí", cuenta) {
                            cuenta = it
                            Op.spotifyCuenta.poner(it)
                            Spotify.alCambiarCuenta()
                        }
                        FilaIr(Ic.Importar, A.Azul, "Añadir datos nuevos", "Si vuelves a pedir tus datos: solo se suma lo nuevo", habilitada = tarea == null) { elegir() }
                        FilaIr(Ic.Papelera, A.Rosa, "Quitar lo de Spotify", "Las listas que ya trajiste se quedan", peligro = true, flecha = false) { quitar = true }
                    }
                }
            }
        }

        // lo que se está haciendo, flotando abajo (sigue aunque salgas de aquí)
        val abajo = if (LocalEscritorio.current) 18.dp else RellenoAbajo - 34.dp
        AnimatedVisibility(
            tarea != null, Modifier.align(Alignment.BottomCenter).padding(bottom = abajo, start = 18.dp, end = 18.dp),
            enter = fadeIn(tween(180)) + slideInVertically(tween(320, easing = Salida)) { it / 2 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(260)) { it / 3 },
        ) {
            tarea?.let { PildoraTarea(it) }
        }
    }

    if (quitar) Confirmar(
        "¿Quitar lo de Spotify?",
        "Se borra lo que trajiste de tu historial, tus listas y tus «Me gusta» de Spotify (aquí y en tus otros aparatos). Las listas que ya están en tu Biblioteca se quedan.",
        "Quitar", { quitar = false },
    ) {
        quitar = false
        Spotify.quitar(ctx) { Avisos.decir("Ya no hay nada de Spotify en Apolus") }
    }
}

private fun fecha(ms: Long): String =
    java.time.format.DateTimeFormatter.ofPattern("d 'de' MMMM 'de' yyyy", ES).format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

/** Cómo pedir tus datos a Spotify, en tres pasos, y el botón para elegir el archivo. */
@Composable
private fun Pasos(alAbrir: () -> Unit, alElegir: () -> Unit) {
    Tarjeta(Modifier.entrada()) {
        Paso(1, "Pide tus datos a Spotify",
            "En tu cuenta de Spotify, en Privacidad, marca el historial de reproducción ampliado (desde que tienes la cuenta) y pide los datos. " +
                "Si marcas también los datos de la cuenta, llegan antes tu último año, tus listas y tus «Me gusta».") {
            Text("Abrir", style = cuerpo(14, A.Texto, FontWeight.SemiBold),
                modifier = Modifier.clip(CircleShape).pulsable(hundir = 0.92f, alTocar = alAbrir).background(A.VidrioFuerte).padding(horizontal = 14.dp, vertical = 8.dp))
        }
        Paso(2, "Confirma y espera el correo", "Spotify te manda un correo para confirmarlo y otro cuando está listo (puede tardar unos días). Descarga el .zip que te manda.")
        Paso(3, "Elígelo aquí", "Apolus lo lee en tu ${Dispositivo.nombre}: no se sube a ningún sitio. Lo que has escuchado cuenta también en tus otros aparatos enlazados.")
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)) {
            BotonPastilla("Elegir el archivo de Spotify", Ic.Importar) { alElegir() }
        }
    }
}

@Composable
private fun Paso(n: Int, titulo: String, detalle: String, derecha: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.size(30.dp).clip(CircleShape).background(A.VerdeVivo.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Text("$n", style = titulo(15, A.VerdeVivo))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 8.dp)) {
            Text(titulo, style = cuerpo(16, A.Texto, FontWeight.SemiBold))
            Text(detalle, style = cuerpo(13, A.Suave), modifier = Modifier.padding(top = 2.dp))
        }
        derecha()
    }
}

/** Las horas en grande (contando hasta su valor) y tres cifras debajo. */
@Composable
private fun Resumen(h: Spotify.Historial) {
    Column(Modifier.fillMaxWidth().entrada().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(22.dp)) {
        Text("En Spotify, desde ${anioDe(h.desde)}", style = cuerpo(13, A.Suave, FontWeight.SemiBold))
        val horas = h.totalMs / 3_600_000
        val cuenta = remember { Animatable(0f) }
        LaunchedEffect(horas) { cuenta.animateTo(horas.toFloat(), tween(1200, 150, easing = Salida)) }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            if (horas >= 2) {
                Text(miles(cuenta.value.toLong()), style = titulo(64))
                Text("horas", style = titulo(22, A.Suave), modifier = Modifier.padding(start = 8.dp, bottom = 10.dp))
            } else {
                Text("${h.totalMs / 60_000}", style = titulo(64))
                Text("minutos", style = titulo(22, A.Suave), modifier = Modifier.padding(start = 8.dp, bottom = 10.dp))
            }
        }
        Text("escuchando música", style = cuerpo(14, A.Suave))
        Row(Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Cifrita(miles(h.veces), "veces", A.VerdeVivo, Modifier.weight(1f))
            Cifrita(miles(h.distintas), "canciones", A.Rosa, Modifier.weight(1f))
            Cifrita(miles(h.artistas.size), "artistas", A.Violeta, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Cifrita(valor: String, nombre: String, color: Color, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(20.dp)).background(BloqueClaro).padding(horizontal = 14.dp, vertical = 12.dp)) {
        Box(Modifier.size(width = 18.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(color))
        Text(valor, style = titulo(24), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 8.dp))
        Text(nombre, style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Las horas de cada año, en barras que crecen (el año con más, en verde). */
@Composable
private fun Anios(h: Spotify.Historial) {
    val anios = remember(h) { h.anios.entries.filter { it.value[0] > 0 }.sortedBy { it.key }.map { it.key to it.value[0] } }
    if (anios.isEmpty()) return
    val max = anios.maxOf { it.second }.coerceAtLeast(1)
    val crece = remember { Animatable(0f) }
    LaunchedEffect(Unit) { crece.animateTo(1f, tween(900, 200, easing = Salida)) }
    val cortos = anios.size > 7
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().entrada().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(18.dp)) {
        Text("Cada año", style = cuerpo(13, A.Suave, FontWeight.SemiBold))
        Row(Modifier.padding(top = 12.dp).fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
            for ((y, ms) in anios) {
                val f = (ms.toFloat() / max) * crece.value
                val mejor = ms == max
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Text("${ms / 3_600_000}h", style = cuerpo(11, if (mejor) A.Texto else A.Tenue, FontWeight.SemiBold), maxLines = 1)
                    Box(
                        Modifier.padding(top = 4.dp).widthIn(max = 44.dp).fillMaxWidth().fillMaxHeight(0.78f * f.coerceAtLeast(0.02f))
                            .clip(RoundedCornerShape(8.dp)).background(if (mejor) A.VerdeVivo else Color.White.copy(alpha = 0.3f))
                    )
                    Text(if (cortos) "’" + (y % 100).toString().padStart(2, '0') else "$y", style = cuerpo(12, A.Suave),
                        maxLines = 1, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
    }
}

/** Tus 5 artistas de Spotify, con su barra (como «Tu coro» en «Tú»). */
@Composable
private fun Artistas(h: Spotify.Historial) {
    val top = h.artistas.take(5)
    val max = top.first().second.toFloat()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(horizontal = 4.dp)) {
        top.forEachIndexed { i, (nombre, ms, _) ->
            val crece = remember { Animatable(0f) }
            LaunchedEffect(Unit) {
                kotlinx.coroutines.delay(180L + i * 70L)
                crece.animateTo(1f, tween(700, easing = Salida))
            }
            Column(Modifier.entrada(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", style = titulo(17, A.Tenue), modifier = Modifier.width(24.dp))
                    Text(nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("${miles(ms / 3_600_000)} h", style = cuerpo(13, A.Suave))
                }
                Box(Modifier.padding(start = 24.dp, top = 6.dp).fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(A.Vidrio)) {
                    Box(Modifier.fillMaxWidth((ms / max).coerceIn(0.04f, 1f) * crece.value.coerceAtLeast(0.001f)).fillMaxHeight().clip(RoundedCornerShape(3.dp))
                        .background(if (i == 0) Color.White else Color.White.copy(alpha = 0.45f)))
                }
            }
        }
    }
}

/** Una canción de Spotify: su portada si ya se conoce (de tu música o ya buscada), el título y cuántas veces. */
@Composable
private fun FilaPista(n: Int, p: Spotify.Pista, derecha: String, alTocar: () -> Unit) {
    val c = remember(p) { Spotify.conocida(p) }
    Row(
        Modifier.fillMaxWidth().entrada(8.dp).pulsable(hundir = 0.98f, alTocar = alTocar).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("$n", style = titulo(16, A.Tenue), modifier = Modifier.width(28.dp).padding(start = 4.dp))
        Portada(c, Modifier.size(48.dp), lado = 96, forma = esquinas(12))
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(p.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.artista, style = cuerpo(13, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(derecha, style = cuerpo(13, A.Suave), modifier = Modifier.padding(end = 6.dp))
    }
}

/** La pastilla de abajo mientras se lee o se busca: qué, cuánto lleva y su barra (o una que corre, si no se sabe cuánto falta). */
@Composable
private fun PildoraTarea(t: Spotify.Tarea) {
    Column(
        Modifier.widthIn(max = 520.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Color(0xF2222226))
            .padding(horizontal = 18.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ecualizador(Modifier.size(width = 14.dp, height = 14.dp), A.VerdeVivo)
            Text(t.que, style = cuerpo(14, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
            if (t.total > 0) Text("${t.hechas} de ${t.total}", style = cuerpo(13, A.Suave))
        }
        BoxWithConstraints(Modifier.padding(top = 10.dp).fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
            if (t.total > 0) {
                Box(Modifier.fillMaxWidth((t.hechas.toFloat() / t.total).coerceIn(0.02f, 1f)).fillMaxHeight().clip(CircleShape).background(A.VerdeVivo))
            } else {
                val ancho = maxWidth
                val x by rememberInfiniteTransition(label = "corre").animateFloat(
                    -0.35f, 1f, infiniteRepeatable(tween(1100, easing = LinearEasing), RepeatMode.Restart), label = "x",
                )
                Box(Modifier.offset(x = ancho * x).width(ancho * 0.35f).fillMaxHeight().clip(CircleShape).background(A.VerdeVivo))
            }
        }
    }
}
