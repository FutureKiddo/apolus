// La bienvenida (la primera vez que abres Apolus, y una vez a quien ya lo tenía al llegar la 0.24): tu cuenta (crearla,
// entrar con ella o «Ahora no»), los artistas que te gustan (como al empezar en Spotify) y, si quieres, el recorrido
// por la app. Por encima de todo, a pantalla completa; atrás vuelve un paso.
package com.nocheconfy.apolus.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.amigos.Amigos
import com.nocheconfy.apolus.amigos.FalloNube
import com.nocheconfy.apolus.datos.ArtistasFavoritos
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Cancion
import com.nocheconfy.apolus.datos.Demo
import com.nocheconfy.apolus.datos.Op
import com.nocheconfy.apolus.plataforma.Almacen
import com.nocheconfy.apolus.plataforma.Cajon
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.LocalContexto
import com.nocheconfy.apolus.red.Red
import com.nocheconfy.apolus.red.TipoRed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

object Bienvenida {
    enum class Paso { Hola, Crear, Entrar, Artistas, Listo }

    /** Lo que se ve (null: la app). */
    var paso by mutableStateOf<Paso?>(null)

    /** Abierta solo para la cuenta (desde «Tú»): al crearla o entrar, se cierra (sin artistas ni recorrido). */
    var soloCuenta = false

    /** Después de crear la cuenta o entrar con ella. */
    fun dentro() {
        if (soloCuenta) {
            soloCuenta = false
            paso = null
        } else paso = Paso.Artistas
    }

    /** Las capturas no la enseñan sola (solo si se pide). */
    @Volatile var fijada = false

    /** Al abrir Apolus: si aún no la has visto. */
    fun alAbrir() {
        if (!fijada && !Op.bienvenida.v && paso == null) paso = Paso.Hola
    }

    /** Hecha: no vuelve a salir. [recorrido]: y empieza el recorrido. */
    fun acabar(recorrido: Boolean) {
        Op.bienvenida.poner(true)
        paso = null
        if (recorrido) Recorrido.empezar()
    }

    /** Atrás: un paso hacia atrás (en el primero, nada). Devuelve si lo ha hecho. */
    fun atras(): Boolean {
        if (soloCuenta) {
            soloCuenta = false
            paso = null
            return true
        }
        paso = when (paso) {
            Paso.Crear, Paso.Entrar -> Paso.Hola
            Paso.Artistas -> Paso.Hola
            Paso.Listo -> Paso.Artistas
            else -> return false
        }
        return true
    }
}

@Composable
fun CapaBienvenida(nav: Navegacion) {
    val paso = Bienvenida.paso ?: return
    Box(
        Modifier.fillMaxSize().background(A.Negro)
            // lo de debajo no se toca
            .clickable(interactionSource = null, indication = null) {},
    ) {
        FondoTemporada()
        // un brillo del acento arriba, que se apaga sin borde
        val acento = A.Acento
        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
            val c = androidx.compose.ui.geometry.Offset(size.width * 0.25f, -40.dp.toPx())
            val r = maxOf(size.width, 520.dp.toPx()) * 0.95f
            drawCircle(androidx.compose.ui.graphics.Brush.radialGradient(listOf(acento.copy(alpha = 0.22f), acento.copy(alpha = 0.07f), Color.Transparent), c, r), r, c)
        }
        AnimatedContent(
            paso, Modifier.fillMaxSize(),
            transitionSpec = { (fadeIn(tween(260)) + slideInHorizontally(tween(420, easing = Salida)) { it / 10 }) togetherWith fadeOut(tween(140)) },
            label = "bienvenida",
        ) { p ->
            when (p) {
                Bienvenida.Paso.Hola -> Hola()
                Bienvenida.Paso.Crear -> Crear()
                Bienvenida.Paso.Entrar -> Entrar()
                Bienvenida.Paso.Artistas -> ElegirArtistas()
                Bienvenida.Paso.Listo -> Listo()
            }
        }
    }
}

/** Una página de la bienvenida: centrada, como mucho de 460 dp, que sube con el teclado. */
@Composable
private fun PaginaBienvenida(atras: Boolean = true, contenido: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 18.dp)) {
            if (atras) BotonIcono(Ic.Atras, "Atrás", tam = 42.dp, iconoTam = 18.dp) { Bienvenida.atras() }
            contenido()
        }
    }
}

// ---------------------------------------------------------------- hola

@Composable
private fun Hola() {
    val perfil by Amigos.perfil.collectAsState()
    val conCuenta = perfil?.usuario != null
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.Start) {
            IconoApp(Op.icono.v, 88.dp, Modifier.entrada(10.dp))
            Text("Apolus", style = titulo(54), modifier = Modifier.padding(top = 22.dp).entrada(16.dp))
            Text(
                "Tu música y la de internet, con su letra palabra a palabra y lo que escuchan tus amigos. Sin anuncios.",
                style = cuerpo(17, A.Texto), modifier = Modifier.padding(top = 8.dp).entrada(12.dp),
            )
            Spacer(Modifier.height(36.dp))
            when {
                !Amigos.disponible || conCuenta -> {
                    if (conCuenta) Text("Ya estás dentro como @${perfil?.usuario}", style = cuerpo(15, A.Suave), modifier = Modifier.padding(bottom = 14.dp))
                    BotonPastilla("Empezar", modifier = Modifier.fillMaxWidth().entrada()) { Bienvenida.paso = Bienvenida.Paso.Artistas }
                }
                else -> {
                    BotonPastilla("Crear una cuenta", modifier = Modifier.fillMaxWidth().entrada()) { Bienvenida.paso = Bienvenida.Paso.Crear }
                    Spacer(Modifier.height(12.dp))
                    BotonPastilla("Ya tengo cuenta", blanco = false, modifier = Modifier.fillMaxWidth().entrada()) { Bienvenida.paso = Bienvenida.Paso.Entrar }
                    Text(
                        "Ahora no", style = cuerpo(15, A.Suave, FontWeight.SemiBold), textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .clickable { Bienvenida.paso = Bienvenida.Paso.Artistas }.padding(vertical = 12.dp),
                    )
                    Text(
                        "Con tu cuenta tienes el mismo perfil y los mismos amigos en el móvil, la tablet y el PC. Tu música y tus listas se quedan en cada aparato.",
                        style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------- crear la cuenta

@Composable
private fun Crear() {
    val perfil by Amigos.perfil.collectAsState()
    val alcance = rememberCoroutineScope()
    var nombre by remember { mutableStateOf("") }
    var usuario by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var otra by remember { mutableStateOf("") }
    var libre by remember { mutableStateOf<String?>(null) } // null: sin mirar; "": libre; otro: por qué no
    var fallo by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val p = perfil
    // si el usuario está libre, mientras lo escribes
    LaunchedEffect(usuario) {
        libre = null
        if (usuario.isBlank()) return@LaunchedEffect
        delay(450)
        libre = runCatching { Amigos.usuarioLibre(usuario) ?: "" }.getOrNull()
    }
    val claveBien = clave.length >= 8
    val iguales = otra.isNotEmpty() && otra == clave
    val puede = !ocupado && libre == "" && claveBien && iguales && (p != null || nombre.isNotBlank())
    PaginaBienvenida {
        Text("Crea tu cuenta", style = titulo(34), modifier = Modifier.padding(top = 18.dp))
        if (p != null) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            AvatarAmigo(p.nombre, p.color, 34.dp, id = p.id, foto = p.foto)
            Text("Para tu perfil, «${p.nombre}», con tus amigos y tu foto", style = cuerpo(14, A.Suave), modifier = Modifier.padding(start = 10.dp))
        } else Text("Con ella entras en tu perfil desde cualquier aparato.", style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(22.dp))
        if (p == null) {
            CampoCuenta(nombre, { nombre = it.take(40) }, "Tu nombre", "El que verán tus amigos", capital = true)
            Spacer(Modifier.height(14.dp))
        }
        CampoCuenta(usuario, { usuario = it.lowercase().filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '.' || c == '_' }.take(24) }, "Usuario",
            when (val l = libre) {
                null -> "De 3 a 24: letras sin tildes, números, puntos o guiones bajos"
                "" -> "Libre"
                else -> l
            },
            delante = "@", nota = when (libre) { "" -> A.VerdeVivo; null -> A.Tenue; else -> A.Rosa })
        Spacer(Modifier.height(14.dp))
        CampoCuenta(clave, { clave = it.take(72) }, "Contraseña", if (clave.isEmpty() || claveBien) "8 caracteres o más" else "Te faltan ${8 - clave.length}",
            secreta = true, nota = if (clave.isNotEmpty() && !claveBien) A.Rosa else A.Tenue)
        Spacer(Modifier.height(14.dp))
        CampoCuenta(otra, { otra = it.take(72) }, "Repite la contraseña", if (otra.isNotEmpty() && !iguales) "No es la misma" else null,
            secreta = true, nota = A.Rosa)
        fallo?.let { Text(it, style = cuerpo(14, A.Rosa, FontWeight.SemiBold), modifier = Modifier.padding(top = 14.dp)) }
        BotonPastilla(if (ocupado) "Creando…" else "Crear cuenta", modifier = Modifier.padding(top = 24.dp).fillMaxWidth()
            .graphicsLayer { alpha = if (puede || ocupado) 1f else 0.4f }) {
            if (!puede) return@BotonPastilla
            ocupado = true
            fallo = null
            alcance.launch {
                try {
                    Amigos.crearCuenta(usuario, clave, nombre.takeIf { p == null })
                    Bienvenida.dentro()
                } catch (e: FalloNube) {
                    fallo = e.message
                } finally {
                    ocupado = false
                }
            }
        }
        Text(
            "No pedimos correo. Si olvidas la contraseña, cámbiala desde otro aparato donde tengas la sesión abierta (Tú › Editar perfil).",
            style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 14.dp),
        )
    }
}

// ---------------------------------------------------------------- entrar

@Composable
private fun Entrar() {
    val perfil by Amigos.perfil.collectAsState()
    val alcance = rememberCoroutineScope()
    var usuario by remember { mutableStateOf("") }
    var clave by remember { mutableStateOf("") }
    var fallo by remember { mutableStateOf<String?>(null) }
    var ocupado by remember { mutableStateOf(false) }
    val p = perfil
    val puede = !ocupado && usuario.length >= 3 && clave.isNotEmpty()
    fun entrar() {
        if (!puede) return
        ocupado = true
        fallo = null
        alcance.launch {
            try {
                Amigos.entrarCuenta(usuario, clave)
                Bienvenida.dentro()
            } catch (e: FalloNube) {
                fallo = e.message
            } finally {
                ocupado = false
            }
        }
    }
    PaginaBienvenida {
        Text("Entra con tu cuenta", style = titulo(34), modifier = Modifier.padding(top = 18.dp))
        Text(
            if (p != null && p.usuario == null) "El perfil de aquí, «${p.nombre}», se junta con el de tu cuenta: sus amigos pasan contigo."
            else "Este aparato pasa a tu perfil: tus amigos, tu foto y tu estante.",
            style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 6.dp),
        )
        Spacer(Modifier.height(22.dp))
        CampoCuenta(usuario, { usuario = it.lowercase().filter { c -> c in 'a'..'z' || c in '0'..'9' || c == '.' || c == '_' }.take(24) }, "Usuario", null, delante = "@")
        Spacer(Modifier.height(14.dp))
        CampoCuenta(clave, { clave = it.take(72) }, "Contraseña", null, secreta = true, alListo = { entrar() })
        fallo?.let { Text(it, style = cuerpo(14, A.Rosa, FontWeight.SemiBold), modifier = Modifier.padding(top = 14.dp)) }
        BotonPastilla(if (ocupado) "Entrando…" else "Entrar", modifier = Modifier.padding(top = 24.dp).fillMaxWidth()
            .graphicsLayer { alpha = if (puede || ocupado) 1f else 0.4f }) { entrar() }
        Text("Tu música y tus listas de este aparato se quedan como están.", style = cuerpo(13, A.Tenue), modifier = Modifier.padding(top = 14.dp))
    }
}

/** Un campo de la cuenta: su nombre arriba, el cristal con lo escrito y una nota debajo (en [nota], su color). */
@Composable
internal fun CampoCuenta(
    texto: String, alCambiar: (String) -> Unit, nombre: String, ayuda: String?, delante: String? = null, secreta: Boolean = false,
    capital: Boolean = false, nota: Color = A.Tenue, alListo: (() -> Unit)? = null,
) {
    val teclado = LocalSoftwareKeyboardController.current
    var ver by remember { mutableStateOf(false) }
    Column {
        Text(nombre, style = cuerpo(14, A.Texto, FontWeight.SemiBold), modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        Row(
            Modifier.fillMaxWidth().height(54.dp).vidrio(RoundedCornerShape(18.dp), A.VidrioFuerte).padding(start = 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (delante != null) Text(delante, style = cuerpo(17, A.Suave), modifier = Modifier.padding(end = 2.dp))
            BasicTextField(
                texto, alCambiar, Modifier.weight(1f), singleLine = true,
                textStyle = cuerpo(17, A.Texto), cursorBrush = SolidColor(A.Texto),
                visualTransformation = if (secreta && !ver) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    capitalization = if (capital) KeyboardCapitalization.Words else KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    keyboardType = if (secreta) KeyboardType.Password else if (delante != null) KeyboardType.Email else KeyboardType.Text,
                    imeAction = if (alListo != null) ImeAction.Done else ImeAction.Next,
                ),
                keyboardActions = KeyboardActions(onDone = { teclado?.hide(); alListo?.invoke() }),
            )
            if (secreta) BotonIcono(Ic.Ojo, if (ver) "Ocultar la contraseña" else "Ver la contraseña", tam = 40.dp, iconoTam = 18.dp,
                fondo = Color.Transparent, color = if (ver) A.Texto else A.Tenue) { ver = !ver }
        }
        if (ayuda != null) Text(ayuda, style = cuerpo(13, nota), modifier = Modifier.padding(start = 4.dp, top = 6.dp))
    }
}

// ---------------------------------------------------------------- tus artistas

/** Un artista para elegir: de tu música (con una canción suya, para su portada) o conocido (con su canal y su foto). */
private class Propuesto(val nombre: String, val url: String = "", val foto: String? = null, val cancion: Cancion? = null)

/** Conocidos de aquí y de fuera, para quien aún tiene poca música (en este orden, detrás de los tuyos). */
private val CONOCIDOS = listOf(
    "Bad Bunny", "Rosalía", "Quevedo", "Aitana", "Bizarrap", "Karol G", "Feid", "Duki", "Rels B", "Myke Towers", "Rauw Alejandro",
    "Mora", "Peso Pluma", "Morad", "Saiko", "Milo J", "Lola Índigo", "Young Miko", "Trueno", "Nicki Nicole", "C. Tangana", "Shakira",
    "Taylor Swift", "The Weeknd", "Dua Lipa", "Billie Eilish", "Sabrina Carpenter", "Ariana Grande", "Drake", "Kendrick Lamar",
    "Travis Scott", "Arctic Monkeys", "Coldplay", "Imagine Dragons", "Ed Sheeran", "Melendi", "Estopa", "Dani Fernández",
)

/** Las fotos de los artistas (de YouTube Music, en la versión con internet), guardadas para la próxima vez. */
internal object FotosArtistas {
    val fotos = mutableStateMapOf<String, Pair<String, String?>>() // nombre normal → (canal, foto)
    private var cajon: Cajon? = null
    private val turnos = Semaphore(3)

    fun iniciar(ctx: Contexto) {
        if (cajon != null) return
        val k = Almacen.abrir(ctx, "artistas-fotos")
        cajon = k
    }

    /** [exacto]: solo si sale con ese mismo nombre (los de tu música: si no, mejor su portada que la foto de otro). */
    suspend fun pedir(nombre: String, exacto: Boolean) {
        val n = Biblioteca.normal(nombre)
        if (fotos.containsKey(n) || !Red.disponible || Demo.si) return
        cajon?.texto(n, "")?.takeIf { it.isNotEmpty() }?.let {
            // «-»: ya se buscó y no salió (no se vuelve a buscar)
            if (it != "-") fotos[n] = it.substringBefore('|') to it.substringAfter('|', "").ifBlank { null }
            return
        }
        turnos.withPermit {
            val a = runCatching { withContext(Dispatchers.IO) { Red.buscar(nombre, TipoRed.Artistas).artistas } }.getOrNull() ?: return
            val bueno = a.firstOrNull { Biblioteca.normal(it.nombre) == n } ?: (if (exacto) null else a.firstOrNull())
            if (bueno == null) {
                cajon?.poner(n, "-")
                return
            }
            fotos[n] = bueno.url to bueno.foto
            cajon?.poner(n, "${bueno.url}|${bueno.foto.orEmpty()}")
        }
    }
}

@Composable
private fun ElegirArtistas() {
    val ctx = LocalContexto.current
    val favoritos by ArtistasFavoritos.datos.collectAsState()
    val canciones by Biblioteca.canciones.collectAsState()
    var buscar by remember { mutableStateOf("") }
    val resultados = remember { mutableStateListOf<Propuesto>() }
    var buscando by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { FotosArtistas.iniciar(ctx) }
    // los tuyos primero (los que más tienes), luego los conocidos
    val propuestos = remember(canciones) {
        val tuyos = Biblioteca.artistas(canciones).filter { it.nombre.isNotBlank() && !it.nombre.equals("Desconocido", true) }
            .sortedByDescending { it.canciones.size }.take(12).map { Propuesto(it.nombre, cancion = it.canciones.firstOrNull()) }
        val ya = tuyos.map { Biblioteca.normal(it.nombre) }.toSet()
        tuyos + CONOCIDOS.filter { Biblioteca.normal(it) !in ya }.map { Propuesto(it) }
    }
    LaunchedEffect(buscar) {
        resultados.clear()
        if (buscar.isBlank() || !Red.disponible) { buscando = false; return@LaunchedEffect }
        buscando = true
        delay(400)
        val r = runCatching { withContext(Dispatchers.IO) { Red.buscar(buscar, TipoRed.Artistas).artistas } }.getOrNull().orEmpty()
        resultados.addAll(r.take(18).map { Propuesto(it.nombre, it.url, it.foto) })
        buscando = false
    }
    val elegidos = favoritos.size
    // quién está elegido, sacado de lo que se vigila (si cada círculo preguntara a ArtistasFavoritos por su cuenta, al
    // tocarlo subía la cuenta de abajo pero el círculo no se enteraba y no salía marcado)
    val nombresElegidos = remember(favoritos) { favoritos.map { Biblioteca.normal(it.nombre) }.toSet() }
    val canalesElegidos = remember(favoritos) { favoritos.mapNotNull { it.url.ifBlank { null } }.toSet() }
    fun estaElegido(a: Propuesto) = Biblioteca.normal(a.nombre) in nombresElegidos || (a.url.isNotBlank() && a.url in canalesElegidos)
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            LazyVerticalGrid(
                GridCells.Adaptive(104.dp), Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        Text("Elige artistas que te gusten", style = titulo(32))
                        Text("Los verás en tu Biblioteca, con su página a un toque. Elige tres o más.", style = cuerpo(15, A.Suave),
                            modifier = Modifier.padding(top = 6.dp, bottom = 16.dp))
                        if (Red.disponible) Buscador(buscar, { buscar = it }, "Busca un artista", enfocar = false)
                    }
                }
                val lista = if (buscar.isNotBlank() && Red.disponible) resultados.toList() else propuestos
                items(lista, key = { "${it.nombre}|${it.url}" }) { a -> CirculoArtista(a, estaElegido(a)) }
                if (buscar.isNotBlank() && !buscando && resultados.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("No sale nadie con ese nombre", style = cuerpo(15, A.Suave), modifier = Modifier.padding(top = 10.dp))
                }
            }
            // abajo, siempre a mano
            Row(Modifier.fillMaxWidth().background(A.Negro.copy(alpha = 0.9f)).padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                // los últimos que has elegido, una cara encima de otra (cada una entra con un salto)
                val ultimos = favoritos.takeLast(4)
                if (ultimos.isNotEmpty()) Box(Modifier.padding(end = 12.dp).width((34 + 22 * (ultimos.size - 1)).dp).height(38.dp)) {
                    ultimos.forEachIndexed { n, f ->
                        androidx.compose.runtime.key(Biblioteca.normal(f.nombre)) {
                            Box(Modifier.offset(x = (22 * n).dp).zIndex(n.toFloat()).entrada(10.dp).size(38.dp).clip(CircleShape)
                                .background(A.Negro).padding(2.dp).clip(CircleShape)) {
                                val k = Biblioteca.normal(f.nombre)
                                val fotoF = f.foto?.ifBlank { null } ?: FotosArtistas.fotos[k]?.second
                                val suya = if (fotoF == null) propuestos.firstOrNull { Biblioteca.normal(it.nombre) == k }?.cancion else null
                                if (suya != null) Portada(suya, Modifier.fillMaxSize(), lado = 128, forma = CircleShape)
                                else PortadaUrl(fotoF, Modifier.fillMaxSize(), lado = 128, forma = CircleShape, semilla = k.hashCode().toLong())
                            }
                        }
                    }
                }
                AnimatedContent(
                    elegidos, Modifier.weight(1f), label = "cuantos",
                    transitionSpec = {
                        val sube = targetState > initialState
                        (slideInVertically(tween(260)) { if (sube) it else -it } + fadeIn(tween(200))) togetherWith
                            (slideOutVertically(tween(220)) { if (sube) -it else it } + fadeOut(tween(160)))
                    },
                ) { n ->
                    Text(
                        when (n) { 0 -> "Ninguno elegido"; 1 -> "1 elegido"; 2 -> "2 elegidos · falta uno"; else -> "$n elegidos" },
                        style = cuerpo(15, if (n > 0) A.Texto else A.Suave, if (n > 0) FontWeight.SemiBold else FontWeight.Normal),
                    )
                }
                BotonPastilla(if (elegidos == 0) "Saltar" else "Listo", blanco = elegidos > 0) {
                    Bienvenida.paso = Bienvenida.Paso.Listo
                }
            }
        }
    }
}

@Composable
private fun CirculoArtista(a: Propuesto, elegido: Boolean) {
    val n = Biblioteca.normal(a.nombre)
    LaunchedEffect(n) { if (a.foto == null) FotosArtistas.pedir(a.nombre, exacto = a.cancion != null) }
    val red = FotosArtistas.fotos[n]
    val foto = a.foto ?: red?.second
    val url = a.url.ifBlank { red?.first.orEmpty() }
    val toque = LocalHapticFeedback.current
    // al elegirlo: la foto se encoge un poco, un aro dorado la rodea (se dibuja dando la vuelta), se oscurece y sale la
    // marca en medio con un salto; al quitarlo, todo vuelve
    val marca by animateFloatAsState(if (elegido) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 420f), label = "marca")
    val aro by animateFloatAsState(if (elegido) 1f else 0f, tween(if (elegido) 460 else 180, easing = FastOutSlowInEasing), label = "aro")
    val colorNombre by animateColorAsState(if (elegido) A.Acento else A.Suave, tween(240), label = "nombre")
    val acento = A.Acento
    Column(
        Modifier.pulsable(hundir = 0.9f) {
            val ahora = ArtistasFavoritos.alternar(a.nombre, url, foto)
            toque.performHapticFeedback(if (ahora) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
        },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(104.dp), contentAlignment = Alignment.Center) {
            val encoge = Modifier.graphicsLayer { val e = 1f - 0.1f * marca.coerceIn(0f, 1.2f); scaleX = e; scaleY = e }
            val m = Modifier.size(92.dp).then(encoge).clip(CircleShape)
            if (foto != null || a.cancion == null) PortadaUrl(foto, m, lado = 256, forma = CircleShape, semilla = n.hashCode().toLong())
            else Portada(a.cancion, m, lado = 256, forma = CircleShape)
            Box(
                Modifier.size(92.dp).then(encoge).graphicsLayer { alpha = marca.coerceIn(0f, 1f) }.clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(40.dp).graphicsLayer { val e = 0.3f + 0.7f * marca; scaleX = e; scaleY = e }.clip(CircleShape).background(acento),
                    contentAlignment = Alignment.Center,
                ) { Icon(Ic.Visto, null, Modifier.size(22.dp), tint = A.SobreAcento) }
            }
            Canvas(Modifier.size(104.dp)) {
                val r = size.minDimension / 2f
                // un aro fino siempre: hay fotos negras (la de Kanye West lo es) que, si no, se pierden en el fondo
                drawCircle(Color.White.copy(alpha = 0.14f * (1f - aro)), radius = 46.dp.toPx(), style = Stroke(1.dp.toPx()))
                if (aro > 0.001f) {
                    val grosor = 3.dp.toPx()
                    val radio = r - grosor
                    drawArc(
                        acento, -90f, 360f * aro, false,
                        topLeft = androidx.compose.ui.geometry.Offset(center.x - radio, center.y - radio),
                        size = androidx.compose.ui.geometry.Size(radio * 2f, radio * 2f),
                        style = Stroke(grosor, cap = StrokeCap.Round),
                    )
                }
            }
        }
        Text(a.nombre, style = cuerpo(14, colorNombre, if (elegido) FontWeight.Bold else FontWeight.Normal),
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp).width(100.dp))
    }
}

// ---------------------------------------------------------------- listo

@Composable
private fun Listo() {
    val perfil by Amigos.perfil.collectAsState()
    Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(), contentAlignment = Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 28.dp)) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(A.Acento).entrada(10.dp), contentAlignment = Alignment.Center) {
                Icon(Ic.Visto, null, Modifier.size(34.dp), tint = A.SobreAcento)
            }
            Text("Todo listo", style = titulo(46), modifier = Modifier.padding(top = 22.dp).entrada(16.dp))
            Text(
                (perfil?.usuario?.let { "Estás dentro como @$it. " } ?: "") + "¿Te enseño en un minuto qué hay en cada sitio?",
                style = cuerpo(17, A.Texto), modifier = Modifier.padding(top = 8.dp).entrada(12.dp),
            )
            Spacer(Modifier.height(32.dp))
            BotonPastilla("Ver el recorrido", modifier = Modifier.fillMaxWidth().entrada()) { Bienvenida.acabar(recorrido = true) }
            Spacer(Modifier.height(12.dp))
            BotonPastilla("Ya lo miro yo", blanco = false, modifier = Modifier.fillMaxWidth().entrada()) { Bienvenida.acabar(recorrido = false) }
        }
    }
}
