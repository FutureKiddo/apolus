// «Tus gustos» (en Tú): lo que Apolus sabe que te gusta y de dónde lo sabe. Arriba, traer tu Wrapped de Spotify o tu
// Recap de YouTube Music de sus capturas (se leen en tu aparato); debajo, tus artistas con su escena (los vecinos que
// salen en tus mezclas y al acabarse una lista), las canciones que te definen y tus ondas. Con cuenta, va a todos tus
// aparatos.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.ArtistasFavoritos
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Gustos
import com.nocheconfy.apolus.datos.Mezclas
import com.nocheconfy.apolus.datos.Traer
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.leerTexto
import com.nocheconfy.apolus.plataforma.prepararLector
import com.nocheconfy.apolus.plataforma.rememberElegirImagenes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream

/** Lo leído de tus capturas (se queda si sales de la página y vuelves, hasta que lo guardas o lo descartas). */
object GustosEstado {
    /** cuántas capturas van leídas de cuántas (null: no se está leyendo) */
    var leyendo by mutableStateOf<Pair<Int, Int>?>(null)
    /** buscando cada artista en YouTube Music */
    var comprobando by mutableStateOf(false)
    var leidos by mutableStateOf<Gustos.Leidos?>(null)
    /** lo que has desmarcado (artistas por su nombre normal; canciones por su clave; ondas en minúsculas) */
    val fuera = mutableStateListOf<String>()
    var corazon by mutableStateOf(true)
    var aviso by mutableStateOf<String?>(null)
    private val capturas = ArrayList<Traer.Captura>()
    private val ambito = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun claveCancion(c: Gustos.CancionGusto) = "c|" + Biblioteca.normal(c.titulo) + "|" + Biblioteca.normal(c.artista)

    fun leer(ctx: Contexto, archivos: List<Pair<String, () -> InputStream>>) {
        if (leyendo != null || comprobando || archivos.isEmpty()) return
        leyendo = 0 to archivos.size
        aviso = null
        ambito.launch {
            var fallos = 0
            for ((k, a) in archivos.withIndex()) {
                try {
                    val bytes = a.second().use { it.readBytes() }
                    val c = leerTexto(ctx, bytes)
                    synchronized(capturas) { capturas += c }
                } catch (_: Exception) {
                    fallos++
                }
                leyendo = (k + 1) to archivos.size
            }
            val l = synchronized(capturas) { Gustos.leerCapturas(capturas.toList()) }
            leyendo = null
            if (l.vacio) {
                aviso = if (fallos == archivos.size) "No he podido leer esas capturas"
                else "No veo tus artistas ni tus canciones en esas capturas. Prueba con las de «Tus artistas más escuchados» o «Top de canciones»."
                return@launch
            }
            comprobando = true
            val bien = runCatching { Gustos.comprobar(l) }.getOrDefault(l)
            withContext(Dispatchers.Main) {
                fuera.clear()
                // sin marcar: los artistas que no salen en YouTube Music, los cortados que no se han podido completar
                // («Empire of the…», sin internet) y las canciones sin artista
                fuera += bien.dudosos.map { Biblioteca.normal(it) }
                fuera += bien.artistas.filter { it.nombre in bien.cortados }.map { Biblioteca.normal(it.nombre) }
                fuera += bien.canciones.filter { it.artista.isBlank() }.map { claveCancion(it) }
                leidos = bien
                comprobando = false
            }
        }
    }

    fun alternar(clave: String) { if (clave in fuera) fuera.remove(clave) else fuera += clave }

    fun guardar() {
        val l = leidos ?: return
        val artistas = l.artistas.filter { Biblioteca.normal(it.nombre) !in fuera }
        Gustos.anadir(
            artistas = artistas,
            canciones = l.canciones.filter { claveCancion(it) !in fuera },
            ondas = l.ondas.filter { it.lowercase() !in fuera },
            corazon = corazon,
        )
        // las fotos que ya se saben, a los corazones (las demás las busca Gustos)
        if (corazon) for (a in artistas) FotosArtistas.fotos[Biblioteca.normal(a.nombre)]?.let { (url, foto) ->
            ArtistasFavoritos.actualizar(a.nombre, url, foto)
        }
        olvidar()
    }

    fun olvidar() {
        synchronized(capturas) { capturas.clear() }
        leidos = null
        fuera.clear()
        aviso = null
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GustosPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    val e = GustosEstado
    val declarados by Gustos.declarados.collectAsState()
    val vecindad by Gustos.vecindad.collectAsState()
    val corazones by ArtistasFavoritos.datos.collectAsState()
    val ondas by Mezclas.ondas.collectAsState()
    val perfil by com.nocheconfy.apolus.amigos.Amigos.perfil.collectAsState()
    val elegir = rememberElegirImagenes { archivos -> e.leer(ctx, archivos) }
    LaunchedEffect(Unit) {
        prepararLector(ctx)
        FotosArtistas.iniciar(ctx)
        // la escena de tus artistas, si aún no se sabe (no a la vez que se buscan tus capturas: a YouTube no se le
        // pide todo junto)
        launch(Dispatchers.IO) {
            snapshotFlow { e.leyendo != null || e.comprobando }.first { !it }
            runCatching { Gustos.completarVecinos() }
        }
    }
    // tus artistas (se calcula por detrás: mira todo lo escuchado)
    val artistas by produceState(emptyList<Triple<String, Double, List<String>>>(), declarados, vecindad, corazones) {
        value = withContext(Dispatchers.Default) {
            Gustos.ranking().take(24).map { (n, p) -> Triple(n, p, Gustos.vecinosDe(n).take(5).map { it.first }) }
        }
    }
    val declaradosPorNombre = declarados.artistas.associateBy { Biblioteca.normal(it.nombre) }
    val conCorazon = corazones.map { Biblioteca.normal(it.nombre) }.toSet()

    LazyColumn(Modifier.fillMaxSize().anchoLectura(980.dp), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = RellenoAbajo)) {
        item(key = "cabecera") {
            Column(Modifier.statusBarsPadding().padding(top = 14.dp)) {
                BotonIcono(Ic.Atras, "Volver") { nav.pila.removeAt(nav.pila.lastIndex) }
                Text("Tus gustos", style = titulo(40), modifier = Modifier.padding(top = 20.dp))
                Text(
                    "Lo que sé que te gusta. Con esto hago tus mezclas y Descubrimiento, y elijo lo que suena cuando se acaba una lista: " +
                        "de lo de Milo J sigue lo de su escena, no cualquier cosa.",
                    style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 10.dp),
                )
                Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(if (perfil != null) Ic.Nube else Ic.Movil, null, Modifier.size(15.dp), tint = A.Tenue)
                    Text(
                        if (perfil != null) "Va con tu cuenta: lo mismo en todos tus aparatos" else "Solo en este aparato (con una cuenta, en todos)",
                        style = cuerpo(13, A.Tenue), modifier = Modifier.padding(start = 7.dp),
                    )
                }
            }
        }

        // traer tu Wrapped
        item(key = "traer") {
            Column(
                Modifier.padding(top = 24.dp).fillMaxWidth().clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2A2236), Color(0xFF1A2A2A), Color(0xFF141416))))
                    .padding(20.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(Brush.linearGradient(listOf(Color(0xFF1ED760), Color(0xFFFF3B4E)))),
                        contentAlignment = Alignment.Center) { Icon(Ic.Chispa, null, Modifier.size(22.dp), tint = Color.White) }
                    Column(Modifier.padding(start = 14.dp).weight(1f)) {
                        Text("Trae tu Wrapped o tu Recap", style = titulo(20))
                        Text("Spotify, YouTube Music, Apple Music…", style = cuerpo(13, A.Suave))
                    }
                }
                Text(
                    "Haz capturas de tus artistas, tus canciones y tu género del año y elígelas aquí. Se leen en tu aparato y no se suben a ningún sitio.",
                    style = cuerpo(14, A.Suave), modifier = Modifier.padding(top = 14.dp),
                )
                val leyendo = e.leyendo
                Box(Modifier.padding(top = 16.dp)) {
                    when {
                        leyendo != null -> Text("Leyendo ${leyendo.first} de ${leyendo.second}…", style = cuerpo(15, A.Texto, FontWeight.SemiBold))
                        e.comprobando -> Text("Buscando cada artista…", style = cuerpo(15, A.Texto, FontWeight.SemiBold))
                        else -> BotonPastilla(if (e.leidos == null) "Elegir capturas" else "Añadir más capturas", Ic.Importar) { elegir() }
                    }
                }
                e.aviso?.let { Text(it, style = cuerpo(13, A.Rosa), modifier = Modifier.padding(top = 10.dp)) }
            }
        }

        // lo encontrado en tus capturas
        e.leidos?.let { l ->
            item(key = "encontrado") {
                Column(Modifier.padding(top = 14.dp).fillMaxWidth().vidrio(RoundedCornerShape(26.dp)).padding(18.dp)) {
                    Text("He encontrado", style = titulo(22))
                    Text("Toca lo que no quieras guardar.", style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
                    if (l.artistas.isNotEmpty()) {
                        Rotulo("Artistas")
                        for (a in l.artistas) {
                            val k = Biblioteca.normal(a.nombre)
                            val dudoso = a.nombre in l.dudosos
                            val corto = a.nombre in l.cortados
                            FilaMarcable(k !in e.fuera, if (corto) a.nombre + "…" else a.nombre,
                                when { dudoso -> "No lo encuentro en YouTube Music"; corto -> "Cortado en la captura: no sé cómo sigue"; else -> a.fuente },
                                imagen = { m -> FotoGusto(a.nombre, m) }) { e.alternar(k) }
                        }
                    }
                    if (l.canciones.isNotEmpty()) {
                        Rotulo("Canciones")
                        for (c in l.canciones) {
                            val k = GustosEstado.claveCancion(c)
                            FilaMarcable(k !in e.fuera, c.titulo, c.artista.ifBlank { "No sé de quién es" }) { e.alternar(k) }
                        }
                    }
                    if (l.ondas.isNotEmpty()) {
                        Rotulo("Género")
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            for (o in l.ondas) {
                                val si = o.lowercase() !in e.fuera
                                Pastilla(o, si) { e.alternar(o.lowercase()) }
                            }
                        }
                    }
                    Row(
                        Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).pulsable(hundir = 0.98f) { e.corazon = !e.corazon }
                            .background(A.VidrioFuerte).padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (e.corazon) Ic.Corazon else Ic.CorazonLinea, null, Modifier.size(18.dp), tint = if (e.corazon) Color(0xFFE5486A) else A.Tenue)
                        Text("Ponerles corazón a los artistas (salen en tu Biblioteca)", style = cuerpo(14, A.Texto), modifier = Modifier.padding(start = 10.dp))
                    }
                    Row(Modifier.padding(top = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BotonPastilla("Guardar", Ic.Hecho) { e.guardar() }
                        BotonPastilla("Descartar", blanco = false) { e.olvidar() }
                    }
                }
            }
        }

        // tus artistas
        if (artistas.isNotEmpty()) {
            item(key = "artistas-titulo") { Seccion("Tus artistas", "De más a menos. Debajo, su escena: lo que suena con ellos.") }
            items(artistas, key = { "a|" + Biblioteca.normal(it.first) }) { (nombre, peso, escena) ->
                val k = Biblioteca.normal(nombre)
                val dicho = declaradosPorNombre[k]
                val de = when {
                    dicho != null && dicho.fuente.isNotBlank() -> dicho.fuente
                    dicho != null -> "Lo has dicho tú"
                    k in conCorazon -> "Con corazón"
                    else -> "Lo escuchas"
                }
                FilaArtistaGusto(nombre, de, peso, escena, quitar = if (dicho != null) ({ Gustos.quitarArtista(nombre) }) else null)
            }
        }

        // las canciones que te definen
        if (declarados.canciones.isNotEmpty()) {
            item(key = "canciones-titulo") { Seccion("Canciones que te definen", "Salen de tu Wrapped: con ellas empiezan tus Descubrimientos.") }
            items(declarados.canciones, key = { "c|" + Biblioteca.normal(it.titulo) + "|" + Biblioteca.normal(it.artista) }) { c ->
                Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(A.VidrioFuerte), contentAlignment = Alignment.Center) {
                        Icon(Ic.Nota, null, Modifier.size(20.dp), tint = A.Suave)
                    }
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(c.titulo, style = cuerpo(15, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOf(c.artista, c.fuente).filter { it.isNotBlank() }.joinToString(" · "), style = cuerpo(13, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BotonIcono(Ic.Cerrar, "Quitar", tam = 36.dp, iconoTam = 16.dp, fondo = Color.Transparent, color = A.Tenue) { Gustos.quitarCancion(c) }
                }
            }
        }

        // tus ondas
        item(key = "ondas") {
            Seccion("Tus ondas", "Los géneros de tus mezclas.")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in ondas) Pastilla(o, true) { nav.abrir(Pagina.Ondas) }
                Pastilla(if (ondas.isEmpty()) "Elegir géneros" else "Cambiar", false) { nav.abrir(Pagina.Ondas) }
            }
        }
    }
}

@Composable
private fun Seccion(titulo: String, detalle: String) {
    Column(Modifier.padding(top = 30.dp, bottom = 8.dp)) {
        Text(titulo, style = titulo(24))
        Text(detalle, style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 2.dp))
    }
}

@Composable
private fun Rotulo(texto: String) {
    Text(texto, style = cuerpo(13, A.Rotulo, FontWeight.SemiBold), modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

/** La foto de un artista: la de YouTube Music si se sabe (se pide), si no la de su canción en tu música o su inicial. */
@Composable
private fun FotoGusto(nombre: String, modifier: Modifier) {
    val k = Biblioteca.normal(nombre)
    val corazon = ArtistasFavoritos.datos.collectAsState().value.firstOrNull { Biblioteca.normal(it.nombre) == k }?.foto
    LaunchedEffect(k) { if (corazon == null) FotosArtistas.pedir(nombre, exacto = true) }
    FotoArtista(nombre, corazon ?: FotosArtistas.fotos[k]?.second, modifier)
}

/** Una fila que se marca o desmarca al tocarla (lo encontrado en tus capturas). */
@Composable
private fun FilaMarcable(si: Boolean, titulo: String, detalle: String, imagen: (@Composable (Modifier) -> Unit)? = null, alTocar: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).pulsable(hundir = 0.98f, alTocar = alTocar).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (imagen != null) imagen(Modifier.size(40.dp)) else Box(Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).background(A.VidrioFuerte),
            contentAlignment = Alignment.Center) { Icon(Ic.Nota, null, Modifier.size(18.dp), tint = A.Suave) }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(titulo, style = cuerpo(15, if (si) A.Texto else A.Tenue, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (detalle.isNotBlank()) Text(detalle, style = cuerpo(12, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(if (si) A.Acento else A.VidrioFuerte),
            contentAlignment = Alignment.Center,
        ) { if (si) Icon(Ic.Hecho, null, Modifier.size(15.dp), tint = A.SobreAcento) }
    }
}

/** Uno de tus artistas: su foto, de dónde lo sé, cuánto te gusta (la rayita) y su escena; los que has dicho tú se pueden quitar. */
@Composable
private fun FilaArtistaGusto(nombre: String, de: String, peso: Double, escena: List<String>, quitar: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp).entrada(8.dp), verticalAlignment = Alignment.CenterVertically) {
        FotoGusto(nombre, Modifier.size(52.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(nombre, style = cuerpo(16, A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Box(Modifier.width(46.dp).height(4.dp).clip(CircleShape).background(A.VidrioFuerte)) {
                    Box(Modifier.fillMaxWidth(peso.toFloat().coerceIn(0.08f, 1f)).height(4.dp).clip(CircleShape).background(A.Acento))
                }
            }
            Text(de, style = cuerpo(12, A.Tenue), maxLines = 1, overflow = TextOverflow.Ellipsis)
            AnimatedVisibility(escena.isNotEmpty()) {
                Text("Con " + escena.joinToString(", "), style = cuerpo(12, A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp))
            }
        }
        if (quitar != null) BotonIcono(Ic.Cerrar, "Quitar", tam = 36.dp, iconoTam = 16.dp, fondo = Color.Transparent, color = A.Tenue, alTocar = quitar)
    }
}
