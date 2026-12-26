// La entrada: pide permiso para leer tu música (y para la notificación del reproductor), carga la biblioteca y lo
// escuchado, se conecta al servicio que suena y enseña la app.
package com.nocheconfy.apolus

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.ui.A
import com.nocheconfy.apolus.ui.App
import com.nocheconfy.apolus.ui.BotonPastilla
import com.nocheconfy.apolus.ui.Navegacion
import com.nocheconfy.apolus.ui.Preferencias
import com.nocheconfy.apolus.ui.cuerpo
import com.nocheconfy.apolus.ui.titulo

class MainActivity : ComponentActivity() {
    // el widget «Cascos» sin permiso de «Dispositivos cercanos»: al tocarlo se abre Apolus y lo pide; luego se repinta
    private val pedirBluetooth = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        com.nocheconfy.apolus.musica.WidgetCascos.pintar(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        com.nocheconfy.apolus.datos.Opciones.cargar(this)
        // 0.17: el laurel de cromo pasa a ser el icono de Apolus (una vez; luego manda lo que elijas en Personalización)
        if (!com.nocheconfy.apolus.datos.Opciones.si("iconoCromoPuesto", false)) {
            com.nocheconfy.apolus.datos.Opciones.poner("iconoCromoPuesto", true)
            if (com.nocheconfy.apolus.datos.Op.icono.v == "Laurel") runCatching { com.nocheconfy.apolus.ui.ponerIcono(this, "Cromo") }
        }
        Escuchas.cargar(this)
        com.nocheconfy.apolus.datos.Sincronias.cargar(this)
        com.nocheconfy.apolus.datos.Favoritas.cargar(this)
        com.nocheconfy.apolus.datos.ArtistasFavoritos.cargar(this)
        com.nocheconfy.apolus.datos.Gustos.cargar(this)
        com.nocheconfy.apolus.datos.EnRed.cargar(this)
        Preferencias.cargar(this)
        com.nocheconfy.apolus.datos.AspectoListas.cargar(this)
        com.nocheconfy.apolus.sonido.Laboratorio.cargar(this)
        // lo que necesita la primera canción de internet, ya pedido (en segundo plano): así suena antes
        com.nocheconfy.apolus.red.Red.calentar()
        Mando.conectar(this)
        com.nocheconfy.apolus.enlace.Enlace.iniciar(this)
        com.nocheconfy.apolus.amigos.Amigos.iniciar(applicationContext)
        com.nocheconfy.apolus.plataforma.RevisarAmigos.seguir(applicationContext)
        recibir(intent)
        setContent { Raiz() }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        recibir(intent)
    }

    /** Una lista o un álbum compartido desde la app de Spotify (versión personal): su página la trae sola. */
    private fun recibir(i: android.content.Intent?) {
        if (i?.getBooleanExtra(com.nocheconfy.apolus.musica.WidgetCascos.PEDIR_PERMISO, false) == true) {
            i.removeExtra(com.nocheconfy.apolus.musica.WidgetCascos.PEDIR_PERMISO)
            if (Build.VERSION.SDK_INT >= 31) pedirBluetooth.launch(Manifest.permission.BLUETOOTH_CONNECT)
            return
        }
        // desde un aviso de Amigos (te piden amistad, te han aceptado)
        if (i?.getStringExtra("abrir") == "amigos") {
            i.removeExtra("abrir")
            com.nocheconfy.apolus.ui.AmigosEntrante.abrir = true
            return
        }
        // desde un widget de Elysium: la pantalla que pide (por ahora, el reproductor; las demás abren Apolus normal)
        val pantalla = i?.getStringExtra("elysium.pantalla")
        if (i != null && pantalla != null) {
            i.removeExtra("elysium.pantalla")
            if (pantalla == "reproductor") com.nocheconfy.apolus.ui.ReproductorEntrante.abrir = true
            return
        }
        if (i?.action != android.content.Intent.ACTION_SEND) return
        val texto = i.getStringExtra(android.content.Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return
        // una lista de Spotify, YouTube Music o YouTube (y de Amazon Music y las demás: «Traer una lista» explica lo de las capturas)
        if (com.nocheconfy.apolus.datos.Traer.servicio(texto) != null) com.nocheconfy.apolus.ui.EnlaceEntrante.enlace = texto
        else com.nocheconfy.apolus.ui.Avisos.decir("Apolus trae listas de Spotify, YouTube Music y YouTube (y de las demás apps, desde capturas)")
        // que al girar la pantalla no se traiga otra vez
        i.action = null
    }

    override fun onDestroy() {
        // la música sigue sonando en el servicio; el mando queda conectado para obedecer a tus otros aparatos (Enlace)
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        Mando.conectar(this)
    }

    override fun onStop() {
        // al irte a otra app, el buscador suelta el foco: si no, al volver Android saca el teclado otra vez
        com.nocheconfy.apolus.ui.SoltarFoco.ahora()
        super.onStop()
    }
}

private val PERMISO_MUSICA = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

@Composable
private fun Raiz() {
    val ctx = LocalContext.current
    var concedido by remember { mutableStateOf(ContextCompat.checkSelfPermission(ctx, PERMISO_MUSICA) == PackageManager.PERMISSION_GRANTED) }
    var preguntado by remember { mutableStateOf(false) }
    val pedir = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        concedido = r[PERMISO_MUSICA] == true || ContextCompat.checkSelfPermission(ctx, PERMISO_MUSICA) == PackageManager.PERMISSION_GRANTED
        preguntado = true
    }
    val permisos = remember {
        if (Build.VERSION.SDK_INT >= 33) arrayOf(PERMISO_MUSICA, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(PERMISO_MUSICA)
    }
    LaunchedEffect(Unit) { if (!concedido) pedir.launch(permisos) }
    LaunchedEffect(concedido) {
        if (concedido) {
            Biblioteca.cargar(ctx)
            Mando.refrescar()
        }
    }
    val nav = remember { Navegacion() }
    if (concedido) App(nav)
    else if (preguntado) SinPermiso { pedir.launch(permisos) }
    else Column(Modifier.fillMaxSize().background(A.Negro)) {}
}

@Composable
private fun SinPermiso(alPedir: () -> Unit) {
    Column(
        Modifier.fillMaxSize().background(A.Negro).padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Image(painterResource(R.drawable.ic_apolus_frente), "Apolus", Modifier.size(140.dp))
        Text("Apolus", style = titulo(40))
        Text(
            "Para tocar tu música, Apolus necesita poder leer los archivos de música del móvil. No sale nada del móvil.",
            style = cuerpo(15, A.Suave), textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp, bottom = 26.dp),
        )
        BotonPastilla("Dar permiso") { alPedir() }
    }
}
