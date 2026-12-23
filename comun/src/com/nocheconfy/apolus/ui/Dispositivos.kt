// Tus aparatos en la interfaz (ver Enlace):
//  · «Escuchar en»: el panel que sale del botón de aparatos del reproductor (como el de Spotify Connect): este aparato
//    y los enlazados, con lo que suena en cada uno; tocar uno pasa allí la música (o lo manda, si aquí no suena nada).
//  · los avisos de enlazar: el código de 6 cifras en las dos pantallas, y «Enlazar» en el que recibe la petición.
//  · la página Ajustes › Dispositivos: el nombre de este aparato, los enlazados, los que hay cerca y «Conectar por IP».
//  · la tira «Sonando en «PC»» de los reproductores mientras mandas otro aparato.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.window.Dialog
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.enlace.Enlace
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Atras
import com.nocheconfy.apolus.plataforma.Dispositivo
import com.nocheconfy.apolus.plataforma.EnlaceAparato
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.plataforma.pantalla
import kotlinx.coroutines.delay

/** Si está abierto «Escuchar en». */
object PanelAparatos {
    var abierto by mutableStateOf(false)
}

fun iconoDeAparato(tipo: String): ImageVector = when (tipo) {
    "pc" -> Ic.Pc
    "tablet" -> Ic.Tableta
    else -> Ic.Movil
}

private fun esteAparato(tipo: String) = when (tipo) {
    "pc" -> "Este PC"
    "tablet" -> "Esta tablet"
    else -> "Este móvil"
}

/** «el PC», «el móvil»… para las frases. */
private fun elAparato(a: Enlace.Aparato?) = a?.let { "«${it.nombre}»" } ?: "el otro aparato"

/** Lo que va encima de todo: «Escuchar en» y los avisos de enlazar. */
@Composable
fun CapaEnlace(nav: Navegacion) {
    PanelEscucharEn(nav)
    DialogoEnlazando()
    DialogoPeticion()
}

// ---------------------------------------------------------------- el marco de los paneles

/** Un panel encima de todo: en el móvil sube desde abajo; en la tablet y el PC sale en el centro. */
@Composable
private fun Superpuesta(visible: Boolean, alCerrar: () -> Unit, contenido: @Composable ColumnScope.() -> Unit) {
    val ancha = pantalla().ancho >= 600
    Atras(enabled = visible) { alCerrar() }
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(visible, enter = fadeIn(tween(180)), exit = fadeOut(tween(160))) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).pointerInput(Unit) { detectTapGestures { alCerrar() } })
        }
        AnimatedVisibility(
            visible, Modifier.align(if (ancha) Alignment.Center else Alignment.BottomCenter),
            enter = if (ancha) fadeIn(tween(160)) + scaleIn(tween(240, easing = Salida), initialScale = 0.96f)
            else slideInVertically(tween(320, easing = Salida)) { it / 2 } + fadeIn(tween(160)),
            exit = if (ancha) fadeOut(tween(140)) + scaleOut(tween(160), targetScale = 0.97f)
            else slideOutVertically(tween(220)) { it / 3 } + fadeOut(tween(180)),
        ) {
            Column(
                Modifier.then(if (ancha) Modifier.widthIn(max = 460.dp).padding(24.dp) else Modifier.fillMaxWidth().navigationBarsPadding().padding(10.dp))
                    .heightIn(max = 640.dp)
                    .clip(RoundedCornerShape(30.dp)).background(Color(0xFF1A1A1D)).border(1.dp, A.Linea, RoundedCornerShape(30.dp))
                    .pointerInput(Unit) { detectTapGestures { } }
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 18.dp),
                content = contenido,
            )
        }
    }
}

@Composable
private fun BotonPanel(texto: String, principal: Boolean, modifier: Modifier = Modifier, alTocar: () -> Unit) {
    Box(
        modifier.height(50.dp).pulsable(hundir = 0.96f, alTocar = alTocar).clip(CircleShape)
            .background(if (principal) Color.White else Color.White.copy(alpha = 0.1f)),
        contentAlignment = Alignment.Center,
    ) { Text(texto, style = cuerpo(15, if (principal) Color.Black else A.Texto, FontWeight.SemiBold)) }
}

/** El código de 6 cifras, grande, como «482 913». */
@Composable
private fun Codigo(codigo: String?) {
    Box(
        Modifier.padding(horizontal = 22.dp).fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.06f))
            .padding(vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(codigo, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "codigo") { c ->
            Text(c?.let { it.take(3) + " " + it.drop(3) } ?: "··· ···", style = titulo(42).copy(letterSpacing = 0.08.em),
                color = if (c == null) A.Tenue else A.Texto)
        }
    }
}

@Composable
private fun IconoGrande(icono: ImageVector, color: Color = A.Texto) {
    Box(Modifier.padding(start = 22.dp, bottom = 14.dp).size(52.dp).clip(RoundedCornerShape(16.dp)).background(color.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center) { Icon(icono, null, Modifier.size(26.dp), tint = color) }
}

// ---------------------------------------------------------------- «Escuchar en»

@Composable
private fun PanelEscucharEn(nav: Navegacion) {
    val abierto = PanelAparatos.abierto
    val ctx = LocalContexto.current
    val aparatos by Enlace.aparatos.collectAsState()
    val ctl by Enlace.controlando.collectAsState()
    val estado by Mando.estado.collectAsState()
    val activo by Enlace.activo.collectAsState()
    if (abierto) DisposableEffect(Unit) {
        Enlace.despertar()
        EnlaceAparato.oirLaRed(ctx, true)
        onDispose { EnlaceAparato.oirLaRed(ctx, false) }
    }
    val cerrar = { PanelAparatos.abierto = false }
    val tipo = Enlace.tipoDe(null)
    Superpuesta(abierto, cerrar) {
        Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 14.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Escuchar en", style = titulo(26))
                Text(if (ctl == null) "Suena aquí" else "Suena en «${Enlace.nombreDe(ctl)}»", style = cuerpo(13, if (ctl == null) A.Tenue else A.Verde))
            }
            BotonIcono(Ic.Cerrar, "Cerrar", tam = 38.dp, iconoTam = 16.dp, fondo = Color.White.copy(alpha = 0.08f)) { cerrar() }
        }
        FilaAparato(
            iconoDeAparato(tipo), esteAparato(tipo),
            when {
                ctl != null -> "Toca para traer la música aquí"
                estado.cancion != null && estado.sonando -> "Sonando «${estado.cancion?.titulo}»"
                estado.cancion != null -> "En pausa"
                else -> "Aquí"
            },
            activo = ctl == null, sonando = ctl == null && estado.sonando,
        ) { Enlace.escucharEn(null); cerrar() }
        val enlazados = aparatos.filter { it.enlazado }
        for (a in enlazados) {
            val s = a.suena
            FilaAparato(
                iconoDeAparato(a.tipo), a.nombre,
                when {
                    !a.conectado -> "Sin conexión"
                    s?.cancion != null && s.sonando -> "Sonando «${s.cancion.titulo}»"
                    s?.cancion != null -> "En pausa: «${s.cancion.titulo}»"
                    s?.controla != null -> "Mandando otro aparato"
                    else -> "Disponible"
                },
                activo = ctl == a.id, sonando = ctl == a.id && s?.sonando == true, habilitada = a.conectado,
            ) { Enlace.escucharEn(a.id); cerrar() }
        }
        val cerca = aparatos.filter { !it.enlazado }
        if (cerca.isNotEmpty()) {
            Text("CERCA, SIN ENLAZAR", style = cuerpo(12, A.Tenue, FontWeight.Bold), modifier = Modifier.padding(start = 22.dp, top = 14.dp, bottom = 4.dp))
            for (a in cerca) FilaAparato(iconoDeAparato(a.tipo), a.nombre, "En tu Wi-Fi", activo = false, sonando = false, derecha = {
                BotonChico("Enlazar") { Enlace.enlazar(a.id) }
            }, alTocar = null)
        }
        if (enlazados.isEmpty() && cerca.isEmpty()) Text(
            if (!activo) "Tus aparatos están apagados en Ajustes › Dispositivos."
            else "Abre Apolus en tu otro aparato, conectado a la misma Wi-Fi, y saldrá aquí para enlazarlo.",
            style = cuerpo(14, A.Suave), modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
        )
        Box(Modifier.padding(horizontal = 22.dp, vertical = 10.dp).fillMaxWidth().height(1.dp).background(A.Linea))
        Row(
            Modifier.fillMaxWidth().clickable { cerrar(); nav.abrir(Pagina.Ajuste(SubAjuste.Dispositivos)) }.padding(horizontal = 22.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Ic.Ajustes, null, Modifier.size(18.dp), tint = A.Suave)
            Text("Ajustes de tus aparatos", style = cuerpo(15, A.Suave, FontWeight.Medium), modifier = Modifier.padding(start = 12.dp).weight(1f))
            Icon(Ic.Derecha, null, Modifier.size(16.dp), tint = A.Tenue)
        }
    }
}

@Composable
private fun BotonChico(texto: String, alTocar: () -> Unit) {
    Box(
        Modifier.height(36.dp).pulsable(hundir = 0.94f, alTocar = alTocar).clip(CircleShape).background(Color.White).padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) { Text(texto, style = cuerpo(14, Color.Black, FontWeight.SemiBold)) }
}

@Composable
private fun FilaAparato(
    icono: ImageVector, nombre: String, detalle: String, activo: Boolean, sonando: Boolean, habilitada: Boolean = true,
    derecha: (@Composable () -> Unit)? = null, alTocar: (() -> Unit)?,
) {
    val color = if (activo) A.Verde else A.Texto
    Row(
        Modifier.fillMaxWidth().alpha(if (habilitada) 1f else 0.42f)
            .then(if (alTocar != null && habilitada) Modifier.pulsable(hundir = 0.98f, alTocar = alTocar) else Modifier)
            .padding(horizontal = 22.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(if (activo) A.Verde.copy(alpha = 0.15f) else Color.White.copy(alpha = 0.07f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icono, null, Modifier.size(22.dp), tint = color) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(nombre, style = cuerpo(16, color, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detalle, style = cuerpo(13, if (activo) A.Verde.copy(alpha = 0.78f) else A.Suave), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            sonando -> Ecualizador(Modifier.size(width = 16.dp, height = 16.dp), A.Verde)
            derecha != null -> derecha()
            activo -> Icon(Ic.Visto, null, Modifier.size(18.dp), tint = A.Verde)
        }
    }
}

// ---------------------------------------------------------------- enlazar

/** Aquí: «Galaxy A57» quiere enlazarse. */
@Composable
private fun DialogoPeticion() {
    val p by Enlace.peticion.collectAsState()
    var ultima by remember { mutableStateOf<Enlace.Peticion?>(null) }
    if (p != null) ultima = p
    val q = ultima ?: return
    Superpuesta(p != null, { Enlace.responder(false) }) {
        IconoGrande(iconoDeAparato(q.tipo))
        Text("«${q.nombre}» quiere enlazarse", style = titulo(24), modifier = Modifier.padding(horizontal = 22.dp))
        Text(
            "Comprueba que en los dos sale este mismo código. Después podréis pasaros la música y mandaros el uno al otro.",
            style = cuerpo(15, A.Suave), modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 16.dp),
        )
        Codigo(q.codigo)
        Row(Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BotonPanel("Rechazar", false, Modifier.weight(1f)) { Enlace.responder(false) }
            BotonPanel("Enlazar", true, Modifier.weight(1f)) { Enlace.responder(true) }
        }
    }
}

/** En el que pide enlazar: el código, esperando a que digan que sí en el otro. */
@Composable
private fun DialogoEnlazando() {
    val e by Enlace.enlazando.collectAsState()
    var ultimo by remember { mutableStateOf<Enlace.Enlazando?>(null) }
    if (e != null) ultimo = e
    LaunchedEffect(e?.fase) {
        if (e?.fase == Enlace.Fase.Hecho) { delay(1600); Enlace.cancelarEnlace() }
    }
    val q = ultimo ?: return
    Superpuesta(e != null, { Enlace.cancelarEnlace() }) {
        AnimatedContent(q.fase, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "fase") { fase ->
            Column {
                when (fase) {
                    Enlace.Fase.Hecho -> IconoGrande(Ic.Visto, A.Verde)
                    Enlace.Fase.Rechazado, Enlace.Fase.Fallo -> IconoGrande(Ic.Cerrar, A.Rosa)
                    else -> IconoGrande(iconoDeAparato(Enlace.tipoDe(q.id)))
                }
                Text(
                    when (fase) {
                        Enlace.Fase.Conectando -> "Conectando con «${q.nombre}»…"
                        Enlace.Fase.Esperando -> "Acepta en «${q.nombre}»"
                        Enlace.Fase.Hecho -> "Enlazado con «${q.nombre}»"
                        Enlace.Fase.Rechazado -> "«${q.nombre}» no ha aceptado"
                        Enlace.Fase.Fallo -> "No se ha podido enlazar"
                    },
                    style = titulo(24), modifier = Modifier.padding(horizontal = 22.dp),
                )
                Text(
                    when (fase) {
                        Enlace.Fase.Conectando, Enlace.Fase.Esperando -> "Comprueba que allí sale este mismo código y toca «Enlazar»."
                        Enlace.Fase.Hecho -> "Ya puedes pasarle la música desde «Escuchar en»."
                        Enlace.Fase.Rechazado -> "Puedes volver a intentarlo cuando quieras."
                        Enlace.Fase.Fallo -> "Comprueba que los dos estáis en la misma Wi-Fi y que Apolus está abierto en «${q.nombre}»."
                    },
                    style = cuerpo(15, A.Suave), modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 16.dp),
                )
                if (fase == Enlace.Fase.Conectando || fase == Enlace.Fase.Esperando) Codigo(q.codigo)
                if (fase != Enlace.Fase.Hecho) BotonPanel(if (fase == Enlace.Fase.Esperando || fase == Enlace.Fase.Conectando) "Cancelar" else "Cerrar", false,
                    Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp).fillMaxWidth()) { Enlace.cancelarEnlace() }
            }
        }
    }
}

// ---------------------------------------------------------------- en los reproductores

/** El botón de tus aparatos: en verde mientras mandas otro. */
@Composable
fun BotonAparatos(tam: androidx.compose.ui.unit.Dp = 40.dp, iconoTam: androidx.compose.ui.unit.Dp = 18.dp, fondo: Color = Color.White.copy(alpha = 0.1f)) {
    val ctl by Enlace.controlando.collectAsState()
    BotonIcono(Ic.Aparatos, "Escuchar en", tam = tam, iconoTam = iconoTam, fondo = if (ctl != null) A.Verde.copy(alpha = 0.18f) else fondo,
        color = if (ctl != null) A.Verde else A.Texto) { PanelAparatos.abierto = true }
}

/** Si hay algún aparato enlazado (para no enseñar el botón a quien no tiene más que uno). */
@Composable
fun hayAparatos(): Boolean {
    val a by Enlace.aparatos.collectAsState()
    val ctl by Enlace.controlando.collectAsState()
    return ctl != null || a.any { it.enlazado }
}

/** «Sonando en «PC»» (en verde), o null si suena aquí. */
@Composable
fun sonandoEn(): String? {
    val ctl by Enlace.controlando.collectAsState()
    return ctl?.let { "Sonando en «${Enlace.nombreDe(it)}»" }
}

/**
 * La tira de debajo de la barra del PC: «Sonando en «Galaxy A57»» mientras lo mandas; o, si aquí no suena nada y en
 * otro aparato sí, «… está sonando … · Escuchar aquí» (al llegar a casa: un clic y sigue en el PC).
 */
@Composable
fun TiraEnlace() {
    val ctl by Enlace.controlando.collectAsState()
    val aparatos by Enlace.aparatos.collectAsState()
    val estado by Mando.estado.collectAsState()
    val otro = if (ctl == null && !estado.sonando) aparatos.firstOrNull { it.conectado && it.suena?.sonando == true && it.suena.cancion != null } else null
    val texto = when {
        ctl != null -> "Sonando en «${Enlace.nombreDe(ctl)}»"
        otro != null -> "«${otro.nombre}» está sonando «${otro.suena?.cancion?.titulo}»"
        else -> null
    }
    AnimatedVisibility(texto != null, enter = fadeIn(tween(200)) + androidx.compose.animation.expandVertically(tween(260, easing = Salida)),
        exit = fadeOut(tween(160)) + androidx.compose.animation.shrinkVertically(tween(200))) {
        var ultimo by remember { mutableStateOf("") }
        if (texto != null) ultimo = texto
        Row(
            Modifier.fillMaxWidth().height(30.dp).background(if (ctl != null) A.Verde else Color(0xFF1C1C1F))
                .clickable { if (otro != null) Enlace.traerDe(otro.id) else PanelAparatos.abierto = true }
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End,
        ) {
            Icon(Ic.Aparatos, null, Modifier.size(15.dp), tint = if (ctl != null) Color.Black else A.Verde)
            Text(ultimo, style = cuerpo(13, if (ctl != null) Color.Black else A.Texto, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 8.dp))
            if (otro != null) Text("  ·  Escuchar aquí", style = cuerpo(13, A.Verde, FontWeight.Bold))
            // mientras mandas el otro aparato: traer la música a este (allí se pausa)
            val manda = ctl
            if (manda != null) Box(
                Modifier.padding(start = 12.dp).height(22.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.82f))
                    .clickable { Enlace.traerDe(manda) }.padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Escuchar aquí", style = cuerpo(12, A.Verde, FontWeight.Bold), maxLines = 1) }
        }
    }
}

// ---------------------------------------------------------------- Ajustes › Dispositivos

@Composable
fun DispositivosPantalla(nav: Navegacion) {
    val ctx = LocalContexto.current
    DisposableEffect(Unit) {
        Enlace.despertar()
        EnlaceAparato.oirLaRed(ctx, true)
        onDispose { EnlaceAparato.oirLaRed(ctx, false) }
    }
    val aparatos by Enlace.aparatos.collectAsState()
    val nombre by Enlace.miNombre.collectAsState()
    val activo by Enlace.activo.collectAsState()
    var renombrar by remember { mutableStateOf(false) }
    var olvidar by remember { mutableStateOf<Enlace.Aparato?>(null) }
    var porIp by remember { mutableStateOf(false) }
    val ips = remember { Enlace.misIps() }
    val tipo = Enlace.tipoDe(null)
    PaginaAjuste(nav, "Dispositivos") {
        item {
            Text(
                "Tu móvil, tu tablet y tu PC, juntos: pasa la música de uno a otro sin que se corte, manda cualquiera desde los demás " +
                    "y suma en todos lo que escuchas. Solo por tu Wi-Fi, cifrado y sin cuentas.",
                style = cuerpo(15, A.Suave), modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 4.dp),
            )
        }
        seccion("Este aparato")
        item {
            Tarjeta {
                FilaIr(iconoDeAparato(tipo), A.Verde, nombre, "Así lo ven tus otros aparatos", valor = "Cambiar") { renombrar = true }
                FilaSi(Ic.Wifi, A.Celeste, "Visible en tu Wi-Fi", "Para enlazarlo y para que tus aparatos lo manden", op = Op.enlace)
                FilaSi(Ic.Sincronizar, A.Violeta, "Ver lo que suena en otro aparato",
                    if (Dispositivo.escritorio) "Si aquí no suena nada, la barra enseña (y manda) lo que suena en tu móvil o tu tablet"
                    else "Si aquí no suena nada, el reproductor enseña (y manda) lo de tu PC", op = Op.enlaceSeguir)
            }
        }
        val enlazados = aparatos.filter { it.enlazado }
        seccion("Enlazados", if (enlazados.isEmpty()) "Aún ninguno: enlaza uno de los de abajo" else null)
        if (enlazados.isNotEmpty()) item {
            Tarjeta {
                for (a in enlazados) FilaInfo(
                    iconoDeAparato(a.tipo), A.Turquesa, a.nombre,
                    when {
                        !a.conectado -> "Sin conexión ahora"
                        a.suena?.cancion != null -> (if (a.suena.sonando) "Sonando «" else "En pausa: «") + a.suena.cancion.titulo + "»"
                        else -> "Conectado"
                    },
                ) { BotonIcono(Ic.Papelera, "Olvidar «${a.nombre}»", tam = 38.dp, iconoTam = 17.dp, fondo = Color.Transparent, color = A.Tenue) { olvidar = a } }
            }
        }
        val cerca = aparatos.filter { !it.enlazado }
        seccion("Cerca, sin enlazar", "Abre Apolus en el otro aparato, en la misma Wi-Fi")
        item {
            Tarjeta {
                if (cerca.isEmpty()) FilaInfo(Ic.Lupa, A.Tenue, if (activo) "Buscando…" else "Apagado", if (activo) "Saldrán aquí en unos segundos" else "Enciende «Visible en tu Wi-Fi»")
                for (a in cerca) FilaInfo(iconoDeAparato(a.tipo), A.Azul, a.nombre, a.ip) { BotonChico("Enlazar") { Enlace.enlazar(a.id) } }
            }
        }
        seccion("¿No aparece?", "Algunas Wi-Fi (las de invitados, por ejemplo) no dejan que los aparatos se vean solos")
        item {
            Tarjeta {
                FilaIr(Ic.Globo, A.Naranja, "Conectar por su IP", if (ips.isEmpty()) null else "La de este aparato: ${ips.joinToString(" · ")}") { porIp = true }
            }
        }
        item {
            Text(
                "Lo que escuchas en cada aparato se suma en todos: Eco, Olimpo y el tiempo de «Tú» son los de todos tus aparatos enlazados.",
                style = cuerpo(13, A.Tenue), modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 20.dp, bottom = 24.dp),
            )
        }
    }
    if (renombrar) Pregunta("Nombre de este aparato", nombre, "Guardar", { renombrar = false }) { Enlace.renombrar(it); renombrar = false }
    if (porIp) {
        var buscando by remember { mutableStateOf(false) }
        var fallo by remember { mutableStateOf<String?>(null) }
        Pregunta("Conectar por IP", "", if (buscando) "Buscando…" else "Buscar", { porIp = false }, nota = fallo ?: "La que sale en Ajustes › Dispositivos del otro aparato (por ejemplo 192.168.1.20)") { ip ->
            if (ip.isBlank() || buscando) return@Pregunta
            buscando = true
            Enlace.buscarIp(ip) { n ->
                buscando = false
                if (n == null) fallo = "No responde nadie en $ip. ¿Está Apolus abierto allí?" else { porIp = false; Avisos.decir("Encontrado: «$n». Tócalo para enlazarlo") }
            }
        }
    }
    olvidar?.let { a ->
        Confirmar("¿Olvidar «${a.nombre}»?", "Dejará de poder mandar este aparato y de sumar sus escuchas nuevas. Podéis volver a enlazaros cuando queráis.",
            "Olvidar", { olvidar = null }) { Enlace.olvidar(a.id); olvidar = null }
    }
}

/** Una pregunta con un texto que escribir (el nombre, la IP). */
@Composable
private fun Pregunta(titulo: String, inicial: String, boton: String, alCancelar: () -> Unit, nota: String? = null, alAceptar: (String) -> Unit) {
    var texto by remember { mutableStateOf(inicial) }
    Dialog(onDismissRequest = alCancelar) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(30.dp)).background(Color(0xFF1E1E21)).padding(22.dp)) {
            Text(titulo, style = titulo(22))
            BasicTextField(
                texto, { texto = it.take(40) }, singleLine = true, textStyle = cuerpo(17, A.Texto), cursorBrush = SolidColor(A.Texto),
                modifier = Modifier.padding(top = 16.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f))
                    .padding(horizontal = 16.dp, vertical = 14.dp),
            )
            if (nota != null) Text(nota, style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 8.dp, start = 4.dp))
            Row(Modifier.padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BotonPanel("Cancelar", false, Modifier.weight(1f), alCancelar)
                BotonPanel(boton, true, Modifier.weight(1f)) { alAceptar(texto.trim()) }
            }
        }
    }
}
