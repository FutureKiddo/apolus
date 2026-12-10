// Las piezas de Ajustes (como las de Mochy): la página con su título grande que se pliega arriba al bajar, los bloques
// grises con filas, los interruptores, los deslizadores, las tarjetas grandes con dibujo y los botones anchos.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.nocheconfy.apolus.datos.OpSi

/** El gris de los bloques de Ajustes. */
val Bloque = Color(0xFF1C1C1F)
val BloqueClaro = Color(0xFF26262A)

@Composable
fun BotonAtras(nav: Navegacion, modifier: Modifier = Modifier) {
    Box(
        modifier.size(48.dp).clip(CircleShape).background(Color(0xFF2C2C30)).clickable {
            if (nav.pila.isNotEmpty()) nav.pila.removeAt(nav.pila.lastIndex)
        },
        contentAlignment = Alignment.Center,
    ) { Icon(Ic.Atras, "Volver", Modifier.size(20.dp), tint = A.Texto) }
}

/**
 * Una página de Ajustes: el botón de volver, el título grande y lo de dentro. Al bajar, el título se pliega en una
 * barra arriba, al lado del botón (como en Mochy).
 */
@Composable
fun PaginaAjuste(nav: Navegacion, titulo: String, contenido: LazyListScope.() -> Unit) {
    val lista = rememberLazyListState()
    val plegada by remember { derivedStateOf { lista.firstVisibleItemIndex > 0 || lista.firstVisibleItemScrollOffset > 150 } }
    Box(Modifier.fillMaxSize().background(LocalFondo.current)) {
        LazyColumn(Modifier.anchoLectura(860.dp), state = lista, contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = RellenoAbajo)) {
            item {
                Column(Modifier.statusBarsPadding().padding(top = 12.dp, bottom = 18.dp)) {
                    BotonAtras(nav)
                    Text(titulo, style = titulo(40), modifier = Modifier.padding(top = 16.dp, start = 4.dp))
                }
            }
            contenido()
        }
        BarraPlegada(nav, titulo, plegada)
    }
}

@Composable
fun BoxScope.BarraPlegada(nav: Navegacion, titulo: String, visible: Boolean) {
    AnimatedVisibility(visible, Modifier.align(Alignment.TopCenter), enter = fadeIn(tween(180)), exit = fadeOut(tween(180))) {
        Box(
            Modifier.fillMaxWidth().background(
                Brush.verticalGradient(0f to LocalFondo.current, 0.72f to LocalFondo.current.copy(alpha = 0.96f), 1f to Color.Transparent)
            )
        ) {
            Row(
                Modifier.statusBarsPadding().padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 34.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BotonAtras(nav)
                Text(titulo, style = titulo(24), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 14.dp))
            }
        }
    }
}

/** El nombre de un grupo de ajustes («Mientras escuchas», «Letras»…). */
fun LazyListScope.seccion(nombre: String, detalle: String? = null) {
    item {
        Column(Modifier.padding(start = 6.dp, top = 22.dp, bottom = 10.dp)) {
            Text(nombre, style = cuerpo(17, A.Texto, FontWeight.SemiBold))
            if (detalle != null) Text(detalle, style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 2.dp))
        }
    }
}

/** Un bloque gris redondeado con filas dentro. */
@Composable
fun Tarjeta(modifier: Modifier = Modifier, contenido: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Bloque).padding(vertical = 6.dp), content = contenido)
}

/** El circulito del icono de cada fila, con su color. */
@Composable
fun IconoFila(icono: ImageVector, color: Color) {
    Box(Modifier.size(40.dp).clip(CircleShape).background(color.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
        Icon(icono, null, Modifier.size(20.dp), tint = color)
    }
}

@Composable
private fun FilaBase(
    icono: ImageVector?, color: Color, titulo: String, detalle: String?, habilitada: Boolean,
    alTocar: (() -> Unit)?, derecha: @Composable () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().alpha(if (habilitada) 1f else 0.42f)
            .then(if (alTocar != null && habilitada) Modifier.clickable(onClick = alTocar) else Modifier)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icono != null) {
            IconoFila(icono, color)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f).padding(end = 10.dp)) {
            Text(titulo, style = cuerpo(16, A.Texto, FontWeight.SemiBold))
            if (!detalle.isNullOrBlank()) Text(detalle, style = cuerpo(13, A.Suave), modifier = Modifier.padding(top = 1.dp))
        }
        derecha()
    }
}

/** Una fila con su interruptor. */
@Composable
fun FilaSi(icono: ImageVector, color: Color, titulo: String, detalle: String? = null, valor: Boolean, habilitada: Boolean = true,
           alCambiar: (Boolean) -> Unit) {
    FilaBase(icono, color, titulo, detalle, habilitada, { alCambiar(!valor) }) { Interruptor(valor) { if (habilitada) alCambiar(it) } }
}

@Composable
fun FilaSi(icono: ImageVector, color: Color, titulo: String, detalle: String? = null, op: OpSi, habilitada: Boolean = true) {
    FilaSi(icono, color, titulo, detalle, op.v, habilitada) { op.poner(it) }
}

/** Una fila que lleva a otro sitio (con su flecha) o hace algo. */
@Composable
fun FilaIr(icono: ImageVector?, color: Color, titulo: String, detalle: String? = null, valor: String? = null,
           peligro: Boolean = false, habilitada: Boolean = true, flecha: Boolean = true, alTocar: () -> Unit) {
    FilaBase(icono, if (peligro) A.Rosa else color, titulo, detalle, habilitada, alTocar) {
        if (valor != null) Text(valor, style = cuerpo(14, A.Suave), modifier = Modifier.padding(end = 6.dp))
        if (flecha) Icon(Ic.Derecha, null, Modifier.size(18.dp), tint = A.Tenue)
    }
}

/** Una fila de solo lectura (qué hace algo, sin mando). */
@Composable
fun FilaInfo(icono: ImageVector, color: Color, titulo: String, detalle: String? = null, derecha: @Composable () -> Unit = {}) {
    FilaBase(icono, color, titulo, detalle, true, null, derecha)
}

/** El interruptor de Mochy: encendido, gris con la bola blanca; apagado, solo el borde. */
@Composable
fun Interruptor(valor: Boolean, alCambiar: (Boolean) -> Unit) {
    val x by animateDpAsState(if (valor) 26.dp else 4.dp, spring(dampingRatio = 0.7f, stiffness = 600f), label = "bola")
    val bola by animateDpAsState(if (valor) 26.dp else 22.dp, tween(160), label = "tam")
    val pista by animateColorAsState(if (valor) Color(0xFF8A8A90) else Color.Transparent, tween(180), label = "pista")
    Box(
        Modifier.size(width = 56.dp, height = 34.dp).clip(CircleShape).background(pista)
            .border(1.5.dp, if (valor) Color.Transparent else Color(0xFF55555B), CircleShape)
            .clickable { alCambiar(!valor) },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.offset(x = x + (26.dp - bola) / 2).size(bola).clip(CircleShape).background(if (valor) Color.White else Color(0xFF8A8A90)))
    }
}

/**
 * Un deslizador fino (la parte hecha en blanco), como los de Mochy. [valor] va de 0 a 1; se toca o se arrastra.
 */
@Composable
fun Deslizador(valor: Float, modifier: Modifier = Modifier, habilitado: Boolean = true, alSoltar: (() -> Unit)? = null,
               alCambiar: (Float) -> Unit) {
    var arrastrando by remember { mutableStateOf(false) }
    val grosor by animateDpAsState(if (arrastrando) 10.dp else 6.dp, tween(140), label = "grosor")
    BoxWithConstraints(
        modifier.fillMaxWidth().height(30.dp).alpha(if (habilitado) 1f else 0.4f)
            .pointerInput(habilitado) {
                if (!habilitado) return@pointerInput
                detectTapGestures { o -> alCambiar((o.x / size.width).coerceIn(0f, 1f)); alSoltar?.invoke() }
            }
            .pointerInput(habilitado) {
                if (!habilitado) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { o -> arrastrando = true; alCambiar((o.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = { arrastrando = false; alSoltar?.invoke() },
                    onDragCancel = { arrastrando = false },
                ) { c, _ -> c.consume(); alCambiar((c.position.x / size.width).coerceIn(0f, 1f)) }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(grosor).clip(CircleShape).background(Color.White.copy(alpha = 0.16f))) {
            Box(Modifier.fillMaxWidth(valor.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(Color.White))
        }
    }
}

/** Un deslizador con su nombre, su valor a la derecha y lo que hay en cada punta. */
@Composable
fun FilaDeslizador(titulo: String, valorTexto: String, valor: Float, desde: Float, hasta: Float, minimo: String, maximo: String,
                   paso: Float = 0f, habilitado: Boolean = true, icono: ImageVector? = null, color: Color = A.Texto,
                   alSoltar: (() -> Unit)? = null, alCambiar: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().alpha(if (habilitado) 1f else 0.42f).padding(horizontal = 16.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icono != null) {
                IconoFila(icono, color)
                Spacer(Modifier.width(14.dp))
            }
            Text(titulo, style = cuerpo(16, A.Texto, FontWeight.SemiBold), modifier = Modifier.weight(1f))
            Text(valorTexto, style = cuerpo(16, A.Texto, FontWeight.Bold))
        }
        Spacer(Modifier.height(8.dp))
        Deslizador(((valor - desde) / (hasta - desde)).coerceIn(0f, 1f), habilitado = habilitado, alSoltar = alSoltar) { f ->
            var v = desde + f * (hasta - desde)
            if (paso > 0f) v = (Math.round(v / paso) * paso)
            alCambiar(v.coerceIn(desde, hasta))
        }
        Row(Modifier.fillMaxWidth()) {
            Text(minimo, style = cuerpo(12, A.Tenue), modifier = Modifier.weight(1f))
            Text(maximo, style = cuerpo(12, A.Tenue))
        }
    }
}

/** Unas opciones en un carril, la elegida en blanco (como «Bajo · Alto» de Mochy). */
@Composable
fun Segmentado(opciones: List<String>, elegida: Int, modifier: Modifier = Modifier, alElegir: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().clip(CircleShape).background(Color(0xFF111113)).padding(4.dp)) {
        opciones.forEachIndexed { i, o ->
            val si = i == elegida
            Box(
                Modifier.weight(1f).height(40.dp).clip(CircleShape).background(if (si) Color.White else Color.Transparent).clickable { alElegir(i) },
                contentAlignment = Alignment.Center,
            ) { Text(o, style = cuerpo(14, if (si) Color.Black else A.Texto, FontWeight.SemiBold), maxLines = 1) }
        }
    }
}

/**
 * Una tarjeta grande de Audio Lab: arriba, en pequeño y con su punto, cómo está; el nombre en grande; y a la derecha
 * un dibujo de líneas que se sale por el borde.
 */
@Composable
fun TarjetaLab(estado: String, activo: Boolean, nombre: String, alto: Dp = 128.dp, tamNombre: Int = 30,
               dibujo: DrawScope.() -> Unit, alTocar: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(alto).clip(RoundedCornerShape(30.dp)).background(Bloque).clickable(onClick = alTocar)) {
        Canvas(Modifier.fillMaxSize()) { dibujo() }
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (activo) Box(Modifier.padding(end = 8.dp).size(8.dp).clip(CircleShape).background(A.VerdeVivo))
                Text(estado.uppercase(), style = cuerpo(12, A.Suave, FontWeight.SemiBold), letterSpacing = 0.4.sp, maxLines = 1,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.fillMaxWidth(0.72f))
            }
            Text(nombre, style = titulo(tamNombre), maxLines = 2, modifier = Modifier.fillMaxWidth(0.7f))
        }
    }
}

/** Una tarjeta con un valor grande a la izquierda y una vista a la derecha (Personalización). */
@Composable
fun TarjetaVista(titulo: String, valor: String, modifier: Modifier = Modifier, borde: Boolean = false, alTocar: (() -> Unit)? = null,
                 vista: @Composable BoxScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(30.dp)).background(Bloque)
            .then(if (borde) Modifier.border(2.dp, Color.White, RoundedCornerShape(30.dp)) else Modifier)
            .then(if (alTocar != null) Modifier.clickable(onClick = alTocar) else Modifier),
    ) {
        Column(Modifier.weight(1f).fillMaxHeight().padding(22.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Text(titulo, style = cuerpo(16, A.Texto, FontWeight.SemiBold))
            Text(valor, style = titulo(36), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(Modifier.width(150.dp).fillMaxHeight().padding(top = 14.dp, end = 14.dp), content = vista)
    }
}

/** Un botón ancho y redondeado (Almacenamiento); los que borran, en rojo. */
@Composable
fun BotonAncho(texto: String, detalle: String? = null, peligro: Boolean = false, habilitado: Boolean = true, alTocar: () -> Unit) {
    Column(
        Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Bloque)
            .alpha(if (habilitado) 1f else 0.42f)
            .then(if (habilitado) Modifier.clickable(onClick = alTocar) else Modifier).padding(vertical = 18.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(texto, style = cuerpo(16, if (peligro) Color(0xFFFF7A6B) else A.Texto, FontWeight.SemiBold))
        if (detalle != null) Text(detalle, style = cuerpo(12, A.Tenue), modifier = Modifier.padding(top = 2.dp))
    }
}

/** Una barra hecha de trozos de colores (cuánto ocupa cada cosa). */
@Composable
fun BarraUso(trozos: List<Pair<Color, Float>>, fondo: Color = Color(0xFF3A3A3F)) {
    val total = trozos.sumOf { it.second.toDouble() }.toFloat().coerceAtLeast(1e-6f)
    Row(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(fondo)) {
        for ((c, v) in trozos) {
            val f = (v / total).coerceIn(0f, 1f)
            if (f > 0f) Box(Modifier.weight(f.coerceAtLeast(0.008f)).fillMaxHeight().background(c))
        }
        val resto = 1f - trozos.sumOf { (it.second / total).toDouble() }.toFloat()
        if (resto > 0.001f) Spacer(Modifier.weight(resto))
    }
}

@Composable
fun Leyenda(color: Color, nombre: String, valor: String) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).clip(RoundedCornerShape(8.dp)).background(color))
        Text(nombre, style = cuerpo(17, A.Texto, FontWeight.Medium), modifier = Modifier.padding(start = 12.dp).weight(1f))
        Text(valor, style = cuerpo(14, A.Suave))
    }
}

/** Una pregunta antes de borrar algo. */
@Composable
fun Confirmar(titulo: String, texto: String, boton: String, alCancelar: () -> Unit, alAceptar: () -> Unit) {
    Dialog(onDismissRequest = alCancelar) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
            Text(titulo, style = titulo(22))
            Text(texto, style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 8.dp, bottom = 20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(50.dp).clip(CircleShape).background(Color(0xFF2E2E32)).clickable(onClick = alCancelar),
                    contentAlignment = Alignment.Center) { Text("Cancelar", style = cuerpo(15, A.Texto, FontWeight.SemiBold)) }
                Box(Modifier.weight(1f).height(50.dp).clip(CircleShape).background(Color(0xFFFF6B5E)).clickable(onClick = alAceptar),
                    contentAlignment = Alignment.Center) { Text(boton, style = cuerpo(15, Color.Black, FontWeight.SemiBold)) }
            }
        }
    }
}

// ---------------------------------------------------------------- dibujos de líneas (Audio Lab)

private fun DrawScope.linea(a: Offset, b: Offset, g: Float) =
    drawLine(Color.White.copy(alpha = 0.5f), a, b, strokeWidth = g, cap = androidx.compose.ui.graphics.StrokeCap.Round)

/** Tres deslizadores de mesa de mezclas, girados, saliéndose por la derecha. */
fun DrawScope.dibujoEcualizador() {
    val g = 2.6f * density
    val w = size.width
    val h = size.height
    val c = Color.White.copy(alpha = 0.5f)
    rotateDibujo(-14f, Offset(w * 0.85f, h * 0.5f)) {
        drawRoundRect(c, topLeft = Offset(w * 0.68f, h * 0.12f), size = androidx.compose.ui.geometry.Size(w * 0.5f, h * 1.1f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(28 * density), style = androidx.compose.ui.graphics.drawscope.Stroke(g))
        for ((i, y) in listOf(0.55f, 0.48f, 0.4f).withIndex()) {
            val x = w * (0.76f + i * 0.08f)
            linea(Offset(x, h * 0.26f), Offset(x, h * 1.05f), g)
            drawCircle(Color(0xFF1C1C1F), 14 * density, Offset(x, h * y))
            drawCircle(c, 14 * density, Offset(x, h * y), style = androidx.compose.ui.graphics.drawscope.Stroke(g))
        }
    }
}

/** Las letras «FX» de contorno. */
fun DrawScope.dibujoEfectos() {
    val g = 2.2f * density
    val w = size.width
    val h = size.height
    val c = Color.White.copy(alpha = 0.45f)
    val f = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.64f, h * 0.92f); lineTo(w * 0.7f, h * 0.1f); lineTo(w * 0.9f, h * 0.1f); lineTo(w * 0.895f, h * 0.24f)
        lineTo(w * 0.76f, h * 0.24f); lineTo(w * 0.745f, h * 0.44f); lineTo(w * 0.86f, h * 0.44f); lineTo(w * 0.855f, h * 0.58f)
        lineTo(w * 0.74f, h * 0.58f); lineTo(w * 0.715f, h * 0.92f); close()
    }
    drawPath(f, c, style = androidx.compose.ui.graphics.drawscope.Stroke(g))
    linea(Offset(w * 0.93f, h * 0.1f), Offset(w * 1.1f, h * 0.92f), g)
    linea(Offset(w * 1.12f, h * 0.1f), Offset(w * 0.92f, h * 0.92f), g)
}

/** Una onda de sonido (velocidad y tono). */
fun DrawScope.dibujoOnda() {
    val g = 2f * density
    val w = size.width
    val h = size.height
    var x = w * 0.62f
    var k = 0
    while (x < w * 0.96f) {
        val a = (0.18f + 0.3f * kotlin.math.abs(kotlin.math.sin(k * 0.9f))) * h * (if (k % 7 == 3) 0.4f else 1f)
        linea(Offset(x, h / 2 - a / 2), Offset(x, h / 2 + a / 2), g)
        x += 6.5f * density
        k++
    }
}

/** Dos curvas que se cruzan (el fundido). */
fun DrawScope.dibujoFundido() {
    val g = 2.4f * density
    val w = size.width
    val h = size.height
    val c = Color.White.copy(alpha = 0.5f)
    val a = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.7f, h * 0.22f); cubicTo(w * 0.8f, h * 0.22f, w * 0.82f, h * 0.78f, w * 0.94f, h * 0.78f)
    }
    val b = androidx.compose.ui.graphics.Path().apply {
        moveTo(w * 0.7f, h * 0.78f); cubicTo(w * 0.8f, h * 0.78f, w * 0.82f, h * 0.22f, w * 0.94f, h * 0.22f)
    }
    drawPath(a, c, style = androidx.compose.ui.graphics.drawscope.Stroke(g, cap = androidx.compose.ui.graphics.StrokeCap.Round))
    drawPath(b, c, style = androidx.compose.ui.graphics.drawscope.Stroke(g, cap = androidx.compose.ui.graphics.StrokeCap.Round))
}

/** Un altavoz con su cable (la salida de audio). */
fun DrawScope.dibujoSalida() {
    val g = 2.2f * density
    val w = size.width
    val h = size.height
    val c = Color.White.copy(alpha = 0.45f)
    val st = androidx.compose.ui.graphics.drawscope.Stroke(g)
    drawRoundRect(c, Offset(w * 0.74f, h * 0.26f), androidx.compose.ui.geometry.Size(w * 0.1f, h * 0.48f),
        androidx.compose.ui.geometry.CornerRadius(10 * density), style = st)
    drawRoundRect(c, Offset(w * 0.7f, h * 0.36f), androidx.compose.ui.geometry.Size(w * 0.04f, h * 0.28f),
        androidx.compose.ui.geometry.CornerRadius(4 * density), style = st)
    linea(Offset(w * 0.84f, h * 0.5f), Offset(w * 0.96f, h * 0.5f), g)
}

private fun DrawScope.rotateDibujo(grados: Float, pivote: Offset, bloque: DrawScope.() -> Unit) =
    rotate(grados, pivote) { bloque() }

