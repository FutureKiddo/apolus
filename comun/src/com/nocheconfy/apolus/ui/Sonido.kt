// El Laboratorio de sonido (lo que tenía Mochy, hecho a nuestra manera): la habitación vista desde arriba con tus
// altavoces de mentira, que se arrastran a donde quieras (y tú también, y hacia dónde miras); el ecualizador con sus
// puntos; el sonido espacial, el 8D, la reverb y la sonoridad. Todo se oye al momento.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.sonido.Ecualizador
import com.nocheconfy.apolus.sonido.Escena
import com.nocheconfy.apolus.sonido.Fuente
import com.nocheconfy.apolus.sonido.Lab
import com.nocheconfy.apolus.sonido.Laboratorio
import com.nocheconfy.apolus.sonido.Paredes
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private fun cambiar(guardar: Boolean = true, f: (Lab) -> Lab) = Laboratorio.cambiar(guardar, f)

private fun Float.cifra(n: Int = 1) = String.format(java.util.Locale.ROOT, "%.${n}f", this).replace('.', ',')

/** Cuántas cosas del laboratorio están encendidas, dicho para una tarjeta («Escenario y ecualizador»). */
fun resumenLaboratorio(l: Lab): String {
    val on = buildList {
        if (l.escenario) add(l.escena.nombre ?: "Escenario")
        if (l.eq) add("EQ ${l.eqNombre.lowercase()}")
        if (l.espacial) add("Espacial")
        if (l.ochoD) add("8D")
        if (l.reverb) add("Reverb")
        if (l.sonoridad) add("Sonoridad")
    }
    return when (on.size) { 0 -> "Apagado"; 1 -> on[0]; 2 -> on.joinToString(" y "); else -> "${on[0]}, ${on[1]} y ${on.size - 2} más" }
}

@Composable
fun SonidoPantalla(nav: Navegacion) {
    val lab by Laboratorio.ajustes.collectAsState()
    val lista = rememberLazyListState()
    val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 150 } }
    Box(Modifier.fillMaxSize().background(LocalFondo.current)) {
        LazyColumn(Modifier.anchoLectura(940.dp), state = lista, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = RellenoAbajo)) {
            item {
                Column(Modifier.statusBarsPadding().padding(top = 12.dp, bottom = 6.dp)) {
                    BotonAtras(nav)
                    Text("Laboratorio", style = titulo(40), modifier = Modifier.padding(top = 16.dp, start = 4.dp))
                    Row(Modifier.padding(start = 4.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (lab.algo) Box(Modifier.padding(end = 8.dp).size(8.dp).clip(CircleShape).background(A.VerdeVivo))
                        Text(if (lab.algo) resumenLaboratorio(lab) else "Todo apagado: suena la canción tal cual",
                            style = cuerpo(14, A.Suave))
                    }
                    Segmentado(listOf("Con cascos", "Con altavoces"), if (lab.altavoces) 1 else 0, Modifier.padding(top = 18.dp)) { i ->
                        cambiar { it.copy(altavoces = i == 1) }
                    }
                    Text(
                        if (lab.altavoces) "Sin el efecto de «cabeza»: el escenario y el 8D se reparten entre tus dos altavoces."
                        else "Con cascos el escenario suena fuera de tu cabeza: cada oreja oye cada altavoz con su retraso y su sombra.",
                        style = cuerpo(13, A.Tenue), modifier = Modifier.padding(start = 6.dp, top = 8.dp),
                    )
                }
            }
            item { TarjetaEscenario(lab) }
            item { TarjetaEcualizador(lab) }
            item {
                Modulo(Ic.Auriculares, Color(0xFF60A5FA), "Espacial", "Anchura, mono y el cruce para cascos", lab.espacial,
                    { si -> cambiar { it.copy(espacial = si) } }) {
                    FilaDeslizador("Cruce para cascos", if (lab.altavoces) "—" else "${(lab.cruce * 100).roundToInt()} %", lab.cruce, 0f, 1f,
                        "Nada", "Como unos altavoces", habilitado = !lab.altavoces, alSoltar = { Laboratorio.guardarYa() }) { v ->
                        cambiar(false) { it.copy(espacial = true, cruce = v) }
                    }
                    FilaDeslizador("Anchura", "${(lab.anchura * 100).roundToInt()} %", lab.anchura, 0f, 2f, "Mono", "El doble",
                        habilitado = !lab.mono, alSoltar = { Laboratorio.guardarYa() }) { v -> cambiar(false) { it.copy(espacial = true, anchura = v) } }
                    FilaSi(Ic.Volumen, Color(0xFF60A5FA), "Mono", "Lo mismo por los dos lados (un solo auricular)", lab.mono) { si ->
                        cambiar { it.copy(espacial = true, mono = si) }
                    }
                }
            }
            item {
                Modulo(Ic.Orbita, Color(0xFFA78BFA), "8D", "La canción da vueltas alrededor de tu cabeza", lab.ochoD,
                    { si -> cambiar { it.copy(ochoD = si) } }) {
                    FilaDeslizador("Velocidad", "${(1f / lab.ochoVelocidad).cifra()} s por vuelta", lab.ochoVelocidad, 0.03f, 0.5f,
                        "Lenta", "Rápida", alSoltar = { Laboratorio.guardarYa() }) { v -> cambiar(false) { it.copy(ochoD = true, ochoVelocidad = v) } }
                    FilaDeslizador("Profundidad", "${(lab.ochoProfundidad * 100).roundToInt()} %", lab.ochoProfundidad, 0.2f, 1f,
                        "Suave", "Del todo", alSoltar = { Laboratorio.guardarYa() }) { v -> cambiar(false) { it.copy(ochoD = true, ochoProfundidad = v) } }
                    FilaDeslizador("Sala", "${(lab.ochoEco * 100).roundToInt()} %", lab.ochoEco, 0f, 1f, "Seco", "Mucha sala",
                        alSoltar = { Laboratorio.guardarYa() }) { v -> cambiar(false) { it.copy(ochoD = true, ochoEco = v) } }
                }
            }
            item {
                Modulo(Ic.Eco, Color(0xFF34D399), "Reverb", "Como si sonara en otro sitio", lab.reverb,
                    { si -> cambiar { it.copy(reverb = si) } }) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        for ((n, p) in Laboratorio.PRESETS_REVERB) Pastilla(n, lab.reverb && lab.reverbNombre == n) {
                            cambiar { it.copy(reverb = true, reverbNombre = n, reverbTam = p.first, reverbAmortiguado = p.second, reverbMezcla = p.third) }
                        }
                    }
                    FilaDeslizador("Tamaño", "${(lab.reverbTam * 100).roundToInt()} %", lab.reverbTam, 0f, 1f, "Pequeña", "Enorme",
                        alSoltar = { Laboratorio.guardarYa() }) { v -> cambiar(false) { it.copy(reverb = true, reverbTam = v, reverbNombre = "Tuya") } }
                    FilaDeslizador("Color", if (lab.reverbAmortiguado < 0.35f) "Brillante" else if (lab.reverbAmortiguado > 0.65f) "Oscura" else "Natural",
                        lab.reverbAmortiguado, 0f, 1f, "Brillante", "Oscura", alSoltar = { Laboratorio.guardarYa() }) { v ->
                        cambiar(false) { it.copy(reverb = true, reverbAmortiguado = v, reverbNombre = "Tuya") }
                    }
                    FilaDeslizador("Cantidad", "${(lab.reverbMezcla * 100).roundToInt()} %", lab.reverbMezcla, 0f, 0.6f, "Poca", "Mucha",
                        alSoltar = { Laboratorio.guardarYa() }) { v -> cambiar(false) { it.copy(reverb = true, reverbMezcla = v, reverbNombre = "Tuya") } }
                }
            }
            item {
                Modulo(Ic.Volumen, Color(0xFFFBBF24), "Sonoridad", "Más fuerte sin que se rompa", lab.sonoridad,
                    { si -> cambiar { it.copy(sonoridad = si) } }) {
                    FilaDeslizador("Refuerzo", "+${lab.refuerzo.cifra()} dB", lab.refuerzo, 0f, 12f, "0 dB", "+12 dB", paso = 0.5f,
                        alSoltar = { Laboratorio.guardarYa() }) { v -> cambiar(false) { it.copy(sonoridad = true, refuerzo = v) } }
                    FilaDeslizador("Compresión", "${(lab.compresion * 100).roundToInt()} %", lab.compresion, 0f, 1f, "Natural", "Todo igual de fuerte",
                        alSoltar = { Laboratorio.guardarYa() }) { v -> cambiar(false) { it.copy(sonoridad = true, compresion = v) } }
                }
            }
            item {
                Box(Modifier.padding(top = 8.dp)) {
                    BotonAncho("Dejarlo todo como venía", "Apaga todo y vuelve a poner cada cosa en su sitio", peligro = true) { cambiar { Lab() } }
                }
            }
        }
        BarraPlegada(nav, "Laboratorio", plegada)
    }
}

/** Un bloque del laboratorio: su fila con el interruptor y, debajo, sus mandos (apagados se ven más flojos). */
@Composable
private fun Modulo(icono: ImageVector, color: Color, titulo: String, detalle: String, encendido: Boolean, alCambiar: (Boolean) -> Unit,
                   contenido: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(top = 12.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(vertical = 6.dp)) {
        FilaSi(icono, color, titulo, detalle, encendido, alCambiar = alCambiar)
        Column(Modifier.alpha(if (encendido) 1f else 0.55f), content = contenido)
    }
}

// ---------------------------------------------------------------- el escenario

@Composable
private fun TarjetaEscenario(lab: Lab) {
    var elegido by remember { mutableStateOf<String?>(null) }
    Modulo(Ic.Altavoz, Color(0xFFF472B6), "Escenario", "Pon cada parte de la canción donde quieras de la habitación", lab.escenario,
        { si -> cambiar { it.copy(escenario = si) } }) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((n, e) in Laboratorio.ESCENAS) Pastilla(n, lab.escenario && lab.escena.nombre == n) { cambiar { it.copy(escenario = true, escena = e) } }
            if (lab.escena.nombre == null) Pastilla("La tuya", true) { cambiar { it.copy(escenario = true) } }
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val total = maxWidth
            val ancho = total >= 680.dp
            if (ancho) {
                Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp)) {
                    Habitacion(lab, elegido, { elegido = it }, Modifier.weight(1.15f).height(470.dp))
                    Column(Modifier.weight(1f).padding(start = 4.dp)) { MandosEscenario(lab, elegido) }
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Habitacion(lab, elegido, { elegido = it }, Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(total * 1.18f))
                    MandosEscenario(lab, elegido)
                }
            }
        }
    }
}

@Composable
private fun MandosEscenario(lab: Lab, elegido: String?) {
    val e = lab.escena
    val a = e.altavoces.firstOrNull { it.fuente.name == elegido }
    fun conAltavoz(f: Fuente, guardar: Boolean, cambio: (com.nocheconfy.apolus.sonido.Altavoz) -> com.nocheconfy.apolus.sonido.Altavoz) =
        cambiar(guardar) { l -> l.copy(escenario = true, escena = l.escena.copy(nombre = null, altavoces = l.escena.altavoces.map { if (it.fuente == f) cambio(it) else it })) }
    when {
        a != null -> {
            Row(Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(a.fuente.color)))
                Text(a.fuente.nombre, style = cuerpo(17, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 10.dp))
                Text(" · ${detalleFuente(a.fuente)}", style = cuerpo(13, A.Tenue))
            }
            FilaDeslizador("Altura", "${(a.y * e.alto).cifra()} m", a.y, 0f, 1f, "En el suelo", "En el techo", alSoltar = { Laboratorio.guardarYa() }) { v ->
                conAltavoz(a.fuente, false) { it.copy(y = v) }
            }
            FilaDeslizador("Volumen", (if (a.db > 0) "+" else "") + "${a.db.cifra()} dB", a.db, -12f, 6f, "−12 dB", "+6 dB", paso = 0.5f,
                alSoltar = { Laboratorio.guardarYa() }) { v -> conAltavoz(a.fuente, false) { it.copy(db = v) } }
            FilaSi(Ic.Mudo, Color(a.fuente.color), "Silenciar", "Quita esta parte de la canción", a.mudo) { si -> conAltavoz(a.fuente, true) { it.copy(mudo = si) } }
        }
        elegido == "tu" -> {
            Text("Tú", style = cuerpo(17, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 16.dp, top = 12.dp))
            FilaDeslizador("Mirando hacia", giroTexto(e.oyente.giro), e.oyente.giro, -180f, 180f, "Atrás por la izquierda", "Atrás por la derecha",
                paso = 5f, alSoltar = { Laboratorio.guardarYa() }) { v ->
                cambiar(false) { l -> l.copy(escenario = true, escena = l.escena.copy(nombre = null, oyente = l.escena.oyente.copy(giro = v))) }
            }
            FilaDeslizador("Altura de tus oídos", "${(e.oyente.y * e.alto).cifra()} m", e.oyente.y, 0.05f, 0.9f, "Tumbado", "En lo alto",
                alSoltar = { Laboratorio.guardarYa() }) { v ->
                cambiar(false) { l -> l.copy(escenario = true, escena = l.escena.copy(nombre = null, oyente = l.escena.oyente.copy(y = v))) }
            }
        }
        else -> Text(
            "Arrastra los altavoces (y a ti mismo) por la habitación. Toca uno para cambiar su altura y su volumen; " +
                "gira la cabeza con el punto que tiene delante.",
            style = cuerpo(13, A.Tenue), modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp),
        )
    }
    Text("La habitación", style = cuerpo(15, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 16.dp, top = 16.dp))
    FilaDeslizador("Tamaño", "${e.ancho.cifra()} × ${e.fondo.cifra()} m", e.tam, 0f, 1f, "Un cuarto", "Un pabellón", alSoltar = { Laboratorio.guardarYa() }) { v ->
        cambiar(false) { l -> l.copy(escenario = true, escena = l.escena.copy(nombre = null, tam = v)) }
    }
    Segmentado(Paredes.entries.map { it.nombre }, e.paredes.ordinal, Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) { i ->
        cambiar { l -> l.copy(escenario = true, escena = l.escena.copy(nombre = null, paredes = Paredes.entries[i])) }
    }
    FilaDeslizador("Cuánto se oye la sala", "${(e.sala * 100).roundToInt()} %", e.sala, 0f, 1f, "Nada", "Mucho", alSoltar = { Laboratorio.guardarYa() }) { v ->
        cambiar(false) { l -> l.copy(escenario = true, escena = l.escena.copy(nombre = null, sala = v)) }
    }
}

private fun detalleFuente(f: Fuente) = when (f) {
    Fuente.Voz -> "las voces y lo que va por el medio"
    Fuente.Centro -> "el resto de lo del centro"
    Fuente.Izquierda -> "lo que va por la izquierda"
    Fuente.Derecha -> "lo que va por la derecha"
    Fuente.Ambiente -> "lo que envuelve"
    Fuente.Graves -> "por debajo de 120 Hz"
}

private fun giroTexto(g: Float): String = when {
    abs(g) < 3f -> "De frente"
    abs(g) > 177f -> "Hacia atrás"
    g > 0 -> "${g.roundToInt()}° a la derecha"
    else -> "${(-g).roundToInt()}° a la izquierda"
}

/** Dónde cae la habitación dentro del lienzo (y de un sitio a otro). */
private class Plano(val izq: Float, val arriba: Float, val ancho: Float, val alto: Float, val elevar: Float) {
    fun x(v: Float) = izq + (v + 1f) / 2f * ancho
    fun y(z: Float) = arriba + (1f - (z + 1f) / 2f) * alto
    fun aX(px: Float) = ((px - izq) / ancho * 2f - 1f).coerceIn(-1f, 1f)
    fun aZ(py: Float) = (1f - (py - arriba) / alto * 2f).coerceIn(-1f, 1f)
}

private fun plano(w: Float, h: Float, e: Escena, margen: Float, elevar: Float): Plano {
    val r = e.fondo / e.ancho
    val aw = min(w - 2 * margen, (h - 2 * margen) / r)
    val ah = aw * r
    return Plano((w - aw) / 2f, (h - ah) / 2f, aw, ah, elevar)
}

/** La habitación desde arriba: los altavoces flotan a su altura (su sombra en el suelo) y tú, con tu cabeza. */
@Composable
private fun Habitacion(lab: Lab, elegido: String?, alElegir: (String?) -> Unit, modifier: Modifier) {
    val actual by rememberUpdatedState(lab.escena)
    val elegir by rememberUpdatedState(alElegir)
    val medidor = rememberTextMeasurer()
    val ondas = rememberInfiniteTransition(label = "ondas")
    val t by ondas.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "t")
    val encendido = lab.escenario
    Canvas(
        modifier.pointerInput(Unit) {
            awaitEachGesture {
                val abajo = awaitFirstDown(requireUnconsumed = false)
                val e = actual
                val p = plano(size.width.toFloat(), size.height.toFloat(), e, 24.dp.toPx(), 26.dp.toPx())
                val cabeza = Offset(p.x(e.oyente.x), p.y(e.oyente.z) - e.oyente.y * p.elevar)
                val g = Math.toRadians(e.oyente.giro.toDouble())
                val asa = cabeza + Offset(sin(g).toFloat(), -cos(g).toFloat()) * 40.dp.toPx()
                // qué se ha tocado: el asa para girar, un altavoz o tu cabeza
                var cual: String? = null
                var agarre = Offset.Zero
                if ((abajo.position - asa).getDistance() < 18.dp.toPx()) cual = "giro"
                if (cual == null) {
                    var mejor = 26.dp.toPx()
                    for (a in e.altavoces) {
                        val c = Offset(p.x(a.x), p.y(a.z) - a.y * p.elevar)
                        val d = (abajo.position - c).getDistance()
                        if (d < mejor) { mejor = d; cual = a.fuente.name; agarre = abajo.position - c }
                    }
                }
                if (cual == null && (abajo.position - cabeza).getDistance() < 26.dp.toPx()) { cual = "tu"; agarre = abajo.position - cabeza }
                if (cual == null) {
                    if (waitForUpOrCancellation() != null) elegir(null)
                    return@awaitEachGesture
                }
                abajo.consume()
                if (cual != "giro") elegir(cual)
                var movido = false
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                    if (!c.pressed) break
                    if (c.positionChange() == Offset.Zero) continue
                    c.consume()
                    movido = true
                    val ahora = actual
                    val pos = c.position - agarre
                    when (cual) {
                        "giro" -> {
                            val h = Offset(p.x(ahora.oyente.x), p.y(ahora.oyente.z) - ahora.oyente.y * p.elevar)
                            val v = c.position - h
                            val grados = Math.toDegrees(atan2(v.x.toDouble(), (-v.y).toDouble())).toFloat()
                            val redondo = (grados / 5f).roundToInt() * 5f
                            cambiar(false) { l -> l.copy(escenario = true, escena = l.escena.copy(nombre = null, oyente = l.escena.oyente.copy(giro = redondo))) }
                        }
                        "tu" -> {
                            val x = p.aX(pos.x); val z = p.aZ(pos.y + ahora.oyente.y * p.elevar)
                            cambiar(false) { l -> l.copy(escenario = true, escena = l.escena.copy(nombre = null, oyente = l.escena.oyente.copy(x = x, z = z))) }
                        }
                        else -> {
                            val f = Fuente.valueOf(cual!!)
                            val alt = ahora.altavoces.first { it.fuente == f }
                            val x = p.aX(pos.x); val z = p.aZ(pos.y + alt.y * p.elevar)
                            cambiar(false) { l ->
                                l.copy(escenario = true, escena = l.escena.copy(nombre = null,
                                    altavoces = l.escena.altavoces.map { if (it.fuente == f) it.copy(x = x, z = z) else it }))
                            }
                        }
                    }
                }
                if (movido) Laboratorio.guardarYa()
            }
        },
    ) {
        val e = lab.escena
        val p = plano(size.width, size.height, e, 24.dp.toPx(), 26.dp.toPx())
        val fuerza = if (encendido) 1f else 0.55f
        // el suelo, con una rejilla de un metro
        drawRoundRect(Color(0xFF101012), Offset(p.izq, p.arriba), Size(p.ancho, p.alto), CornerRadius(18.dp.toPx()))
        val metro = p.ancho / e.ancho
        var gx = p.izq + metro
        while (gx < p.izq + p.ancho - 1) { drawLine(Color.White.copy(alpha = 0.035f), Offset(gx, p.arriba), Offset(gx, p.arriba + p.alto), 1f); gx += metro }
        var gy = p.arriba + metro
        while (gy < p.arriba + p.alto - 1) { drawLine(Color.White.copy(alpha = 0.035f), Offset(p.izq, gy), Offset(p.izq + p.ancho, gy), 1f); gy += metro }
        drawRoundRect(Color.White.copy(alpha = 0.16f), Offset(p.izq, p.arriba), Size(p.ancho, p.alto), CornerRadius(18.dp.toPx()), style = Stroke(1.2.dp.toPx()))
        // delante y detrás, fuera de la habitación (dentro los taparían los altavoces)
        rotulo(medidor, "DELANTE", Offset(p.izq + p.ancho / 2, p.arriba - 11.dp.toPx()), cuerpo(10, A.Tenue, FontWeight.SemiBold))
        rotulo(medidor, "DETRÁS", Offset(p.izq + p.ancho / 2, p.arriba + p.alto + 11.dp.toPx()), cuerpo(10, A.Tenue, FontWeight.SemiBold))

        val o = e.oyente
        val cabeza = Offset(p.x(o.x), p.y(o.z) - o.y * p.elevar)
        val r = 16.dp.toPx()

        // del más bajo al más alto (los altos tapan a los bajos)
        val orden = e.altavoces.sortedBy { it.y }
        for (a in orden) {
            val col = Color(a.fuente.color)
            val suelo = Offset(p.x(a.x), p.y(a.z))
            val c = Offset(suelo.x, suelo.y - a.y * p.elevar)
            if (!a.mudo) drawLine(col.copy(alpha = 0.10f * fuerza), c, cabeza, 1.5.dp.toPx())
            if (a.fuente == Fuente.Ambiente) {
                // el ambiente son dos puntos separados
                val ia = Offset(p.x((a.x - 0.42f).coerceIn(-0.98f, 0.98f)), c.y); val da = Offset(p.x((a.x + 0.42f).coerceIn(-0.98f, 0.98f)), c.y)
                drawLine(col.copy(alpha = 0.35f * fuerza), ia, da, 2.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 5.dp.toPx())))
                drawCircle(col.copy(alpha = 0.55f * fuerza), 4.dp.toPx(), ia); drawCircle(col.copy(alpha = 0.55f * fuerza), 4.dp.toPx(), da)
            }
            drawOval(Color.Black.copy(alpha = 0.55f), Offset(suelo.x - r * 0.9f, suelo.y - r * 0.32f), Size(r * 1.8f, r * 0.64f))
            if (a.y > 0.04f) drawLine(col.copy(alpha = 0.3f * fuerza), suelo, c, 1.5.dp.toPx())
            if (encendido && !a.mudo) {
                val fase = (t + a.fuente.ordinal * 0.17f) % 1f
                drawCircle(col.copy(alpha = (1f - fase) * 0.28f), r + fase * 30.dp.toPx(), c, style = Stroke(1.5.dp.toPx()))
            }
            if (a.mudo) {
                drawCircle(Color(0xFF1C1C1F), r, c)
                drawCircle(col.copy(alpha = 0.6f), r, c, style = Stroke(2.dp.toPx()))
            } else drawCircle(col.copy(alpha = if (encendido) 1f else 0.6f), r, c)
            if (elegido == a.fuente.name) drawCircle(Color.White, r + 5.dp.toPx(), c, style = Stroke(2.dp.toPx()))
            rotulo(medidor, a.fuente.corto, c, cuerpo(14, if (a.mudo) col else Color.Black, FontWeight.Bold))
        }

        // tú: la cabeza vista desde arriba, mirando hacia [giro], con el asa para girar
        val g = Math.toRadians(o.giro.toDouble())
        val asa = cabeza + Offset(sin(g).toFloat(), -cos(g).toFloat()) * 40.dp.toPx()
        drawOval(Color.Black.copy(alpha = 0.55f), Offset(cabeza.x - r, cabeza.y + o.y * p.elevar - r * 0.35f), Size(r * 2, r * 0.7f))
        drawLine(Color.White.copy(alpha = 0.4f), cabeza, asa, 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx())))
        drawCircle(Color.White.copy(alpha = 0.18f), 9.dp.toPx(), asa)
        drawCircle(Color.White, 5.dp.toPx(), asa)
        rotate(o.giro, cabeza) {
            val rr = 15.dp.toPx()
            // las orejas y la nariz
            drawRoundRect(Color(0xFFD8D8DC), Offset(cabeza.x - rr - 3.dp.toPx(), cabeza.y - 5.dp.toPx()), Size(6.dp.toPx(), 10.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRoundRect(Color(0xFFD8D8DC), Offset(cabeza.x + rr - 3.dp.toPx(), cabeza.y - 5.dp.toPx()), Size(6.dp.toPx(), 10.dp.toPx()), CornerRadius(3.dp.toPx()))
            val nariz = Path().apply {
                moveTo(cabeza.x - 5.dp.toPx(), cabeza.y - rr + 2.dp.toPx()); lineTo(cabeza.x, cabeza.y - rr - 6.dp.toPx())
                lineTo(cabeza.x + 5.dp.toPx(), cabeza.y - rr + 2.dp.toPx()); close()
            }
            drawPath(nariz, Color.White)
            drawCircle(Color.White, rr, cabeza)
        }
        if (elegido == "tu") drawCircle(Color.White, 21.dp.toPx(), cabeza, style = Stroke(2.dp.toPx()))
        rotulo(medidor, "TÚ", cabeza, cuerpo(10, Color.Black, FontWeight.Bold))
        val medidas = "${e.ancho.cifra()} × ${e.fondo.cifra()} m · ${e.alto.cifra()} m de alto"
        val m = medidor.measure(medidas, cuerpo(11, A.Tenue))
        drawText(m, topLeft = Offset(p.izq + 12.dp.toPx(), p.arriba + 10.dp.toPx()))
    }
}

private fun DrawScope.rotulo(medidor: TextMeasurer, texto: String, centro: Offset, estilo: TextStyle) {
    val m = medidor.measure(texto, estilo)
    drawText(m, topLeft = Offset(centro.x - m.size.width / 2f, centro.y - m.size.height / 2f))
}

// ---------------------------------------------------------------- el ecualizador

private val FRECUENCIAS = DoubleArray(120) { 20.0 * Math.pow(1000.0, it / 119.0) }
private val NOMBRES_BANDA = listOf("31", "62", "125", "250", "500", "1k", "2k", "4k", "8k", "16k")

@Composable
private fun TarjetaEcualizador(lab: Lab) {
    Modulo(Ic.Ecualizador, Color(0xFFF87171), "Ecualizador", "10 bandas, arrastra los puntos", lab.eq, { si -> cambiar { it.copy(eq = si) } }) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((n, g) in Laboratorio.PRESETS_EQ) Pastilla(n, lab.eq && lab.eqNombre == n) { cambiar { it.copy(eq = true, eqNombre = n, eqGanancias = g) } }
            if (lab.eqNombre == "Personal") Pastilla("Personal", lab.eq) { cambiar { it.copy(eq = true) } }
        }
        GraficaEq(lab)
        FilaSi(Ic.Escudo, Color(0xFFF87171), "Que no sature", "Baja el volumen lo que suben las bandas", lab.eqAuto) { si -> cambiar { it.copy(eqAuto = si) } }
    }
}

@Composable
private fun GraficaEq(lab: Lab) {
    val g = lab.eqGanancias
    val curva = remember(g) { Ecualizador.curva(g, FRECUENCIAS) }
    var tocando by remember { mutableIntStateOf(-1) }
    val medidor = rememberTextMeasurer()
    val encendido = lab.eq
    fun xDe(f: Double, w: Float, m: Float) = m + (log10(f / 20.0) / 3.0).toFloat() * (w - 2 * m)
    Canvas(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(220.dp).pointerInput(Unit) {
            awaitEachGesture {
                val abajo = awaitFirstDown(requireUnconsumed = false)
                val w = size.width.toFloat(); val h = size.height.toFloat(); val m = 22.dp.toPx()
                val banda = (0 until 10).minBy { abs(xDe(Laboratorio.BANDAS[it], w, m) - abajo.position.x) }
                val arriba = 26.dp.toPx(); val abajoBorde = h - 26.dp.toPx()
                val medio = (arriba + abajoBorde) / 2; val porDb = (abajoBorde - arriba) / 2 / 12f
                abajo.consume()
                tocando = banda
                var movido = false
                while (true) {
                    val ev = awaitPointerEvent()
                    val c = ev.changes.firstOrNull { it.id == abajo.id } ?: break
                    if (!c.pressed) break
                    if (c.positionChange() == Offset.Zero) continue
                    c.consume(); movido = true
                    val db = (((medio - c.position.y) / porDb).coerceIn(-12f, 12f) * 2f).roundToInt() / 2f
                    cambiar(false) { l -> l.copy(eq = true, eqNombre = "Personal", eqGanancias = l.eqGanancias.toMutableList().also { it[banda] = db }) }
                }
                tocando = -1
                if (movido) Laboratorio.guardarYa()
            }
        },
    ) {
        val w = size.width; val h = size.height; val m = 22.dp.toPx()
        val arriba = 26.dp.toPx(); val abajo = h - 26.dp.toPx()
        val medio = (arriba + abajo) / 2; val porDb = (abajo - arriba) / 2 / 12f
        val tinta = if (encendido) 1f else 0.5f
        for (db in listOf(-12, -6, 0, 6, 12)) {
            val y = medio - db * porDb
            drawLine(Color.White.copy(alpha = if (db == 0) 0.16f else 0.05f), Offset(m, y), Offset(w - m, y), 1f)
        }
        val camino = Path()
        val relleno = Path().apply { moveTo(xDe(FRECUENCIAS[0], w, m), medio) }
        for (k in FRECUENCIAS.indices) {
            val x = xDe(FRECUENCIAS[k], w, m)
            val y = medio - curva[k].coerceIn(-14f, 14f) * porDb
            if (k == 0) camino.moveTo(x, y) else camino.lineTo(x, y)
            relleno.lineTo(x, y)
        }
        relleno.lineTo(xDe(FRECUENCIAS.last(), w, m), medio); relleno.close()
        drawPath(relleno, Brush.verticalGradient(listOf(Color(0xFFF87171).copy(alpha = 0.32f * tinta), Color(0xFFF87171).copy(alpha = 0.02f)), arriba, abajo))
        drawPath(camino, Color.White.copy(alpha = 0.9f * tinta), style = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round))
        for (i in 0 until 10) {
            val x = xDe(Laboratorio.BANDAS[i], w, m)
            val y = medio - g[i] * porDb
            val activo = tocando == i
            drawCircle(Color(0xFF1C1C1F), (if (activo) 10 else 7).dp.toPx(), Offset(x, y))
            drawCircle(Color.White.copy(alpha = tinta), (if (activo) 10 else 7).dp.toPx(), Offset(x, y), style = Stroke(2.dp.toPx()))
            if (g[i] != 0f || activo) drawCircle(Color.White.copy(alpha = tinta), 3.dp.toPx(), Offset(x, y))
            rotulo(medidor, NOMBRES_BANDA[i], Offset(x, h - 10.dp.toPx()), cuerpo(11, A.Tenue))
            if (activo) rotulo(medidor, (if (g[i] > 0) "+" else "") + g[i].cifra() + " dB", Offset(x, (y - 22.dp.toPx()).coerceAtLeast(10.dp.toPx())),
                cuerpo(12, A.Texto, FontWeight.Bold))
        }
    }
    Spacer(Modifier.height(4.dp))
}
