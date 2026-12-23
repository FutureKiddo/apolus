// Ajustes de Apolus en el PC: las mismas páginas que en el móvil (sacadas de app/.../ui/Ajustes.kt) menos lo que solo
// existe allí (Audio Lab con los efectos de Android, el icono de la pantalla de inicio, los auriculares, el Bluetooth y
// Vaitor), más lo del PC: la carpeta de tu música y el volumen de Apolus.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Copia
import com.nocheconfy.apolus.datos.Descargas
import com.nocheconfy.apolus.datos.Escaner
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.IconoApolus
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.red.Red
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

enum class SubAjuste(val nombre: String) {
    Transicion("Transición"), Reproduccion("Reproducción"), EnReproduccion("En reproducción"),
    Comportamiento("Comportamiento de la app"), Personalizacion("Personalización"), Almacenamiento("Almacenamiento"),
    AcercaDe("Acerca de Apolus"),
    // no están en el PC (se quedan para que el código compartido sea el mismo)
    AudioLab("Audio Lab"), Dispositivos("Dispositivos"),
    // en el PC: «Comprobar la conexión» (Comportamiento › Internet)
    Conexiones("Conexión"),
}

@Composable
fun AjustePantalla(sub: SubAjuste, nav: Navegacion) = when (sub) {
    SubAjuste.Transicion -> TransicionPantalla(nav)
    SubAjuste.Reproduccion, SubAjuste.AudioLab -> ReproduccionPantalla(nav)
    SubAjuste.EnReproduccion -> EnReproduccionPantalla(nav)
    SubAjuste.Comportamiento -> ComportamientoPantalla(nav)
    SubAjuste.Personalizacion -> PersonalizacionPantalla(nav)
    SubAjuste.Almacenamiento -> AlmacenamientoPantalla(nav)
    SubAjuste.Conexiones -> ConexionPantalla(nav)
    SubAjuste.Dispositivos -> DispositivosPantalla(nav)
    SubAjuste.AcercaDe -> AcercaDePantalla(nav)
}

private data class Entrada(val titulo: String, val sub: SubAjuste)

private val INDICE = listOf(
    Entrada("Fundido al pausar y seguir", SubAjuste.Transicion), Entrada("Recordar la última canción", SubAjuste.Reproduccion),
    Entrada("Mezclar una con la siguiente (crossfade)", SubAjuste.Transicion), Entrada("Respetar los discos", SubAjuste.Transicion),
    Entrada("Mantener el aleatorio", SubAjuste.Reproduccion), Entrada("Pasar a la siguiente si falla", SubAjuste.Reproduccion),
    Entrada("Insignia de formato", SubAjuste.EnReproduccion), Entrada("Fondo del color de la portada", SubAjuste.EnReproduccion),
    Entrada("Personalizar la letra", SubAjuste.EnReproduccion), Entrada("Tamaño de la letra", SubAjuste.EnReproduccion),
    Entrada("Letras tintadas", SubAjuste.EnReproduccion), Entrada("Profundidad", SubAjuste.EnReproduccion),
    Entrada("Carpeta de música", SubAjuste.Comportamiento), Entrada("Duración mínima de una canción", SubAjuste.Comportamiento),
    Entrada("Calidad del audio de internet", SubAjuste.Comportamiento), Entrada("Buscar letras por internet", SubAjuste.Comportamiento),
    Entrada("Registrar lo que escuchas", SubAjuste.Comportamiento), Entrada("Icono", SubAjuste.Personalizacion), Entrada("Acento", SubAjuste.Personalizacion),
    Entrada("Bordes de portada", SubAjuste.Personalizacion), Entrada("Estilos del reproductor", SubAjuste.Personalizacion),
    Entrada("Etiqueta del disco", SubAjuste.Personalizacion), Entrada("Cristal esmerilado", SubAjuste.Personalizacion),
    Entrada("Gestos", SubAjuste.Personalizacion), Entrada("Marcas de descargada y en tu disco", SubAjuste.Personalizacion),
    Entrada("Etiqueta IA (música hecha con inteligencia artificial)", SubAjuste.Personalizacion), Entrada("Temas de temporada (Navidad)", SubAjuste.Personalizacion), Entrada("Recorrido por Apolus", SubAjuste.AcercaDe), Entrada("Tu Odisea (tu año en música, como un Wrapped)", SubAjuste.AcercaDe), Entrada("Canciones guardadas", SubAjuste.Almacenamiento),
    Entrada("Dispositivos", SubAjuste.Dispositivos), Entrada("Comprobar la conexión (instituto, trabajo, proxy)", SubAjuste.Conexiones),
    Entrada("Borrar letras guardadas", SubAjuste.Almacenamiento), Entrada("Versión", SubAjuste.AcercaDe),
)

/** El icono de Apolus, en su cuadrado negro. */
@Composable
fun IconoApp(clave: String, lado: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(lado).clip(RoundedCornerShape(lado * 0.28f)).background(Color.Black), contentAlignment = Alignment.Center) {
        IconoApolus(clave, Modifier.size(lado * 1.45f))
    }
}

private fun Navegacion.a(s: SubAjuste) = abrir(Pagina.Ajuste(s))

/** Abre el selector de estilos del reproductor (necesita una canción puesta). */
private fun abrirEstilos(nav: Navegacion): Boolean {
    if (Mando.estado.value.cancion == null) return false
    nav.vista = Vista.Estilos
    nav.reproductor = true
    return true
}

private data class Reco(val icono: ImageVector, val texto: String, val sub: SubAjuste)

@Composable
fun AjustesPantalla(nav: Navegacion) {
    var busca by remember { mutableStateOf("") }
    val lista = rememberLazyListState()
    val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 190 } }
    val recos = buildList {
        if (!Op.recordar.v) add(Reco(Ic.Historial, "Recordar la última canción al cerrar Apolus", SubAjuste.Reproduccion))
        if (Preferencias.estilo == "portada") add(Reco(Ic.Disco, "Prueba el tocadiscos, con el título escrito en el disco", SubAjuste.Personalizacion))
    }.take(2)
    Box(Modifier.fillMaxSize().background(LocalFondo.current)) {
        LazyColumn(Modifier.anchoLectura(860.dp), state = lista, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = RellenoAbajo)) {
            item {
                Column(Modifier.statusBarsPadding().padding(top = 14.dp, bottom = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (nav.pila.isNotEmpty()) BotonAtras(nav)
                        Spacer(Modifier.weight(1f))
                        IconoApp(Op.icono.v, 46.dp)
                    }
                    Text("Ajustes", style = titulo(40), modifier = Modifier.padding(top = 10.dp, start = 2.dp))
                }
            }
            item { Buscador(busca, { busca = it }, "Buscar ajustes") }
            if (busca.isNotBlank()) {
                val q = Biblioteca.normal(busca)
                val hay = INDICE.filter { Biblioteca.normal(it.titulo).contains(q) || Biblioteca.normal(it.sub.nombre).contains(q) }
                item { Spacer(Modifier.height(16.dp)) }
                if (hay.isEmpty()) item { Vacio("Ningún ajuste se llama así") }
                else item {
                    Tarjeta {
                        for (e in hay) FilaIr(null, A.Texto, e.titulo, "Ajustes › ${e.sub.nombre}") { busca = ""; nav.a(e.sub) }
                    }
                }
            } else {
                if (recos.isNotEmpty()) item {
                    Column(Modifier.padding(top = 18.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(vertical = 8.dp)) {
                        Text("Recomendado para ti", style = cuerpo(13, A.Suave), modifier = Modifier.padding(start = 20.dp, top = 8.dp, bottom = 4.dp))
                        recos.forEachIndexed { i, r ->
                            Row(
                                Modifier.fillMaxWidth().clickable { nav.a(r.sub) }.padding(horizontal = 18.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(Modifier.size(44.dp).clip(CircleShape).background(BloqueClaro), contentAlignment = Alignment.Center) {
                                    Icon(r.icono, null, Modifier.size(21.dp), tint = A.Texto)
                                }
                                Column(Modifier.padding(start = 16.dp)) {
                                    Text(r.texto, style = cuerpo(16, A.Texto, FontWeight.SemiBold))
                                    Text("Ajustes › ${r.sub.nombre}", style = cuerpo(13, A.Tenue))
                                }
                            }
                            if (i < recos.lastIndex) Box(Modifier.padding(start = 78.dp, end = 18.dp).fillMaxWidth().height(1.dp).background(A.Linea))
                        }
                    }
                }
                item { TarjetaEstilos(nav) }
                item { Box(Modifier.padding(vertical = 18.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f))) }
                val apartados = listOf(
                    Triple(Ic.PlayR, A.Naranja, SubAjuste.Reproduccion) to "Reproducción",
                    Triple(Ic.Letra, A.Violeta, SubAjuste.EnReproduccion) to "En reproducción",
                    Triple(Ic.Ajustes, A.Azul, SubAjuste.Comportamiento) to "Comportamiento de la app",
                    Triple(Ic.Paleta, A.Fucsia, SubAjuste.Personalizacion) to "Personalización",
                    Triple(Ic.Carpeta, A.Amarillo, SubAjuste.Almacenamiento) to "Almacenamiento",
                    Triple(Ic.Pc, A.Turquesa, SubAjuste.Dispositivos) to "Dispositivos",
                    Triple(Ic.Info, A.Celeste, SubAjuste.AcercaDe) to "Acerca de Apolus",
                )
                items(apartados) { (t, nombre) ->
                    Row(
                        Modifier.padding(bottom = 10.dp).fillMaxWidth().height(66.dp).clip(RoundedCornerShape(24.dp)).background(Bloque)
                            .clickable { nav.a(t.third) }.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconoFila(t.first, t.second)
                        Text(nombre, style = cuerpo(17, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 14.dp).weight(1f))
                        Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
                    }
                }
            }
        }
        BarraPlegada(nav, "Ajustes", plegada)
    }
}

/** La tarjeta grande de la portada de Ajustes: los estilos del reproductor, con un tocadiscos dibujado. */
@Composable
private fun TarjetaEstilos(nav: Navegacion) {
    val estado by Mando.estado.collectAsState()
    val c = estado.cancion
    val nombre = ESTILOS.firstOrNull { it.first == Preferencias.estilo }?.second ?: "Portada"
    Row(
        Modifier.padding(top = 12.dp).fillMaxWidth().height(124.dp).clip(RoundedCornerShape(28.dp)).background(Bloque)
            .clickable { if (!abrirEstilos(nav)) nav.a(SubAjuste.Personalizacion) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // un disco que asoma por la izquierda, con su portada y su brazo
        Box(Modifier.width(140.dp).fillMaxHeight()) {
            Canvas(Modifier.offset(x = (-22).dp, y = 8.dp).size(108.dp)) {
                drawCircle(Color(0xFF0B0B0D))
                var r = size.minDimension / 2 - 3f
                while (r > size.minDimension * 0.24f) { drawCircle(Color.White.copy(alpha = 0.06f), r, style = Stroke(1.4f)); r -= 6f }
                drawCircle(Color.White.copy(alpha = 0.1f), size.minDimension / 2 - 1f, style = Stroke(1.5f))
            }
            if (c != null) Portada(c, Modifier.offset(x = 10.dp, y = 40.dp).size(44.dp), lado = 128, forma = CircleShape)
            else Box(Modifier.offset(x = 10.dp, y = 40.dp).size(44.dp).clip(CircleShape).background(degradado(3)))
            Canvas(Modifier.fillMaxSize()) {
                val g = 3f * density
                val p = Offset(108 * density, 18 * density)
                drawCircle(Color(0xFF3A3A40), 7 * density, p)
                drawLine(Color(0xFFBDBDC4), p, Offset(80 * density, 88 * density), strokeWidth = g,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawRoundRect(Color(0xFF2E2E33), Offset(73 * density, 84 * density), Size(14 * density, 22 * density), CornerRadius(3 * density))
            }
        }
        Column(Modifier.weight(1f).padding(end = 18.dp)) {
            Text("Estilos del reproductor", style = titulo(22))
            Text(if (c != null) "Ahora: $nombre · toca para verlos en vivo" else "Ahora: $nombre", style = cuerpo(13, A.Suave),
                modifier = Modifier.padding(top = 4.dp))
        }
    }
}

private fun segundos(ms: Float) = "%.1f s".format(ms / 1000f).replace('.', ',')

@Composable
private fun TransicionPantalla(nav: Navegacion) {
    PaginaAjuste(nav, "Transición") {
        seccion("Entre canción y canción")
        item {
            Tarjeta {
                FilaSi(Ic.Aleatorio, A.Violeta, "Mezclar una con la siguiente",
                    "La que acaba baja mientras la siguiente sube, sin el silencio que suele haber al final y al principio", op = Op.cruce)
                FilaDeslizador("Duración de la mezcla", segundos(Op.cruceMs.v), Op.cruceMs.v, 1000f, 10000f, "1 s", "10 s", paso = 500f,
                    habilitado = Op.cruce.v) { Op.cruceMs.poner(it) }
                FilaSi(Ic.Disco, A.Amarillo, "Respetar los discos",
                    "Dos canciones seguidas de un mismo disco no se mezclan: van una detrás de otra, como en el disco",
                    op = Op.cruceDiscos, habilitada = Op.cruce.v)
            }
        }
        item {
            Text(if (Op.cruce.v) "Cuando cambias tú de canción, la nueva empieza al momento." else "Sin mezcla, van seguidas, sin hueco añadido: como en el disco.",
                style = cuerpo(13, A.Tenue), modifier = Modifier.padding(start = 6.dp, top = 12.dp))
        }
        seccion("Al pausar")
        item {
            Tarjeta {
                FilaSi(Ic.Ondas, A.Turquesa, "Fundido al pausar y seguir", "La música baja poco a poco en vez de cortarse de golpe, y al seguir sube igual",
                    op = Op.fundido)
                FilaDeslizador("Duración del fundido", segundos(Op.fundidoMs.v), Op.fundidoMs.v, 100f, 1500f, "0,1 s", "1,5 s", paso = 50f,
                    habilitado = Op.fundido.v) { Op.fundidoMs.poner(it) }
            }
        }
    }
}

@Composable
private fun ReproduccionPantalla(nav: Navegacion) {
    PaginaAjuste(nav, "Reproducción") {
        item {
            val lab by com.nocheconfy.apolus.sonido.Laboratorio.ajustes.collectAsState()
            TarjetaLab(resumenLaboratorio(lab), lab.algo, "Laboratorio de sonido", alto = 140.dp, tamNombre = 34, dibujo = { dibujoEcualizador() }) {
                nav.abrir(Pagina.Sonido)
            }
        }
        seccion("Mientras escuchas")
        item {
            Tarjeta {
                FilaSi(Ic.PlayR, A.Naranja, "Seguir en segundo plano al cerrar",
                    "La música sigue con Apolus en los iconos ocultos de la barra de tareas. Para salir del todo: clic derecho en su icono › Salir",
                    op = Op.seguirAlCerrar)
                FilaSi(Ic.Historial, A.Azul, "Recordar la última canción", "La cola y el punto donde ibas, al volver a abrir", op = Op.recordar)
                FilaSi(Ic.Aleatorio, A.Amarillo, "Mantener el aleatorio", "Al tocar otra canción, sigue en aleatorio", op = Op.mantenerAleatorio)
                FilaSi(Ic.Ola, A.Turquesa, "Reproducción automática", "Al acabar un álbum o una lista, siguen sonando canciones parecidas",
                    op = Op.seguirSonando)
                FilaSi(Ic.Volumen, A.Celeste, "Igualar el volumen", "Como Spotify: las canciones muy fuertes suenan igual que las demás (y no saturan)",
                    op = Op.igualarVolumen)
            }
        }
        seccion("Cuando una canción no se puede tocar")
        item {
            Tarjeta {
                FilaSi(Ic.Avanzar, A.Celeste, "Pasar a la siguiente", "Si un archivo está roto o se ha borrado", op = Op.saltarSiFalla)
            }
        }
        seccion("Relacionado")
        item {
            Tarjeta {
                FilaIr(Ic.Ondas, A.Turquesa, "Transición", valor = if (Op.cruce.v) "Mezcla de ${segundos(Op.cruceMs.v)}" else "Seguidas") { nav.a(SubAjuste.Transicion) }
            }
        }
    }
}

@Composable
private fun EnReproduccionPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    PaginaAjuste(nav, "En reproducción") {
        seccion("En el reproductor")
        item {
            Tarjeta {
                FilaSi(Ic.Ondas, A.Celeste, "Insignia de formato de audio", "MP3, FLAC… junto al título", op = Op.insignia)
                FilaSi(Ic.Velocidad, A.Azul, "Mostrar los kbps", "La calidad del archivo en la insignia", op = Op.kbps, habilitada = Op.insignia.v)
                FilaSi(Ic.Paleta, A.Fucsia, "Fondo del color de la portada", "Si no, gris oscuro", op = Op.fondoColor)
                FilaIr(Ic.Disco, A.Naranja, "Estilos del reproductor",
                    valor = ESTILOS.firstOrNull { it.first == Preferencias.estilo }?.second) { if (!abrirEstilos(nav)) nav.a(SubAjuste.Personalizacion) }
            }
        }
        seccion("Letras")
        item {
            Tarjeta {
                FilaIr(Ic.Pincel, A.Rosa, "Personalizar la letra", "Fondos animados, visualizador, tipo de letra, efectos, barra y borde de luz") {
                    if (Mando.estado.value.cancion == null) Avisos.decir("Pon una canción para ver los cambios en directo")
                    else { nav.vista = Vista.Letra; nav.reproductor = true; nav.personalizar = true }
                }
                FilaSi(Ic.Paleta, A.Amarillo, "Letras tintadas", "Las líneas que no suenan, del color de la portada", op = Op.letraTinte)
                FilaSi(Ic.Brillo, A.Naranja, "Resplandor", "Un brillo en la palabra que suena", op = Op.resplandor)
                FilaSi(Ic.Cuadro, A.Indigo, "Profundidad", "Las líneas lejanas, más suaves y desenfocadas", Preferencias.profundidad) {
                    Preferencias.ponerProfundidad(ctx, it)
                }
                FilaSi(Ic.Letra, A.Violeta, "Ocultar los mandos al leer", "A los 5 segundos sin mover el ratón", op = Op.inmersivo)
                FilaDeslizador("Tamaño de la letra", "${Op.tamLetra.v.toInt()}", Op.tamLetra.v, 24f, 42f, "pequeña", "grande", paso = 1f,
                    icono = Ic.Texto, color = A.Rosa) { Op.tamLetra.poner(it) }
            }
        }
        seccion("Relacionado")
        item {
            Tarjeta {
                FilaIr(Ic.Nube, A.Celeste, "De dónde salen las letras", "LyricsPlus y LRCLIB · Comportamiento de la app") { nav.a(SubAjuste.Comportamiento) }
                FilaIr(Ic.Paleta, A.Fucsia, "Personalización") { nav.a(SubAjuste.Personalizacion) }
            }
        }
    }
}

@Composable
private fun ComportamientoPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    val canciones by Biblioteca.canciones.collectAsState()
    var buscando by remember { mutableStateOf(false) }
    var borrar by remember { mutableStateOf(false) }
    PaginaAjuste(nav, "Comportamiento de la app") {
        seccion("Biblioteca")
        item {
            Tarjeta {
                val s = Op.duracionMin.v.toInt()
                FilaDeslizador("Duración mínima de una canción", if (s == 0) "Todo" else "$s s", Op.duracionMin.v, 0f, 120f, "todo", "2 min",
                    paso = 5f, icono = Ic.Nota, color = A.Turquesa) { Op.duracionMin.poner(it) }
                FilaIr(Ic.Carpeta, A.Amarillo, "Carpeta de música", Escaner.carpeta().path, flecha = false) {
                    val elegida = elegirCarpeta(Escaner.carpeta())
                    if (elegida != null && !buscando) alcance.launch {
                        Op.carpetaMusica.poner(elegida.path)
                        buscando = true
                        Biblioteca.cargar(ctx)
                        Mando.refrescar()
                        buscando = false
                        Avisos.decir("${Biblioteca.canciones.value.size} canciones")
                    }
                }
                FilaIr(Ic.Carpeta, A.Azul, if (buscando) "Buscando música…" else "Volver a buscar música", "${canciones.size} canciones",
                    flecha = false) {
                    if (!buscando) alcance.launch {
                        buscando = true
                        Biblioteca.cargar(ctx)
                        Mando.refrescar()
                        buscando = false
                        Avisos.decir("${Biblioteca.canciones.value.size} canciones")
                    }
                }
            }
        }
        item {
            Text("Los archivos más cortos (tonos, notas de voz) no salen. Tras cambiarlo, vuelve a buscar música.", style = cuerpo(13, A.Tenue),
                modifier = Modifier.padding(start = 6.dp, top = 10.dp))
        }
        if (com.nocheconfy.apolus.red.Red.disponible) {
            seccion("Internet", "YouTube Music, solo en tu versión de Apolus")
            item {
                Tarjeta {
                    val ahorro = Op.redCalidad.v == "ahorro"
                    FilaInfo(Ic.Globo, A.Rosa, "Calidad al escuchar", if (ahorro) "Ahorro: unos 64 kbps, gasta menos datos" else "Alta: Opus de unos 160 kbps")
                    Segmentado(listOf("Alta", "Ahorro"), if (ahorro) 1 else 0, Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)) {
                        Op.redCalidad.poner(if (it == 1) "ahorro" else "alta")
                    }
                }
            }
            item {
                Text("Lo que guardas en el móvil se baja siempre en calidad alta y suena sin conexión.", style = cuerpo(13, A.Tenue),
                    modifier = Modifier.padding(start = 6.dp, top = 10.dp))
            }
            item {
                Tarjeta(Modifier.padding(top = 12.dp)) {
                    FilaIr(Ic.Wifi, A.Celeste, "Comprobar la conexión", "Si en otra red (el instituto, el trabajo) no carga la música de internet") {
                        nav.a(SubAjuste.Conexiones)
                    }
                }
            }
        }
        seccion("Letras")
        item {
            Tarjeta {
                FilaSi(Ic.Nube, A.Celeste, "Buscar letras por internet", "LyricsPlus (palabra a palabra) y LRCLIB, gratis y sin cuenta", op = Op.letrasInternet)
                FilaSi(Ic.Wifi, A.Azul, "Solo con Wi-Fi", "Para no gastar datos", op = Op.letrasSoloWifi, habilitada = Op.letrasInternet.v)
            }
        }
        seccion("Privacidad", "Todo se queda en este móvil")
        item {
            Tarjeta {
                FilaSi(Ic.Historial, A.VerdeVivo, "Registrar lo que escuchas", "Para Eco, Olimpo y «Tu 2026»", op = Op.registrarEscuchas)
                FilaIr(Ic.Papelera, A.Rosa, "Borrar el historial de escuchas", "Eco, Olimpo y el tiempo escuchado vuelven a cero", peligro = true,
                    flecha = false) { borrar = true }
            }
        }
    }
    if (borrar) Confirmar("¿Borrar el historial?", "Se pierde lo escuchado (veces, última vez y tiempo). Tus canciones y favoritas no se tocan.",
        "Borrar", { borrar = false }) {
        Escuchas.borrar()
        borrar = false
        Avisos.decir("Historial borrado")
    }
}

val ICONOS_APP = listOf("Cromo" to "Cromo", "Laurel" to "Laurel", "SolPlay" to "Sol y play", "Lira" to "Lira", "Sol" to "Sol", "Sonora" to "A sonora")

@Composable
private fun PersonalizacionPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    var verIconos by remember { mutableStateOf(false) }
    PaginaAjuste(nav, "Personalización") {
        // el icono
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(20.dp)) {
                Text("Icono", style = cuerpo(16, A.Texto, FontWeight.SemiBold))
                Row(Modifier.padding(top = 12.dp).fillMaxWidth().clickable { verIconos = !verIconos }, verticalAlignment = Alignment.CenterVertically) {
                    IconoApp(Op.icono.v, 64.dp, Modifier.border(2.dp, Color.White, RoundedCornerShape(18.dp)))
                    Column(Modifier.weight(1f).padding(start = 16.dp)) {
                        Text(ICONOS_APP.firstOrNull { it.first == Op.icono.v }?.second ?: "Sol y play", style = cuerpo(18, A.Texto, FontWeight.SemiBold))
                        Text("Apolus", style = cuerpo(13, A.Suave))
                    }
                    BotonIcono(if (verIconos) Ic.Arriba else Ic.Abajo, "Elegir icono", tam = 38.dp, iconoTam = 17.dp) { verIconos = !verIconos }
                }
                AnimatedVisibility(verIconos) {
                    Column {
                        Row(Modifier.padding(top = 18.dp).fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            for ((k, n) in ICONOS_APP) {
                                val si = Op.icono.v == k
                                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable {
                                    if (!si) Op.icono.poner(k)
                                }) {
                                    IconoApp(k, 52.dp, Modifier.border(if (si) 2.dp else 1.dp, if (si) Color.White else Color.White.copy(alpha = 0.15f), RoundedCornerShape(15.dp)))
                                    Text(n, style = cuerpo(11, if (si) A.Texto else A.Suave), modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        item { Separador() }
        // el acento (oro, plata, blanco…)
        item { BloqueAcento(Bloque) }
        item { Separador() }
        // los temas de temporada (Navidad)
        item { BloqueTemporada(Bloque) }
        item { Separador() }
        // bordes de portada
        item {
            val px = (16 * Op.bordes.v).toInt()
            TarjetaVista("Bordes de portada", "$px px") {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = (24 * Op.bordes.v).dp)).background(Color(0xFFD8D8DC)))
            }
        }
        item {
            Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Bloque)) {
                FilaDeslizador("Redondeo", "${(Op.bordes.v * 100).toInt()} %", Op.bordes.v, 0f, 2.25f, "cuadrado", "más redondeado", paso = 0.05f) {
                    Op.bordes.poner(it)
                }
            }
        }
        item { Separador() }
        // estilos del reproductor
        item {
            val nombre = ESTILOS.firstOrNull { it.first == Preferencias.estilo }?.second ?: "Portada"
            TarjetaVista("Estilo del reproductor", nombre, borde = true, alTocar = { abrirEstilos(nav) }) {
                MiniEstilo(Preferencias.estilo)
            }
        }
        item {
            FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((k, n) in ESTILOS) Pastilla(n, Preferencias.estilo == k) { Preferencias.ponerEstilo(ctx, k) }
            }
            Text("Con una canción puesta, toca la tarjeta para verlos en vivo y editarlos.", style = cuerpo(12, A.Tenue),
                modifier = Modifier.padding(start = 6.dp, top = 8.dp))
        }
        // etiqueta del disco
        seccion("Etiqueta del disco", "En el Vinilo, lo que se lee alrededor de la portada")
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(16.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for ((clave, nombre) in OPCIONES_ETIQUETA) {
                        Pastilla(when (clave) { "titulo" -> "Título"; "ambos" -> "Título y artista"; else -> nombre }, Preferencias.etiqueta == clave) {
                            Preferencias.ponerEtiqueta(ctx, clave)
                        }
                    }
                }
                if (Preferencias.etiqueta == "propio") CampoEtiqueta(Modifier.padding(top = 12.dp))
            }
        }
        item { Separador() }
        // el cristal
        item {
            Row(
                Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(30.dp)).background(Bloque).padding(20.dp),
            ) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                    Text("Cristal esmerilado", style = cuerpo(16, A.Texto, FontWeight.SemiBold))
                    Text("La barra de abajo y el mini reproductor desenfocan lo que pasa por debajo", style = cuerpo(13, A.Suave))
                    Interruptor(Op.cristal.v) { Op.cristal.poner(it) }
                }
                Spacer(Modifier.width(14.dp))
                Box(Modifier.width(128.dp).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(Color(0xFF26262A))) {
                    Box(
                        Modifier.padding(14.dp).fillMaxWidth().height(70.dp).clip(RoundedCornerShape(16.dp))
                            .background(Brush.linearGradient(listOf(Color(0xFFE59BD0), Color(0xFF8DA2FF))))
                    )
                    Box(
                        Modifier.align(Alignment.BottomCenter).padding(10.dp).fillMaxWidth().height(36.dp).clip(CircleShape)
                            .then(if (Op.cristal.v) Modifier.blur((Op.cristalRadio.v / 6).dp) else Modifier)
                            .background(Color(0xCC3A3A40))
                    )
                }
            }
        }
        item {
            Column(Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Bloque)) {
                FilaDeslizador("Intensidad del desenfoque", "${Op.cristalRadio.v.toInt()} px", Op.cristalRadio.v, 10f, 50f, "10 px", "50 px",
                    paso = 1f, habilitado = Op.cristal.v) { Op.cristalRadio.poner(it) }
            }
        }
        // gestos
        item { Text("Gestos", style = titulo(30), modifier = Modifier.padding(start = 4.dp, top = 30.dp, bottom = 12.dp)) }
        item { TarjetaGesto("Deslizar a la derecha", "Deslizar una canción de cualquier lista hacia la derecha", Op.gestoDerecha.v, true) { Op.gestoDerecha.poner(it) } }
        item { Spacer(Modifier.height(12.dp)) }
        item { TarjetaGesto("Deslizar a la izquierda", "Deslizar una canción de cualquier lista hacia la izquierda", Op.gestoIzquierda.v, false) { Op.gestoIzquierda.poner(it) } }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Bloque).padding(vertical = 10.dp)) {
                Text("Reproductor", style = titulo(24), modifier = Modifier.padding(start = 20.dp, top = 10.dp))
                Text("Cómo responde a tus gestos", style = cuerpo(13, A.Suave), modifier = Modifier.padding(start = 20.dp, bottom = 6.dp))
                FilaSi(Ic.Abajo, A.Azul, "Cerrar deslizando hacia abajo", "Desde arriba o desde la portada", op = Op.arrastrarCerrar)
                FilaSi(Ic.Arriba, A.Violeta, "Abrir deslizando el mini reproductor", "Hacia arriba", op = Op.miniArriba)
            }
        }
        // las marcas de las listas (descargada / en el PC) y la etiqueta «IA»
        item { AjustesMarcas() }
    }
}

@Composable
private fun Separador() {
    Box(Modifier.padding(vertical = 16.dp).fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.1f)))
}

/** Un dibujito de cada estilo (para la tarjeta de Personalización). */
@Composable
private fun MiniEstilo(estilo: String) {
    Canvas(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)).background(Color(0xFF2A2A2E))) {
        val w = size.width
        val h = size.height
        val gris = Color(0xFF5A5A60)
        val claro = Color(0xFF8E8E94)
        when (estilo) {
            "vinilo" -> {
                drawCircle(gris, w * 0.36f, Offset(w * 0.45f, h * 0.38f))
                drawCircle(claro, w * 0.12f, Offset(w * 0.45f, h * 0.38f))
            }
            "poster" -> {
                drawRect(gris, Offset.Zero, Size(w, h * 0.5f))
                drawRoundRect(claro, Offset(w * 0.12f, h * 0.6f), Size(w * 0.6f, 9f), CornerRadius(5f))
                drawRoundRect(claro, Offset(w * 0.12f, h * 0.7f), Size(w * 0.45f, 9f), CornerRadius(5f))
            }
            "mesilla" -> {
                drawRect(gris, Offset.Zero, Size(w, h * 0.4f))
                drawRoundRect(claro, Offset(w * 0.3f, h * 0.5f), Size(w * 0.4f, h * 0.16f), CornerRadius(8f))
                drawRoundRect(claro, Offset(w * 0.3f, h * 0.72f), Size(w * 0.4f, h * 0.16f), CornerRadius(8f))
            }
            else -> {
                drawRoundRect(gris, Offset(w * 0.12f, h * 0.1f), Size(w * 0.76f, w * 0.76f), CornerRadius(14f))
                drawRoundRect(claro, Offset(w * 0.12f, h * 0.1f + w * 0.84f), Size(w * 0.5f, 9f), CornerRadius(5f))
            }
        }
        drawRoundRect(claro, Offset(w * 0.12f, h * 0.9f), Size(w * 0.76f, 6f), CornerRadius(3f))
    }
}

/** La tarjeta de un gesto: el dibujo de la canción deslizándose con su acción y, debajo, para elegir cuál. */
@Composable
private fun TarjetaGesto(titulo: String, detalle: String, elegida: String, derecha: Boolean, alElegir: (String) -> Unit) {
    val accion = ACCIONES_GESTO.firstOrNull { it.clave == elegida } ?: ACCIONES_GESTO.last()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Bloque).padding(vertical = 20.dp)) {
        Text(titulo, style = titulo(24), modifier = Modifier.padding(horizontal = 20.dp))
        Text(detalle, style = cuerpo(13, A.Suave), modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
        // la vista: la acción a un lado y la fila de canción corrida
        Row(Modifier.padding(top = 14.dp).fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
            val pastilla: @Composable () -> Unit = {
                Row(
                    Modifier.height(56.dp).clip(CircleShape).background(if (accion.clave == "nada") BloqueClaro else accion.color)
                        .padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(accion.icono, null, Modifier.size(20.dp), tint = if (accion.clave == "nada") A.Suave else Color.White)
                    Text(accion.largo, style = cuerpo(15, if (accion.clave == "nada") A.Suave else Color.White, FontWeight.SemiBold),
                        modifier = Modifier.padding(start = 8.dp), maxLines = 1)
                }
            }
            val fila: @Composable (Modifier) -> Unit = { m ->
                Row(m.height(56.dp).clip(RoundedCornerShape(28.dp)).background(Color(0xFF2C2C30)).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF48484E)))
                    Column(Modifier.padding(start = 10.dp)) {
                        Box(Modifier.width(110.dp).height(8.dp).clip(CircleShape).background(Color(0xFF55555B)))
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.width(70.dp).height(8.dp).clip(CircleShape).background(Color(0xFF45454B)))
                    }
                }
            }
            if (derecha) {
                Spacer(Modifier.width(16.dp)); pastilla(); Spacer(Modifier.width(12.dp)); fila(Modifier.weight(1f))
            } else {
                fila(Modifier.weight(1f)); Spacer(Modifier.width(12.dp)); pastilla(); Spacer(Modifier.width(16.dp))
            }
        }
        Segmentado(ACCIONES_GESTO.map { it.corto }, ACCIONES_GESTO.indexOf(accion), Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp)) {
            alElegir(ACCIONES_GESTO[it].clave)
        }
    }
}

private fun bytes(b: Long): String {
    val kb = b / 1024.0
    val mb = kb / 1024
    val gb = mb / 1024
    return when {
        gb >= 10 -> "%.0f GB".format(gb)
        gb >= 1 -> "%.1f GB".format(gb).replace('.', ',')
        mb >= 10 -> "%.0f MB".format(mb)
        mb >= 1 -> "%.1f MB".format(mb).replace('.', ',')
        kb >= 1 -> "%.0f KB".format(kb)
        else -> "$b B"
    }
}

// ---------------------------------------------------------------- Almacenamiento (PC)

@Composable
private fun AlmacenamientoPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    val alcance = rememberCoroutineScope()
    var vuelta by remember { mutableStateOf(0) }
    val uso by produceState(Triple(0L, 0L, 0L), vuelta) {
        value = withContext(Dispatchers.IO) {
            fun tam(f: File): Long = if (f.isDirectory) f.listFiles()?.sumOf { tam(it) } ?: 0L else f.length()
            Triple(Descargas.ocupan(ctx), tam(File(ctx.filesDir, "letras")), tam(ctx.cacheDir))
        }
    }
    var quitar by remember { mutableStateOf(false) }
    if (quitar) Confirmar(
        "¿Quitar las canciones guardadas?", "Se borran del PC y salen de tu Biblioteca. Las puedes seguir escuchando por internet.",
        "Quitar todas", { quitar = false },
    ) {
        quitar = false
        alcance.launch { Descargas.borrarTodas(ctx); vuelta++; Avisos.decir("Canciones guardadas quitadas") }
    }
    PaginaAjuste(nav, "Almacenamiento") {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Bloque).padding(22.dp)) {
                Text("Lo que ocupa Apolus", style = cuerpo(17, A.Texto, FontWeight.SemiBold))
                Spacer(Modifier.height(16.dp))
                BarraUso(listOf(A.Rosa to uso.first.toFloat(), A.Naranja to uso.second.toFloat(), Color(0xFFFF6B5E) to uso.third.toFloat()), fondo = Bloque)
                Leyenda(A.Rosa, "Canciones guardadas (${EnRed.guardadas.value.size})", bytes(uso.first))
                Leyenda(A.Naranja, "Letras guardadas", bytes(uso.second))
                Leyenda(Color(0xFFFF6B5E), "Caché (portadas)", bytes(uso.third))
            }
        }
        seccion("Opciones para liberar espacio", "Las letras borradas se vuelven a buscar al sonar cada canción")
        item {
            Column {
                BotonAncho("Quitar las canciones guardadas", bytes(uso.first), peligro = true, habilitado = uso.first > 0) { quitar = true }
                BotonAncho("Borrar letras guardadas", bytes(uso.second), peligro = true, habilitado = uso.second > 0) {
                    alcance.launch {
                        withContext(Dispatchers.IO) { File(ctx.filesDir, "letras").deleteRecursively() }
                        com.nocheconfy.apolus.letras.Letras.olvidar()
                        vuelta++
                        Avisos.decir("Letras borradas")
                    }
                }
                BotonAncho("Vaciar la caché", bytes(uso.third), peligro = true, habilitado = uso.third > 0) {
                    alcance.launch {
                        withContext(Dispatchers.IO) { ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                        vuelta++
                        Avisos.decir("Caché vaciada")
                    }
                }
            }
        }
        item {
            Text("Todo está en ${ctx.filesDir.path}", style = cuerpo(13, A.Tenue), modifier = Modifier.padding(start = 6.dp, top = 14.dp))
        }
    }
}

// ---------------------------------------------------------------- Acerca de

/**
 * «Comprobar la conexión»: prueba por orden lo que Apolus usa de internet (YouTube Music, el audio, letras, portadas)
 * y dice en claro qué falla y por qué (sin internet, un proxy que pide contraseña, un certificado raro, una página de
 * «bloqueado»…). Se puede copiar el resultado para mandarlo.
 */
@Composable
private fun ConexionPantalla(nav: Navegacion) {
    val alcance = rememberCoroutineScope()
    var pasos by remember { mutableStateOf(emptyList<com.nocheconfy.apolus.pc.RedDeWindows.Paso>()) }
    var probando by remember { mutableStateOf(false) }
    val portapapeles = androidx.compose.ui.platform.LocalClipboardManager.current
    fun probar() {
        if (probando) return
        probando = true
        alcance.launch {
            withContext(Dispatchers.IO) { com.nocheconfy.apolus.pc.RedDeWindows.comprobar { l -> pasos = l } }
            probando = false
        }
    }
    LaunchedEffect(Unit) { probar() }
    PaginaAjuste(nav, "Conexión") {
        seccion("Lo que puede usar Apolus en esta red")
        item {
            Tarjeta {
                for (p in pasos) FilaInfo(
                    when (p.bien) { true -> Ic.Hecho; false -> Ic.Cerrar; null -> Ic.Reintentar },
                    when (p.bien) { true -> A.VerdeVivo; false -> A.Rosa; null -> A.Tenue }, p.titulo, p.detalle,
                )
            }
        }
        item {
            Text("Apolus sale a internet como el navegador: por el proxy de Windows y fiándose de sus certificados. Si algo sale " +
                "mal aquí y en el navegador tampoco abre, es que esta red lo bloquea.", style = cuerpo(13, A.Tenue),
                modifier = Modifier.padding(start = 6.dp, top = 10.dp))
        }
        item { BotonAncho(if (probando) "Comprobando…" else "Volver a comprobar", habilitado = !probando) { probar() } }
        item {
            BotonAncho("Copiar el resultado", "Para mandarlo a quien te ayude", habilitado = !probando && pasos.isNotEmpty()) {
                portapapeles.setText(androidx.compose.ui.text.AnnotatedString(com.nocheconfy.apolus.pc.RedDeWindows.texto(pasos)))
                Avisos.decir("Copiado")
            }
        }
    }
}

@Composable
private fun AcercaDePantalla(nav: Navegacion) {
    PaginaAjuste(nav, "Acerca de") {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconoApp(Op.icono.v, 96.dp, Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(27.dp)))
                Text("Apolus para PC", style = titulo(34), modifier = Modifier.padding(top = 14.dp))
                Text("Versión ${VERSION_PC}", style = cuerpo(14, A.Suave))
            }
        }
        item { FilaRecorrido(nav) }
        item { Spacer(Modifier.height(10.dp)) }
        item { FilaOdisea() }
        item {
            Tarjeta {
                FilaInfo(Ic.Nota, A.Turquesa, "Tu música", "Lee tu carpeta de Música; no sube nada a ningún sitio")
                FilaInfo(Ic.Globo, A.Rosa, "Internet", "YouTube Music con NewPipe Extractor (solo en tu versión)")
                FilaInfo(Ic.Letra, A.Violeta, "Letras", "LyricsPlus (palabra a palabra) y LRCLIB, gratis y sin cuenta")
                FilaInfo(Ic.Chispa, A.Violeta, "Música hecha con IA", "La etiqueta de YouTube y la lista abierta de spotify-ai-blocker (CennoxX, licencia MIT)")
                FilaInfo(Ic.Escudo, A.VerdeVivo, "Sin anuncios, y la cuenta es opcional", "Lo escuchado se queda en este PC")
            }
        }
        item {
            Text("El mismo código que Apolus del móvil. Suena con ffmpeg; hecho con Compose y Haze.", style = cuerpo(13, A.Tenue),
                textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 18.dp))
        }
    }
}

const val VERSION_PC = "0.27.1"

/** El selector de carpetas de Windows. */
private fun elegirCarpeta(actual: File): File? {
    val c = javax.swing.JFileChooser(actual).apply {
        fileSelectionMode = javax.swing.JFileChooser.DIRECTORIES_ONLY
        dialogTitle = "Carpeta de tu música"
    }
    return if (c.showOpenDialog(null) == javax.swing.JFileChooser.APPROVE_OPTION) c.selectedFile else null
}
