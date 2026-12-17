// «Desde capturas» (0.22): traer una lista de una app que no deja leerla con el enlace (Amazon Music, Apple Music,
// Deezer, Tidal…). Haces capturas de la lista, Apolus lee los títulos y los artistas en tu aparato (no se sube nada:
// ML Kit en el móvil, el lector de Windows en el PC), te la enseña para que quites lo que sobre y le pongas nombre, y
// la trae como una de Spotify: buscando cada canción y viéndola entrar en «Traer una lista».
package com.nocheconfy.apolus.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Spotify
import com.nocheconfy.apolus.datos.Traer
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.leerTexto
import com.nocheconfy.apolus.plataforma.prepararLector
import com.nocheconfy.apolus.plataforma.rememberElegirImagenes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.InputStream

/** Lo leído de tus capturas (se queda si sales de la página y vuelves, hasta que la traes o empiezas de nuevo). */
object CapturasEstado {
    /** de qué app viene: la del enlace que pegaste (Amazon Music…) o la que pone en las capturas */
    var servicio by mutableStateOf<Traer.Servicio?>(null)
    var nombre by mutableStateOf("")
    /** el nombre lo has cambiado tú: ya no se pone el que sale de las capturas */
    var nombreTuyo = false
    val pistas = mutableStateListOf<Spotify.Pista>()
    /** cuántas capturas van leídas de cuántas (null: no se está leyendo) */
    var leyendo by mutableStateOf<Pair<Int, Int>?>(null)
    var leidas by mutableIntStateOf(0)
    /** lo que no se ha podido leer */
    var aviso by mutableStateOf<String?>(null)

    private val capturas = ArrayList<Traer.Captura>()
    /** las que has quitado (por su clave): al añadir más capturas no vuelven */
    private val quitadas = HashSet<String>()
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun leer(ctx: Contexto, archivos: List<Pair<String, () -> InputStream>>) {
        if (leyendo != null || archivos.isEmpty()) return
        leyendo = 0 to archivos.size
        aviso = null
        ambito.launch {
            var fallos = 0
            var ultimo: String? = null
            for ((k, a) in archivos.withIndex()) {
                try {
                    val bytes = a.second().use { it.readBytes() }
                    val c = leerTexto(ctx, bytes)
                    synchronized(capturas) { capturas += c }
                } catch (e: Exception) {
                    fallos++
                    ultimo = e.message
                }
                leyendo = (k + 1) to archivos.size
            }
            val l = synchronized(capturas) { Traer.leerCapturas(capturas.toList()) }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                pistas.clear()
                pistas.addAll(l.pistas.filter { it.clave !in quitadas })
                if (!nombreTuyo && l.nombre != null) nombre = l.nombre
                if (l.servicio != null && (servicio == null || servicio == Traer.Servicio.Capturas)) servicio = l.servicio
                leidas += archivos.size - fallos
                aviso = when {
                    fallos == 0 -> null
                    fallos == archivos.size -> ultimo ?: "No he podido leer esas capturas"
                    else -> "No he podido leer ${if (fallos == 1) "una captura" else "$fallos capturas"}"
                }
                leyendo = null
            }
        }
    }

    fun quitar(p: Spotify.Pista) {
        quitadas += p.clave
        pistas.remove(p)
    }

    fun olvidar() {
        synchronized(capturas) { capturas.clear() }
        quitadas.clear()
        pistas.clear()
        nombre = ""
        nombreTuyo = false
        servicio = null
        leidas = 0
        aviso = null
    }
}

@Composable
fun CapturasPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    val e = CapturasEstado
    val imp by Spotify.importacion.collectAsState()
    val elegir = rememberElegirImagenes { archivos -> e.leer(ctx, archivos) }
    LaunchedEffect(Unit) { prepararLector(ctx) }
    val app = e.servicio?.takeIf { it != Traer.Servicio.Capturas }
    val leyendo = e.leyendo
    val hayLista = e.pistas.isNotEmpty()

    fun traer() {
        if (e.pistas.isEmpty() || Spotify.importacion.value?.enMarcha == true) return
        val nombre = e.nombre.trim().ifBlank { if (app != null) "Lista de ${app.nombre}" else "Lista traída" }
        Spotify.traerPistas(ctx, nombre, e.servicio ?: Traer.Servicio.Capturas, e.pistas.toList()) { _, dicho ->
            if (nav.pila.lastOrNull() != Pagina.Importar) Avisos.decir(dicho)
        }
        e.olvidar()
        // a verla entrar: «Traer una lista» (si se vino de allí, se vuelve; si no, se abre)
        if (nav.pila.lastOrNull() == Pagina.Capturas) nav.pila.removeAt(nav.pila.lastIndex)
        if (nav.pila.lastOrNull() != Pagina.Importar) nav.abrir(Pagina.Importar)
    }

    Box(Modifier.fillMaxSize()) {
        PaginaAjuste(nav, "Desde capturas") {
            item {
                Text(
                    (if (app != null && !app.porEnlace) "${app.nombre} no deja leer sus listas con el enlace, así que tráela desde capturas. "
                    else "Para las apps que no dejan leer sus listas con el enlace, como Amazon Music. ") +
                        "Apolus lee los títulos en tu ${Dispositivo.nombre}: no se sube nada.",
                    style = cuerpo(15, A.Suave), modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 14.dp),
                )
            }
            when {
                leyendo != null -> item { Leyendo(leyendo.first, leyendo.second) }
                !hayLista -> {
                    if (e.leidas > 0) item {
                        Vacio("No he encontrado canciones en esas capturas. Que se vean bien los títulos y los artistas de la lista")
                    }
                    item { PasosCapturas(app, elegir) }
                }
                else -> {
                    seccion("La lista", buildString {
                        append(if (app != null) app.kicker else "De tus capturas")
                        append(" · ${cuantas(e.pistas.size)}")
                        if (e.leidas > 0) append(" · ${if (e.leidas == 1) "1 captura" else "${e.leidas} capturas"}")
                    })
                    item { CampoNombre(e.nombre) { e.nombre = it; e.nombreTuyo = true } }
                    item {
                        Row(Modifier.padding(top = 12.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            BotonPastilla("Añadir capturas", Ic.Camara, blanco = false) { elegir() }
                            BotonPastilla("Borrar", Ic.Papelera, blanco = false) { e.olvidar() }
                        }
                    }
                    item {
                        Text("Quita lo que no sea una canción de la lista (lo que sonaba, un botón…).", style = cuerpo(13, A.Tenue),
                            modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 8.dp))
                    }
                    itemsIndexed(e.pistas, key = { _, p -> p.clave }) { i, p -> FilaPista(i + 1, p) { e.quitar(p) } }
                    item { Box(Modifier.height(84.dp)) }
                }
            }
            e.aviso?.let { a -> item { Text(a, style = cuerpo(13, A.Rosa), modifier = Modifier.padding(start = 6.dp, top = 12.dp)) } }
        }
        // abajo: traerla
        if (hayLista && leyendo == null) {
            val ocupada = imp?.enMarcha == true
            // sobre un velo del fondo, para que la lista no se lea por debajo
            val fondo = LocalFondo.current
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(0f to fondo.copy(alpha = 0f), 0.3f to fondo.copy(alpha = 0.94f), 1f to fondo))
                    .padding(start = 18.dp, end = 18.dp, top = 26.dp, bottom = RellenoAbajo),
                contentAlignment = Alignment.Center,
            ) {
                BotonPastilla(
                    if (ocupada) "Espera a que acabe la otra" else "Traer ${cuantas(e.pistas.size)}", Ic.Importar, blanco = !ocupada,
                    modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(),
                ) { traer() }
            }
        }
    }
}

/** Cómo hacerlo, en tres pasos, y el botón para elegir las capturas. */
@Composable
private fun PasosCapturas(app: Traer.Servicio?, elegir: () -> Unit) {
    Tarjeta(Modifier.entrada()) {
        Paso(1, "Abre la lista", "En ${app?.nombre ?: "Amazon Music (o la app que sea)"}, con sus canciones a la vista.", A.Acento)
        Paso(
            2, "Haz capturas",
            if (Dispositivo.nombre == "PC") "Con Windows + Mayús + S, bajando poco a poco hasta el final (que se solapen no importa)."
            else "Una, baja un poco, otra… hasta el final (que se solapen no importa). O una captura larga, si tu móvil la hace.",
            A.Acento,
        )
        Paso(3, "Elígelas aquí", "Apolus lee los títulos y los artistas y te enseña la lista antes de traerla.", A.Acento)
        Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 12.dp)) {
            BotonPastilla("Elegir capturas", Ic.Camara) { elegir() }
        }
    }
}

/** Mientras lee: la captura por la que va y una barra. */
@Composable
private fun Leyendo(hechas: Int, total: Int) {
    val parte by animateFloatAsState(if (total > 0) hechas.toFloat() / total else 0f, tween(320, easing = Salida), label = "leyendo")
    Column(Modifier.fillMaxWidth().entrada().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(22.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ecualizador(Modifier.size(15.dp), A.Acento)
            Text(
                if (total == 1) "Leyendo la captura…" else "Leyendo la captura ${minOf(hechas + 1, total)} de $total…",
                style = cuerpo(16, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 10.dp),
            )
        }
        Box(Modifier.padding(top = 14.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(A.VidrioFuerte)) {
            Box(Modifier.fillMaxWidth(parte.coerceIn(0.03f, 1f)).height(6.dp).clip(CircleShape).background(A.Acento))
        }
    }
}

/** El nombre de la lista (el que sale de las capturas, o el tuyo). */
@Composable
private fun CampoNombre(nombre: String, alCambiar: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(20.dp)).background(Bloque).padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Pincel, null, Modifier.size(17.dp), tint = A.Tenue)
        Box(Modifier.weight(1f).padding(start = 12.dp)) {
            if (nombre.isEmpty()) Text("Nombre de la lista", style = cuerpo(16, A.Tenue))
            BasicTextField(
                nombre, alCambiar, Modifier.fillMaxWidth(), singleLine = true,
                textStyle = cuerpo(16, A.Texto, FontWeight.SemiBold), cursorBrush = SolidColor(A.Texto),
            )
        }
    }
}

/** Una canción leída: su número, el título, el artista y una X para quitarla. */
@Composable
private fun FilaPista(n: Int, p: Spotify.Pista, alQuitar: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$n", style = cuerpo(13, A.Tenue, FontWeight.SemiBold), modifier = Modifier.width(30.dp))
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(p.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(p.artista.ifBlank { "Sin artista (se busca por el título)" }, style = cuerpo(13, if (p.artista.isBlank()) A.Tenue else A.Suave),
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BotonIcono(Ic.Cerrar, "Quitar", tam = 32.dp, iconoTam = 13.dp, fondo = Color.White.copy(alpha = 0.06f)) { alQuitar() }
    }
}
