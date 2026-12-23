// Ajustes, como los de Mochy: la portada (buscador, «Recomendado para ti», la tarjeta de estilos y la lista de
// apartados) y una página propia para cada apartado: Audio Lab (ecualizador, efectos, velocidad y tono, fundido),
// Reproducción, En reproducción, Comportamiento, Personalización (icono, bordes, estilos, cristal, gestos),
// Almacenamiento (espacio y copia de seguridad), Conexiones y Acerca de. Todo lo que sale aquí funciona de verdad.
package com.nocheconfy.apolus.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.StatFs
import android.provider.MediaStore
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.R
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Copia
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.letras.Letras
import com.nocheconfy.apolus.musica.Efectos
import com.nocheconfy.apolus.musica.Mando
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class SubAjuste(val nombre: String) {
    AudioLab("Audio Lab"), Ecualizador("Ecualizador"), Efectos("Efectos de audio"), Velocidad("Velocidad y tono"),
    Transicion("Transición"), Reproduccion("Reproducción"), EnReproduccion("En reproducción"),
    Comportamiento("Comportamiento de la app"), Personalizacion("Personalización"), Almacenamiento("Almacenamiento"),
    Conexiones("Conexiones"), Dispositivos("Dispositivos"), AcercaDe("Acerca de Apolus"),
}

@Composable
fun AjustePantalla(sub: SubAjuste, nav: Navegacion) = when (sub) {
    SubAjuste.AudioLab -> AudioLabPantalla(nav)
    SubAjuste.Ecualizador, SubAjuste.Efectos -> SonidoPantalla(nav)
    SubAjuste.Velocidad -> VelocidadPantalla(nav)
    SubAjuste.Transicion -> TransicionPantalla(nav)
    SubAjuste.Reproduccion -> ReproduccionPantalla(nav)
    SubAjuste.EnReproduccion -> EnReproduccionPantalla(nav)
    SubAjuste.Comportamiento -> ComportamientoPantalla(nav)
    SubAjuste.Personalizacion -> PersonalizacionPantalla(nav)
    SubAjuste.Almacenamiento -> AlmacenamientoPantalla(nav)
    SubAjuste.Conexiones -> ConexionesPantalla(nav)
    SubAjuste.Dispositivos -> DispositivosPantalla(nav)
    SubAjuste.AcercaDe -> AcercaDePantalla(nav)
}

private fun Navegacion.a(s: SubAjuste) = abrir(Pagina.Ajuste(s))

/** Abre el selector de estilos del reproductor (necesita una canción puesta). */
private fun abrirEstilos(nav: Navegacion): Boolean {
    if (Mando.estado.value.cancion == null) return false
    nav.vista = Vista.Estilos
    nav.reproductor = true
    return true
}

// ---------------------------------------------------------------- la portada de Ajustes

private data class Entrada(val titulo: String, val sub: SubAjuste)

private val INDICE = listOf(
    Entrada("Ecualizador", SubAjuste.Ecualizador), Entrada("Refuerzo de graves", SubAjuste.Efectos),
    Entrada("Sonido 3D", SubAjuste.Efectos), Entrada("Volumen extra", SubAjuste.Efectos),
    Entrada("Velocidad", SubAjuste.Velocidad), Entrada("Tono", SubAjuste.Velocidad), Entrada("Lento (slowed)", SubAjuste.Velocidad),
    Entrada("Fundido al pausar y seguir", SubAjuste.Transicion), Entrada("Salida de audio", SubAjuste.AudioLab),
    Entrada("Mezclar una con la siguiente (crossfade)", SubAjuste.Transicion), Entrada("Respetar los discos", SubAjuste.Transicion),
    Entrada("Seguir sonando al cerrar la app", SubAjuste.Reproduccion), Entrada("Reanudar al conectar los auriculares", SubAjuste.Reproduccion),
    Entrada("Pausar al quitar el volumen", SubAjuste.Reproduccion), Entrada("Recordar la última canción", SubAjuste.Reproduccion),
    Entrada("Mantener el aleatorio", SubAjuste.Reproduccion), Entrada("Omitir silencios", SubAjuste.Reproduccion),
    Entrada("Pasar a la siguiente si una canción falla", SubAjuste.Reproduccion),
    Entrada("Insignia de formato de audio", SubAjuste.EnReproduccion), Entrada("Mostrar los kbps", SubAjuste.EnReproduccion),
    Entrada("Fondo del color de la portada", SubAjuste.EnReproduccion), Entrada("Letras tintadas", SubAjuste.EnReproduccion),
    Entrada("Resplandor de la letra", SubAjuste.EnReproduccion), Entrada("Profundidad de la letra", SubAjuste.EnReproduccion),
    Entrada("Ocultar los mandos al leer", SubAjuste.EnReproduccion), Entrada("Mantener la pantalla encendida", SubAjuste.EnReproduccion),
    Entrada("Tamaño de la letra", SubAjuste.EnReproduccion),
    Entrada("Duración mínima de una canción", SubAjuste.Comportamiento), Entrada("Volver a buscar música", SubAjuste.Comportamiento),
    Entrada("Buscar letras por internet", SubAjuste.Comportamiento), Entrada("Letras solo con Wi-Fi", SubAjuste.Comportamiento),
    Entrada("Registrar lo que escuchas", SubAjuste.Comportamiento), Entrada("Borrar el historial", SubAjuste.Comportamiento),
    Entrada("Icono de la app", SubAjuste.Personalizacion), Entrada("Bordes de portada", SubAjuste.Personalizacion),
    Entrada("Estilos del reproductor", SubAjuste.Personalizacion), Entrada("Etiqueta del disco", SubAjuste.Personalizacion),
    Entrada("Cristal esmerilado (desenfoque)", SubAjuste.Personalizacion), Entrada("Gestos: deslizar canciones", SubAjuste.Personalizacion),
    Entrada("Marcas de descargada y en tu móvil", SubAjuste.Personalizacion), Entrada("Etiqueta IA (música hecha con inteligencia artificial)", SubAjuste.Personalizacion), Entrada("Temas de temporada (Navidad)", SubAjuste.Personalizacion), Entrada("Recorrido por Apolus", SubAjuste.AcercaDe), Entrada("Tu Odisea (tu año en música, como un Wrapped)", SubAjuste.AcercaDe),
    Entrada("Calidad del audio de internet", SubAjuste.Comportamiento), Entrada("Canciones guardadas", SubAjuste.Almacenamiento),
    Entrada("Espacio que ocupa", SubAjuste.Almacenamiento), Entrada("Borrar letras guardadas", SubAjuste.Almacenamiento),
    Entrada("Copia de seguridad (exportar e importar)", SubAjuste.Almacenamiento),
    Entrada("Elysium en el PC", SubAjuste.Conexiones), Entrada("Bluetooth", SubAjuste.Conexiones),
    Entrada("Dispositivos", SubAjuste.Dispositivos),
    Entrada("Versión", SubAjuste.AcercaDe),
)

private data class Reco(val icono: ImageVector, val texto: String, val sub: SubAjuste)

@Composable
fun AjustesPantalla(nav: Navegacion) {
    var busca by remember { mutableStateOf("") }
    val lista = rememberLazyListState()
    val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 190 } }
    val recos = buildList {
        if (!Op.recordar.v) add(Reco(Ic.Historial, "Recordar la última canción al cerrar Apolus", SubAjuste.Reproduccion))
        if (!com.nocheconfy.apolus.sonido.Laboratorio.ajustes.value.eq) add(Reco(Ic.Laboratorio, "Ajusta el sonido a tu gusto con el ecualizador", SubAjuste.Ecualizador))
        if (Preferencias.estilo == "portada") add(Reco(Ic.Disco, "Prueba el tocadiscos, con el título escrito en el disco", SubAjuste.Personalizacion))
        if (Op.icono.v == "Laurel" && false) add(Reco(Ic.Cuadro, "Elige otro icono para Apolus", SubAjuste.Personalizacion))
    }.take(2)
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        LazyColumn(state = lista, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = RellenoAbajo)) {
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
                    Triple(Ic.Laboratorio, A.Rosa, SubAjuste.AudioLab) to "Laboratorio de audio",
                    Triple(Ic.PlayR, A.Naranja, SubAjuste.Reproduccion) to "Reproducción",
                    Triple(Ic.Letra, A.Violeta, SubAjuste.EnReproduccion) to "En reproducción",
                    Triple(Ic.Ajustes, A.Azul, SubAjuste.Comportamiento) to "Comportamiento de la app",
                    Triple(Ic.Paleta, A.Fucsia, SubAjuste.Personalizacion) to "Personalización",
                    Triple(Ic.Carpeta, A.Amarillo, SubAjuste.Almacenamiento) to "Almacenamiento",
                    Triple(Ic.Pc, A.Turquesa, SubAjuste.Conexiones) to "Conexiones",
                    Triple(Ic.Pc, A.Celeste, SubAjuste.Dispositivos) to "Dispositivos",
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

// ---------------------------------------------------------------- Audio Lab

@Composable
private fun AudioLabPantalla(nav: Navegacion) {
    val lista = rememberLazyListState()
    val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 260 } }
    val ctx = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val v = Efectos.version
    val salida by produceState("Altavoz del móvil") {
        while (true) { value = salidaDeAudio(ctx); delay(2000) }
    }
    val alto = LocalConfiguration.current.screenHeightDp.dp
    Box(Modifier.fillMaxSize().background(Color(0xFF141416))) {
        LazyColumn(state = lista, contentPadding = PaddingValues(bottom = 0.dp)) {
            item {
                Box(Modifier.fillMaxWidth().height(300.dp)) {
                    Canvas(Modifier.fillMaxSize()) {
                        val paso = 14.dp.toPx()
                        var y = paso
                        while (y < size.height) {
                            var x = paso
                            while (x < size.width) { drawCircle(Color.White.copy(alpha = 0.07f), 1.2f * density, Offset(x, y)); x += paso }
                            y += paso
                        }
                    }
                    Column(Modifier.statusBarsPadding().padding(start = 22.dp, top = 12.dp)) {
                        BotonAtras(nav)
                        Text("Audio\nLab", style = titulo(62).copy(lineHeight = androidx.compose.ui.unit.TextUnit.Unspecified),
                            modifier = Modifier.padding(top = 16.dp))
                    }
                }
            }
            item {
                Column(
                    Modifier.fillMaxWidth().heightIn(min = alto).clip(RoundedCornerShape(topStart = 36.dp, topEnd = 36.dp)).background(Color.Black)
                        .padding(start = 18.dp, end = 18.dp, top = 22.dp, bottom = RellenoAbajo),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    val lab by com.nocheconfy.apolus.sonido.Laboratorio.ajustes.collectAsState()
                    TarjetaLab(resumenLaboratorio(lab), lab.algo, "Laboratorio de sonido", alto = 150.dp, tamNombre = 34, dibujo = { dibujoEcualizador() }) {
                        nav.abrir(Pagina.Sonido)
                    }
                    TarjetaLab(
                        if (lab.escenario) lab.escena.nombre ?: "La tuya" else if (lab.ochoD) "8D" else "Apagado", lab.escenario || lab.ochoD,
                        "Sonido 3D", alto = 120.dp, tamNombre = 28, dibujo = { dibujoEfectos() },
                    ) { nav.abrir(Pagina.Sonido) }
                    val normal = Op.velocidad.v == 1f && Op.tono.v == 1f
                    TarjetaLab(
                        if (normal) "Normal" else "${x(Op.velocidad.v)} · tono ${x(Op.tono.v)}", !normal, "Velocidad y tono",
                        alto = 110.dp, tamNombre = 26, dibujo = { dibujoOnda() },
                    ) { nav.a(SubAjuste.Velocidad) }
                    TarjetaLab(
                        if (Op.cruce.v) "Mezcla · ${segundos(Op.cruceMs.v)}" else if (Op.fundido.v) "Fundido · ${segundos(Op.fundidoMs.v)}" else "Seguidas",
                        Op.cruce.v || Op.fundido.v, "Transición",
                        alto = 110.dp, tamNombre = 26, dibujo = { dibujoFundido() },
                    ) { nav.a(SubAjuste.Transicion) }
                    TarjetaLab(salida, false, "Salida de audio", alto = 110.dp, tamNombre = 26, dibujo = { dibujoSalida() }) {
                        runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }
                }
            }
        }
        BarraPlegada(nav, "Audio Lab", plegada)
    }
}

/** Por dónde sale el sonido ahora (lo más «personal» que haya conectado). */
private fun salidaDeAudio(ctx: Context): String {
    val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val salidas = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
    salidas.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP || (android.os.Build.VERSION.SDK_INT >= 31 && it.type == AudioDeviceInfo.TYPE_BLE_HEADSET) }
        ?.let { return "Bluetooth · ${it.productName}" }
    if (salidas.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES || it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }) return "Auriculares con cable"
    if (salidas.any { it.type == AudioDeviceInfo.TYPE_USB_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_DEVICE }) return "Auriculares USB"
    return "Altavoz del móvil"
}

private fun x(v: Float) = "%.2f×".format(v).replace('.', ',')
private fun segundos(ms: Float) = "%.1f s".format(ms / 1000f).replace('.', ',')

@Composable
private fun EcualizadorPantalla(nav: Navegacion) {
    @Suppress("UNUSED_VARIABLE") val v = Efectos.version
    PaginaAjuste(nav, "Ecualizador") {
        item {
            Tarjeta {
                FilaSi(Ic.Laboratorio, A.Rosa, "Ecualizador", if (Op.eq.v) Efectos.nombreActual() else "Apagado", Op.eq.v,
                    habilitada = Efectos.hayEcualizador) { Op.eq.poner(it); Efectos.aplicar() }
            }
        }
        if (!Efectos.hayEcualizador) {
            item {
                Spacer(Modifier.height(12.dp))
                Tarjeta { FilaInfo(Ic.Info, A.Amarillo, "No disponible ahora", "Pon una canción; si sigue sin salir, este móvil no deja usar el ecualizador.") }
            }
            return@PaginaAjuste
        }
        seccion("Ajustes rápidos")
        item {
            val presets = Efectos.presets()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Pastilla("Personalizado", Op.eqPreset.v < 0) { Op.eqPreset.poner(-1f); Efectos.aplicar() }
                presets.forEachIndexed { i, n -> Pastilla(Efectos.nombrePreset(n), Op.eqPreset.v.toInt() == i) { Efectos.ponerPreset(i) } }
            }
        }
        seccion("Bandas", "Arrastra cada barra para subir o bajar esa parte del sonido")
        item {
            val (min, max) = Efectos.rango()
            val niveles = Efectos.niveles()
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(vertical = 18.dp, horizontal = 8.dp)
                    .alpha(if (Op.eq.v) 1f else 0.45f),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                for (b in 0 until Efectos.bandas()) {
                    BandaEq(niveles.getOrElse(b) { 0 }, min, max, Efectos.frecuencia(b), Op.eq.v) { Efectos.ponerNivel(b, it) }
                }
            }
        }
        item {
            BotonAncho("Dejarlo plano", habilitado = Op.eq.v) {
                Op.eqPreset.poner(-1f)
                Op.eqNiveles.poner(List(Efectos.bandas()) { 0 }.joinToString(","))
                Efectos.aplicar()
            }
        }
    }
}

/** Una banda del ecualizador: una barra vertical que se arrastra (0 dB en medio). */
@Composable
private fun BandaEq(nivel: Int, min: Int, max: Int, hz: Int, habilitada: Boolean, alCambiar: (Int) -> Unit) {
    val alto = 210.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text((if (nivel > 0) "+" else "") + "%.0f".format(nivel / 100f), style = cuerpo(13, A.Texto, FontWeight.SemiBold))
        Spacer(Modifier.height(8.dp))
        BoxWithConstraints(
            Modifier.width(44.dp).height(alto)
                .pointerInput(habilitada, min, max) {
                    if (!habilitada) return@pointerInput
                    detectTapGestures { o -> alCambiar((min + (1f - o.y / size.height) * (max - min)).toInt()) }
                }
                .pointerInput(habilitada, min, max) {
                    if (!habilitada) return@pointerInput
                    detectVerticalDragGestures { c, _ ->
                        c.consume()
                        val f = (1f - c.position.y / size.height).coerceIn(0f, 1f)
                        alCambiar((min + f * (max - min)).toInt())
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val h = maxHeight
            val f = ((nivel - min).toFloat() / (max - min)).coerceIn(0f, 1f)
            Box(Modifier.width(6.dp).fillMaxHeight().clip(CircleShape).background(Color.White.copy(alpha = 0.14f)))
            // del medio (0 dB) hasta el nivel
            val y = h * (1f - f)
            val medio = h / 2
            val arriba = minOf(y, medio)
            val largo = (if (y < medio) medio - y else y - medio)
            Box(Modifier.align(Alignment.TopCenter).offset(y = arriba).width(6.dp).height(largo).clip(CircleShape).background(Color.White))
            Box(Modifier.align(Alignment.TopCenter).offset(y = y - 11.dp).size(22.dp).clip(CircleShape).background(Color.White))
        }
        Spacer(Modifier.height(8.dp))
        val k = String.format(Locale.ROOT, "%.1f", hz / 1000f).removeSuffix(".0").replace('.', ',')
        Text(if (hz >= 1000) "$k k" else "$hz", style = cuerpo(12, A.Tenue))
    }
}

@Composable
private fun EfectosPantalla(nav: Navegacion) {
    @Suppress("UNUSED_VARIABLE") val v = Efectos.version
    PaginaAjuste(nav, "Efectos de audio") {
        item {
            Tarjeta {
                FilaSi(Ic.Ondas, A.Naranja, "Refuerzo de graves", if (Efectos.hayGraves) "Más bajo y más bombo" else "No disponible en este móvil",
                    op = Op.graves, habilitada = Efectos.hayGraves)
                FilaDeslizador("Fuerza", "${(Op.gravesFuerza.v / 10).toInt()} %", Op.gravesFuerza.v, 0f, 1000f, "suave", "a tope", paso = 10f,
                    habilitado = Efectos.hayGraves && Op.graves.v) { Op.gravesFuerza.poner(it) }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            Tarjeta {
                FilaSi(Ic.Auriculares, A.Violeta, "Sonido 3D", if (Efectos.hay3d) "Más ancho, sobre todo con auriculares" else "No disponible en este móvil",
                    op = Op.sonido3d, habilitada = Efectos.hay3d)
                FilaDeslizador("Fuerza", "${(Op.sonido3dFuerza.v / 10).toInt()} %", Op.sonido3dFuerza.v, 0f, 1000f, "suave", "a tope", paso = 10f,
                    habilitado = Efectos.hay3d && Op.sonido3d.v) { Op.sonido3dFuerza.poner(it) }
            }
        }
        item { Spacer(Modifier.height(12.dp)) }
        item {
            Tarjeta {
                FilaSi(Ic.Volumen, A.Amarillo, "Volumen extra", if (Efectos.hayVolumen) "Para canciones grabadas bajas" else "No disponible en este móvil",
                    op = Op.volumenExtra, habilitada = Efectos.hayVolumen)
                FilaDeslizador("Cuánto", "+%.1f dB".format(Op.volumenExtraMb.v / 100f).replace('.', ','), Op.volumenExtraMb.v, 0f, 1500f,
                    "nada", "+15 dB", paso = 50f, habilitado = Efectos.hayVolumen && Op.volumenExtra.v) { Op.volumenExtraMb.poner(it) }
            }
        }
        item {
            Text("Ojo con el volumen extra y los auriculares: sube poco a poco.", style = cuerpo(13, A.Tenue),
                modifier = Modifier.padding(start = 6.dp, top = 12.dp))
        }
    }
}

@Composable
private fun VelocidadPantalla(nav: Navegacion) {
    val modos = listOf(
        Triple("Normal", 1f, 1f), Triple("Lento (slowed)", 0.85f, 0.88f), Triple("Acelerado (sped up)", 1.25f, 1.25f),
        Triple("Más rápido, misma voz", 1.25f, 1f),
    )
    PaginaAjuste(nav, "Velocidad y tono") {
        seccion("Modos")
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((n, vel, tono) in modos) Pastilla(n, Op.velocidad.v == vel && Op.tono.v == tono) { Op.velocidad.poner(vel); Op.tono.poner(tono) }
            }
        }
        seccion("A tu gusto", "Se nota al momento en lo que suena")
        item {
            Tarjeta {
                FilaDeslizador("Velocidad", x(Op.velocidad.v), Op.velocidad.v, 0.5f, 2f, "0,5×", "2×", paso = 0.05f,
                    icono = Ic.Velocidad, color = A.Azul) { Op.velocidad.poner(it) }
                FilaDeslizador("Tono", x(Op.tono.v), Op.tono.v, 0.5f, 2f, "más grave", "más agudo", paso = 0.05f,
                    icono = Ic.Ondas, color = A.Fucsia) { Op.tono.poner(it) }
            }
        }
        item { BotonAncho("Volver a lo normal") { Op.velocidad.poner(1f); Op.tono.poner(1f) } }
    }
}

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

// ---------------------------------------------------------------- Reproducción

@Composable
private fun ReproduccionPantalla(nav: Navegacion) {
    PaginaAjuste(nav, "Reproducción") {
        seccion("Mientras escuchas")
        item {
            Tarjeta {
                FilaSi(Ic.PlayR, A.Naranja, "Seguir en segundo plano al cerrar la app", "Al quitar Apolus de las apps recientes sigue sonando, o en pausa en la notificación", op = Op.seguirAlCerrar)
                FilaSi(Ic.Auriculares, A.Violeta, "Reanudar al conectar los auriculares", "Si la música se paró al quitarlos (cable o Bluetooth)",
                    op = Op.reanudarAuriculares)
                FilaSi(Ic.Mudo, A.Rosa, "Pausar al quitar el volumen", "Al bajar el volumen del todo", op = Op.pausarSinVolumen)
                FilaSi(Ic.Historial, A.Azul, "Recordar la última canción", "La cola y el punto donde ibas, al volver a abrir", op = Op.recordar)
                FilaSi(Ic.Aleatorio, A.Amarillo, "Mantener el aleatorio", "Al tocar otra canción, sigue en aleatorio", op = Op.mantenerAleatorio)
                FilaSi(Ic.Ola, A.Celeste, "Reproducción automática", "Al acabar un álbum o una lista, siguen sonando canciones parecidas",
                    op = Op.seguirSonando)
                FilaSi(Ic.Siguiente, A.Turquesa, "Omitir silencios", "Salta los trozos sin sonido de las canciones", op = Op.omitirSilencios)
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
                FilaIr(Ic.Laboratorio, A.Rosa, "Audio Lab") { nav.a(SubAjuste.AudioLab) }
            }
        }
    }
}

@Composable
private fun EnReproduccionPantalla(nav: Navegacion) {
    val ctx = LocalContext.current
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
                FilaSi(Ic.Letra, A.Violeta, "Ocultar los mandos al leer", "A los 5 segundos sin tocar la pantalla", op = Op.inmersivo)
                FilaSi(Ic.Movil, A.VerdeVivo, "Mantener la pantalla encendida", "Mientras miras la letra", op = Op.pantallaEncendida)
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

// ---------------------------------------------------------------- Comportamiento

@Composable
private fun ComportamientoPantalla(nav: Navegacion) {
    val ctx = LocalContext.current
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
                FilaIr(Ic.Carpeta, A.Azul, if (buscando) "Buscando música…" else "Volver a buscar música", "${canciones.size} canciones en tu móvil",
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

// ---------------------------------------------------------------- Personalización

val ICONOS_APP = listOf("Cromo" to "Cromo", "Laurel" to "Laurel", "SolPlay" to "Sol y play", "Lira" to "Lira", "Sol" to "Sol", "Sonora" to "A sonora")

fun dibujoIcono(clave: String): Int = when (clave) {
    "Cromo" -> R.drawable.ic_apolus_cromo
    "Lira" -> R.drawable.ic_apolus_lira
    "Sol" -> R.drawable.ic_apolus_sol
    "Laurel" -> R.drawable.ic_apolus_laurel
    "Sonora" -> R.drawable.ic_apolus_sonora
    else -> R.drawable.ic_apolus_frente
}

/** El icono de Apolus, en su cuadrado negro. */
@Composable
fun IconoApp(clave: String, lado: Dp, modifier: Modifier = Modifier) {
    Box(modifier.size(lado).clip(RoundedCornerShape(lado * 0.28f)).background(Color.Black), contentAlignment = Alignment.Center) {
        Image(painterResource(dibujoIcono(clave)), null, Modifier.size(lado * 1.45f))
    }
}

/** Cambia el icono de la pantalla de inicio (se enciende el nuevo y se apagan los demás). */
fun ponerIcono(ctx: Context, clave: String) {
    val pm = ctx.packageManager
    fun comp(k: String) = ComponentName(ctx.packageName, "com.nocheconfy.apolus.Icono$k")
    pm.setComponentEnabledSetting(comp(clave), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
    for ((k, _) in ICONOS_APP) if (k != clave) {
        pm.setComponentEnabledSetting(comp(k), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
    }
    Op.icono.poner(clave)
}

@Composable
private fun PersonalizacionPantalla(nav: Navegacion) {
    val ctx = LocalContext.current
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
                                    if (!si) { ponerIcono(ctx, k); Avisos.decir("Icono «$n»: tarda unos segundos en cambiar") }
                                }) {
                                    IconoApp(k, 52.dp, Modifier.border(if (si) 2.dp else 1.dp, if (si) Color.White else Color.White.copy(alpha = 0.15f), RoundedCornerShape(15.dp)))
                                    Text(n, style = cuerpo(11, if (si) A.Texto else A.Suave), modifier = Modifier.padding(top = 6.dp))
                                }
                            }
                        }
                        Text("El icono de la pantalla de inicio tarda unos segundos en cambiar.", style = cuerpo(12, A.Tenue),
                            modifier = Modifier.padding(top = 12.dp))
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
                // cómo se pasa de la portada a la letra y la cola (también se cambia desde «⋯» en el reproductor)
                val vertical = Op.cambioVista.v == "vertical"
                Text("Portada, letra y cola", style = cuerpo(16, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 20.dp, top = 8.dp))
                Text(
                    if (vertical) "Tres paneles en bucle: deslizas arriba y abajo para pasar de uno a otro, y se cierra con la X"
                    else "Deslizas la portada a los lados y solo cambia ese recuadro: portada, letra y cola",
                    style = cuerpo(13, A.Suave), modifier = Modifier.padding(horizontal = 20.dp, vertical = 2.dp),
                )
                Segmentado(listOf("A los lados", "Arriba y abajo"), if (vertical) 1 else 0, Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 10.dp)) {
                    Op.cambioVista.poner(if (it == 1) "vertical" else "lados")
                }
                FilaSi(
                    Ic.Abajo, A.Azul, "Cerrar deslizando hacia abajo",
                    if (vertical) "Con «arriba y abajo», hacia abajo pasa de panel: se cierra con la X" else "Desde arriba o desde la portada",
                    op = Op.arrastrarCerrar,
                )
                FilaSi(Ic.Arriba, A.Violeta, "Abrir deslizando el mini reproductor", "Hacia arriba", op = Op.miniArriba)
            }
        }
        // las marcas de las listas (descargada / en el móvil) y la etiqueta «IA»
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

// ---------------------------------------------------------------- Almacenamiento

private data class Uso(
    val total: Long, val libre: Long, val musica: Long, val nMusica: Int,
    val letras: Long, val datos: Long, val cache: Long, val app: Long,
    val guardadas: Long = 0, val nGuardadas: Int = 0,
) {
    val apolus get() = letras + datos + cache + app + guardadas
}

private suspend fun medir(ctx: Context): Uso = withContext(Dispatchers.IO) {
    val st = StatFs(ctx.filesDir.path)
    var musica = 0L
    var n = 0
    runCatching {
        ctx.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Audio.Media.SIZE),
            "${MediaStore.Audio.Media.IS_MUSIC} != 0", null, null,
        )?.use { c -> while (c.moveToNext()) { musica += c.getLong(0); n++ } }
    }
    fun tam(f: File): Long = if (f.isDirectory) f.listFiles()?.sumOf { tam(it) } ?: 0L else f.length()
    val letras = tam(File(ctx.filesDir, "letras"))
    val guardadas = tam(File(ctx.filesDir, "guardadas"))
    val datos = tam(ctx.filesDir) - letras - guardadas + tam(File(ctx.applicationInfo.dataDir, "shared_prefs"))
    Uso(st.totalBytes, st.availableBytes, musica, n, letras, datos, tam(ctx.cacheDir), File(ctx.applicationInfo.sourceDir).length(),
        guardadas, com.nocheconfy.apolus.datos.EnRed.guardadas.value.size)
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

@Composable
private fun AlmacenamientoPantalla(nav: Navegacion) {
    val ctx = LocalContext.current
    val alcance = rememberCoroutineScope()
    var vuelta by remember { mutableStateOf(0) }
    val uso by produceState<Uso?>(null, vuelta) { value = medir(ctx) }
    var importar by remember { mutableStateOf<String?>(null) }
    var quitarGuardadas by remember { mutableStateOf(false) }
    if (quitarGuardadas) Confirmar(
        "¿Quitar las canciones guardadas?", "Se borran del móvil y salen de tu Biblioteca. Las puedes seguir escuchando por internet.",
        "Quitar todas", { quitarGuardadas = false },
    ) {
        quitarGuardadas = false
        alcance.launch {
            com.nocheconfy.apolus.datos.Descargas.borrarTodas(ctx)
            vuelta++
            Avisos.decir("Canciones guardadas quitadas")
        }
    }
    val guardar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        alcance.launch {
            val interfaz = JSONObject().put("estilo", Preferencias.estilo).put("etiqueta", Preferencias.etiqueta)
                .put("textoPropio", Preferencias.textoPropio).put("profundidad", Preferencias.profundidad)
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(Copia.crear(interfaz).toByteArray()) } }.isSuccess
            }
            Avisos.decir(if (ok) "Copia guardada" else "No se pudo guardar la copia")
        }
    }
    val abrir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        alcance.launch {
            importar = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull() }
            if (importar == null) Avisos.decir("No se pudo leer el archivo")
        }
    }
    PaginaAjuste(nav, "Almacenamiento") {
        val u = uso
        if (u == null) {
            item { Vacio("Midiendo…") }
            return@PaginaAjuste
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Bloque).padding(22.dp)) {
                Text("General", style = cuerpo(17, A.Texto, FontWeight.SemiBold))
                Spacer(Modifier.height(16.dp))
                val usado = (u.total - u.libre - u.apolus - u.musica).coerceAtLeast(0)
                BarraUso(listOf(A.VerdeVivo to u.apolus.toFloat(), A.Azul to u.musica.toFloat(), Color(0xFF6E6E75) to usado.toFloat(),
                    Color(0xFF3A3A3F) to u.libre.toFloat()))
                Leyenda(A.VerdeVivo, "Apolus", bytes(u.apolus))
                Leyenda(A.Azul, "Tu música (${u.nMusica})", bytes(u.musica))
                Leyenda(Color(0xFF6E6E75), "Tu almacenamiento", "${bytes(u.libre)} libre")
            }
        }
        item {
            val pc = u.apolus * 100.0 / u.total.coerceAtLeast(1)
            Text("Apolus usa ${if (pc < 0.1) "menos del 0,1 %" else "%.1f %%".format(pc).replace('.', ',')} de tu almacenamiento (${bytes(u.apolus)}), dividido en",
                style = cuerpo(17, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 12.dp))
        }
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Bloque).padding(22.dp)) {
                Text("Uso de datos de Apolus", style = cuerpo(17, A.Texto, FontWeight.SemiBold))
                Spacer(Modifier.height(16.dp))
                BarraUso(listOf(A.Rosa to u.guardadas.toFloat(), A.Naranja to u.letras.toFloat(), A.VerdeVivo to u.datos.toFloat(),
                    Color(0xFFFF6B5E) to u.cache.toFloat(), A.Indigo to u.app.toFloat()), fondo = Bloque)
                if (com.nocheconfy.apolus.red.Red.disponible) Leyenda(A.Rosa, "Canciones guardadas (${u.nGuardadas})", bytes(u.guardadas))
                Leyenda(A.Naranja, "Letras guardadas", bytes(u.letras))
                Leyenda(A.VerdeVivo, "Escuchas y ajustes", bytes(u.datos))
                Leyenda(Color(0xFFFF6B5E), "Caché", bytes(u.cache))
                Leyenda(A.Indigo, "La app", bytes(u.app))
            }
        }
        seccion("Opciones para liberar espacio", "Las letras borradas se vuelven a buscar al sonar cada canción")
        item {
            Column {
                if (com.nocheconfy.apolus.red.Red.disponible) {
                    BotonAncho("Quitar las canciones guardadas", bytes(u.guardadas), peligro = true, habilitado = u.guardadas > 0) { quitarGuardadas = true }
                }
                BotonAncho("Borrar letras guardadas", bytes(u.letras), peligro = true, habilitado = u.letras > 0) {
                    alcance.launch {
                        withContext(Dispatchers.IO) { File(ctx.filesDir, "letras").deleteRecursively() }
                        Letras.olvidar()
                        vuelta++
                        Avisos.decir("Letras borradas")
                    }
                }
                BotonAncho("Vaciar la caché", bytes(u.cache), peligro = true, habilitado = u.cache > 0) {
                    alcance.launch {
                        withContext(Dispatchers.IO) { ctx.cacheDir.listFiles()?.forEach { it.deleteRecursively() } }
                        vuelta++
                        Avisos.decir("Caché vaciada")
                    }
                }
            }
        }
        item { Text("¿Cambias de móvil? Llévate todo contigo", style = cuerpo(17, A.Texto, FontWeight.SemiBold),
            modifier = Modifier.padding(start = 4.dp, top = 26.dp)) }
        item {
            Text("Lo escuchado, tus favoritas, las letras sincronizadas y los ajustes, en un archivo.", style = cuerpo(13, A.Tenue),
                modifier = Modifier.padding(start = 4.dp, top = 2.dp))
        }
        item {
            Column {
                BotonAncho("Exportar tus datos") {
                    guardar.launch("apolus-" + SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date()) + ".json")
                }
                BotonAncho("Importar datos", peligro = true) { abrir.launch(arrayOf("application/json", "text/plain", "*/*")) }
            }
        }
    }
    importar?.let { texto ->
        Confirmar("¿Importar la copia?", "Sustituye lo escuchado, tus favoritas, las sincronías y los ajustes de este móvil por los del archivo.",
            "Importar", { importar = null }) {
            importar = null
            val r = runCatching { Copia.restaurar(texto) }.getOrNull()
            if (r == null) Avisos.decir("Ese archivo no es una copia de Apolus")
            else {
                r.interfaz?.let { i ->
                    i.optString("estilo").takeIf { it.isNotBlank() }?.let { Preferencias.ponerEstilo(ctx, it) }
                    i.optString("etiqueta").takeIf { it.isNotBlank() }?.let { Preferencias.ponerEtiqueta(ctx, it) }
                    Preferencias.ponerTextoPropio(ctx, i.optString("textoPropio"))
                    if (i.has("profundidad")) Preferencias.ponerProfundidad(ctx, i.optBoolean("profundidad"))
                }
                Avisos.decir("Copia importada: ${r.encontradas} canciones encontradas" + if (r.perdidas > 0) ", ${r.perdidas} no están" else "")
                vuelta++
            }
        }
    }
}

// ---------------------------------------------------------------- Conexiones

@Composable
private fun ConexionesPantalla(nav: Navegacion) {
    val ctx = LocalContext.current
    val vaitor = remember { ctx.packageManager.getLaunchIntentForPackage("com.nocheconfy.vaitor") }
    PaginaAjuste(nav, "Conexiones") {
        item {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Bloque).padding(22.dp)) {
                Canvas(Modifier.size(width = 190.dp, height = 70.dp)) {
                    val g = 2.2f * density
                    val c = Color.White.copy(alpha = 0.7f)
                    drawRoundRect(c, Offset(0f, 6f * density), Size(34f * density, 58f * density), CornerRadius(8f * density), style = Stroke(g))
                    val flecha = androidx.compose.ui.graphics.Path().apply {
                        moveTo(50f * density, 35f * density); lineTo(92f * density, 35f * density)
                        moveTo(84f * density, 28f * density); lineTo(92f * density, 35f * density); lineTo(84f * density, 42f * density)
                    }
                    drawPath(flecha, c, style = Stroke(g, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(7f, 6f))))
                    drawRoundRect(c, Offset(108f * density, 8f * density), Size(80f * density, 48f * density), CornerRadius(8f * density), style = Stroke(g))
                    drawLine(c, Offset(136f * density, 64f * density), Offset(160f * density, 64f * density), strokeWidth = g)
                }
                Text("Lo que suena en Apolus llega a tus otros aparatos sin configurar nada en la app.",
                    style = cuerpo(16, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(top = 16.dp))
            }
        }
        seccion("Tu PC")
        item {
            Tarjeta {
                FilaIr(Ic.Pc, A.Turquesa, "Elysium",
                    if (vaitor != null) "Con Vaitor y «Música en el PC» activado, Elysium enseña la canción, la letra y los mandos"
                    else "Instala Vaitor en el móvil para ver y controlar Apolus desde Elysium",
                    valor = if (vaitor != null) "Abrir Vaitor" else null, habilitada = vaitor != null) {
                    vaitor?.let { ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }
        seccion("En el móvil y lo que lleves puesto")
        item {
            Tarjeta {
                FilaInfo(Ic.Auriculares, A.Violeta, "Auriculares y reloj", "Sus botones pausan, siguen y pasan de canción")
                FilaInfo(Ic.Movil, A.Azul, "Pantalla de bloqueo", "La portada y los mandos, en la notificación")
                FilaIr(Ic.Bluetooth, A.Celeste, "Bluetooth", "Conectar unos auriculares o un altavoz") {
                    runCatching { ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Acerca de

@Composable
private fun AcercaDePantalla(nav: Navegacion) {
    val ctx = LocalContext.current
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "" }
    PaginaAjuste(nav, "Acerca de") {
        item {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                IconoApp(Op.icono.v, 96.dp, Modifier.border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(27.dp)))
                Text("Apolus", style = titulo(34), modifier = Modifier.padding(top = 14.dp))
                Text("Versión $version", style = cuerpo(14, A.Suave))
            }
        }
        item { FilaRecorrido(nav) }
        item { Spacer(Modifier.height(10.dp)) }
        item { FilaOdisea() }
        item {
            Tarjeta {
                FilaInfo(Ic.Nota, A.Turquesa, "Tu música", "Lee los archivos de música del móvil; no sube nada a ningún sitio")
                FilaInfo(Ic.Letra, A.Violeta, "Letras", "LyricsPlus (palabra a palabra) y LRCLIB, gratis y sin cuenta")
                FilaInfo(Ic.Chispa, A.Violeta, "Música hecha con IA", "La etiqueta de YouTube y la lista abierta de spotify-ai-blocker (CennoxX, licencia MIT)")
                FilaInfo(Ic.Escudo, A.VerdeVivo, "Sin anuncios, y la cuenta es opcional", "Lo escuchado se queda en este móvil")
            }
        }
        item {
            Text("Hecho con Media3 (ExoPlayer) y Haze.", style = cuerpo(13, A.Tenue), textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 18.dp))
        }
    }
}

