// Los ajustes de Apolus: se guardan en el móvil y los leen a la vez la interfaz (que se redibuja al cambiarlos) y el
// servicio que suena (que se entera con [Opciones.escuchar]). Cada ajuste está en [Op], con su valor por defecto.
package com.nocheconfy.apolus.datos
import com.nocheconfy.apolus.plataforma.Almacen
import com.nocheconfy.apolus.plataforma.Cajon

import com.nocheconfy.apolus.plataforma.Contexto
import androidx.compose.runtime.mutableStateMapOf
import org.json.JSONObject

object Opciones {
    private var prefs: Cajon? = null
    private val valores = mutableStateMapOf<String, Any>()
    private val oyentes = mutableListOf<(String) -> Unit>()

    @Synchronized
    fun cargar(ctx: Contexto) {
        if (prefs != null) return
        FuentesPropias.iniciar(ctx)
        val p = Almacen.abrir(ctx, "opciones")
        prefs = p
        for ((k, v) in p.todo()) if (v != null) valores[k] = v
    }

    fun si(clave: String, def: Boolean): Boolean = valores[clave] as? Boolean ?: def
    fun num(clave: String, def: Float): Float = (valores[clave] as? Number)?.toFloat() ?: def
    fun texto(clave: String, def: String): String = valores[clave] as? String ?: def

    fun poner(clave: String, v: Any) {
        valores[clave] = v
        prefs?.poner(clave, v)
        for (o in oyentes.toList()) o(clave)
    }

    /** Solo para las capturas de prueba: cambia un ajuste mientras dura esta vez, sin guardarlo. */
    fun probar(clave: String, v: Any) {
        valores[clave] = v
    }

    /** Avisa de cada ajuste que cambia; devuelve cómo dejar de escuchar. */
    fun escuchar(o: (String) -> Unit): () -> Unit {
        oyentes += o
        return { oyentes -= o }
    }

    /** Todos los ajustes, para la copia de seguridad. */
    fun exportar(): JSONObject = JSONObject().apply { for ((k, v) in valores) put(k, v) }

    fun importar(j: JSONObject) {
        for (k in j.keys()) when (val v = j.get(k)) {
            is Boolean -> poner(k, v)
            is Number -> poner(k, v.toFloat())
            is String -> poner(k, v)
        }
    }
}

class OpSi(val clave: String, val def: Boolean) {
    val v: Boolean get() = Opciones.si(clave, def)
    fun poner(x: Boolean) = Opciones.poner(clave, x)
}

class OpNum(val clave: String, val def: Float) {
    val v: Float get() = Opciones.num(clave, def)
    fun poner(x: Float) = Opciones.poner(clave, x)
}

class OpTexto(val clave: String, val def: String) {
    val v: String get() = Opciones.texto(clave, def)
    fun poner(x: String) = Opciones.poner(clave, x)
}

object Op {
    // reproducción
    val seguirAlCerrar = OpSi("seguirAlCerrar", true)
    val reanudarAuriculares = OpSi("reanudarAuriculares", true)
    val pausarSinVolumen = OpSi("pausarSinVolumen", false)
    val recordar = OpSi("recordar", true)
    val mantenerAleatorio = OpSi("mantenerAleatorio", false)
    val omitirSilencios = OpSi("omitirSilencios", false)
    val saltarSiFalla = OpSi("saltarSiFalla", true)
    /** al acabar lo que pusiste (un álbum, una lista…), siguen sonando canciones parecidas (ver Continuar) */
    val seguirSonando = OpSi("seguirSonando", true)

    // audio lab
    val eq = OpSi("eq", false)
    val eqPreset = OpNum("eqPreset", -1f)
    val eqNiveles = OpTexto("eqNiveles", "")
    val graves = OpSi("graves", false)
    val gravesFuerza = OpNum("gravesFuerza", 500f)
    val sonido3d = OpSi("sonido3d", false)
    val sonido3dFuerza = OpNum("sonido3dFuerza", 600f)
    val volumenExtra = OpSi("volumenExtra", false)
    val volumenExtraMb = OpNum("volumenExtraMb", 600f)
    val velocidad = OpNum("velocidad", 1f)
    val tono = OpNum("tono", 1f)
    val fundido = OpSi("fundido", true)
    val fundidoMs = OpNum("fundidoMs", 400f)
    /** Mezclar una canción con la siguiente: la que acaba baja mientras la siguiente sube (sin el silencio de en medio). */
    val cruce = OpSi("cruce", true)
    /** Cuánto dura esa mezcla (1–10 s). */
    val cruceMs = OpNum("cruceMs", 6000f)
    /** Dos canciones seguidas del mismo disco no se mezclan: van una detrás de otra, sin hueco, como en el disco. */
    val cruceDiscos = OpSi("cruceDiscos", true)

    // en reproducción
    val insignia = OpSi("insignia", true)
    val kbps = OpSi("kbps", true)
    val fondoColor = OpSi("fondoColor", true)
    val letraTinte = OpSi("letraTinte", true)
    val resplandor = OpSi("resplandor", true)
    val inmersivo = OpSi("inmersivo", true)
    val pantallaEncendida = OpSi("pantallaEncendida", false)
    val tamLetra = OpNum("tamLetra", 33f)
    /** En el reproductor ancho (PC, tablet en horizontal): la letra sola, sin la carátula al lado. */
    val soloLetra = OpSi("soloLetra", false)

    // comportamiento
    val duracionMin = OpNum("duracionMin", 30f)
    val letrasInternet = OpSi("letrasInternet", true)
    val letrasSoloWifi = OpSi("letrasSoloWifi", false)
    val registrarEscuchas = OpSi("registrarEscuchas", true)

    // tus aparatos (Enlace): que se vean en tu Wi-Fi y, en el móvil y la tablet, enseñar lo que suena en otro
    val enlace = OpSi("enlace", true)
    val enlaceSeguir = OpSi("enlaceSeguir", true)
    /** en el PC: la carpeta de tu música (vacía: la de Windows) */
    val carpetaMusica = OpTexto("carpetaMusica", "")
    /** en el PC: el volumen de Apolus (0..1) */
    val volumen = OpNum("volumen", 1f)
    /** en el PC: dónde quedó el minirreproductor («x,y,ancho,alto» en dp; vacío: abajo a la derecha) */
    val miniVentana = OpTexto("miniVentana", "")
    /** cuántas veces se ha dicho que el corazón, mantenido, guarda la canción (se dice tres veces y ya) */
    val pistaCorazon = OpNum("pistaCorazon", 0f)
    /** en el PC: bajar las canciones muy fuertes hasta −14 LUFS, como Spotify */
    val igualarVolumen = OpSi("igualarVolumen", true)
    /** internet (versión personal): «alta» (Opus ~160 kbps) o «ahorro» (~64 kbps, gasta menos datos) */
    val redCalidad = OpTexto("redCalidad", "alta")
    /** lo último buscado en internet, una búsqueda por línea */
    val busquedasRecientes = OpTexto("busquedasRecientes", "")
    /** Biblioteca: «recientes» o «az»; y si se ve en cuadrícula (en lista, si no) */
    val bibliotecaOrden = OpTexto("bibliotecaOrden", "recientes")
    val bibliotecaCuadricula = OpSi("bibliotecaCuadricula", false)
    /** cada cuántos días se renuevan «Tus mezclas» (1, 3 o 7) */
    val mezclasCada = OpNum("mezclasCada", 3f)
    /** lo que traes de Spotify cuenta en Olimpo, «Tú» y tus mezclas (ver Spotify.kt) */
    val spotifyCuenta = OpSi("spotifyCuenta", true)

    // personalización
    val icono = OpTexto("icono", "Cromo")
    /** el color de acento: oro (el del laurel), plata, blanco, verde, rosa, azul, violeta o «portada» (el de lo que suena) */
    val acento = OpTexto("acento", "oro")
    val bordes = OpNum("bordes", 1f)
    val cristal = OpSi("cristal", true)
    val cristalRadio = OpNum("cristalRadio", 30f)
    val gestoDerecha = OpTexto("gestoDerecha", "cola")
    val gestoIzquierda = OpTexto("gestoIzquierda", "despues")
    val arrastrarCerrar = OpSi("arrastrarCerrar", true)
    /**
     * En el móvil de pie, cómo se pasa de la portada a la letra y a la cola: «lados» (deslizando la portada a los lados,
     * y solo cambia ese recuadro) o «vertical» (tres paneles uno debajo de otro, en bucle, con una X para salir).
     */
    val cambioVista = OpTexto("cambioVista", "lados")
    val miniArriba = OpSi("miniArriba", true)
    /** en las listas, junto al artista: el círculo verde de las descargadas y el disco de las que están en el aparato */
    val marcasOrigen = OpSi("marcasOrigen", true)
    /** la etiqueta «IA» en las canciones que parecen hechas con inteligencia artificial (ver Ia.kt) */
    val marcaIa = OpSi("marcaIa", true)
    /** los artistas que has dicho que no son IA (uno por línea, como los deja Biblioteca.normal) */
    val noEsIa = OpTexto("noEsIa", "")
    /**
     * Los temas de temporada (de momento, Navidad: del 1 de diciembre al 6 de enero): «aleatorio» (cada vez que abres
     * Apolus, uno de los cinco), la clave de uno (siempre ese) o «no».
     */
    val temporada = OpTexto("temporada", "aleatorio")
    /** el tema que salió la última vez (para que el aleatorio no repita) */
    val temporadaUltimo = OpTexto("temporadaUltimo", "")
    /** ya has visto la bienvenida (cuenta, tus artistas y el recorrido) */
    val bienvenida = OpSi("bienvenida", false)

    // la letra a tu gusto (lo que tenía el visor de letras de Elysium para Android)
    val visDiseno = OpTexto("visDiseno", "cabecera")
    val visFondo = OpTexto("visFondo", "portada")
    val visVelo = OpTexto("visVelo", "medio")
    val visReaccion = OpNum("visReaccion", 1f)
    val visDestellos = OpSi("visDestellos", false)
    val visVisual = OpTexto("visVisual", "nada")
    val visVisualPos = OpTexto("visVisualPos", "abajo")
    val visCantidad = OpNum("visCantidad", 32f)
    val visVisualColor = OpTexto("visVisualColor", "degradado")
    val letFuente = OpTexto("letFuente", "intertight")
    val letGrosor = OpTexto("letGrosor", "extra")
    val letInterlineado = OpNum("letInterlineado", 1.1f)
    val letEspaciado = OpNum("letEspaciado", -0.025f)
    val letMayusculas = OpSi("letMayusculas", false)
    val letAlineacion = OpTexto("letAlineacion", "izq")
    val letPosicion = OpTexto("letPosicion", "tercio")
    val letCercanas = OpTexto("letCercanas", "todas")
    val letColor = OpTexto("letColor", "blanco")
    val letEfecto = OpTexto("letEfecto", "brillo")
    val letCambio = OpTexto("letCambio", "desliza")
    val letSombra = OpSi("letSombra", false)
    val visAvance = OpTexto("visAvance", "fina")
    val visBorde = OpTexto("visBorde", "nada")
    val visBordeGrosor = OpNum("visBordeGrosor", 2f)
    val visBordeMov = OpTexto("visBordeMov", "giro")
    val visBordeVel = OpNum("visBordeVel", 2f)
    val visBordeLatido = OpSi("visBordeLatido", true)

    /** Todas las de la letra, para «Restablecer». */
    val deLaLetra: List<Any> get() = listOf(visDiseno, visFondo, visVelo, visReaccion, visDestellos, visVisual, visVisualPos, visCantidad,
        visVisualColor, letFuente, letGrosor, letInterlineado, letEspaciado, letMayusculas, letAlineacion, letPosicion, letCercanas,
        letColor, letEfecto, letCambio, letSombra, visAvance, visBorde, visBordeGrosor, visBordeMov, visBordeVel, visBordeLatido, tamLetra)
}

/** Vuelve a dejar como venían los ajustes de la letra. */
fun restablecerLetra() {
    for (o in Op.deLaLetra) when (o) {
        is OpSi -> o.poner(o.def)
        is OpNum -> o.poner(o.def)
        is OpTexto -> o.poner(o.def)
    }
}

/** Las capturas de la web (`--demo`): con la música de ejemplo no se busca nada en internet (ni mezclas ni artistas). */
object Demo {
    @Volatile var si = false
}
