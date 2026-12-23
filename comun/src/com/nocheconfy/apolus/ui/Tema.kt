// El aspecto de Apolus: negro, bloques sin borde de cristal esmerilado (como Mochy), Inter Tight para los títulos e
// Inter para el resto, iconos de trazo propios (sin emojis) y colores solo donde ayudan (ajustes).
package com.nocheconfy.apolus.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.nocheconfy.apolus.plataforma.Fuentes
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

object A {
    val Negro = Color(0xFF000000)
    val Texto = Color(0xFFF2F2F2)
    val Suave = Color(0xFFB8B8BE)
    val Tenue = Color(0xFF8E8E95)
    val Vidrio = Color.White.copy(alpha = 0.075f)
    val VidrioFuerte = Color.White.copy(alpha = 0.14f)
    val Linea = Color.White.copy(alpha = 0.08f)
    val Verde = Color(0xFF7EE2A8)

    // ajustes: un color por familia, para reconocerlos de un vistazo
    val Rosa = Color(0xFFFF5C7A)
    val Naranja = Color(0xFFFF9F43)
    val Violeta = Color(0xFFA78BFA)
    val Azul = Color(0xFF60A5FA)
    val Fucsia = Color(0xFFF472B6)
    val Amarillo = Color(0xFFFBBF24)
    val VerdeVivo = Color(0xFF34D399)
    val Turquesa = Color(0xFF2DD4BF)
    val Celeste = Color(0xFF38BDF8)
    val Indigo = Color(0xFF818CF8)

    /**
     * El acento (Ajustes › Personalización › Acento): por defecto el dorado del laurel. Va solo donde importa: el botón
     * de reproducir, lo elegido, lo que suena y los rótulos. Se lee al pintar: al cambiarlo se repinta todo.
     */
    val Acento: Color
        @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable
        get() = LocalAcento.current ?: Temporada.tema?.acento ?: acentoDe(com.nocheconfy.apolus.datos.Op.acento.v)

    /** El texto y los iconos que van encima del acento (en un botón dorado, casi negro con un poco de su color). */
    val SobreAcento: Color
        @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable
        get() = sobreAcento(Acento)

    /** Los rótulos pequeños de encima de cada sección: del acento (en blanco, grises, como siempre). */
    val Rotulo: Color
        @androidx.compose.runtime.Composable @androidx.compose.runtime.ReadOnlyComposable
        get() = if (LocalAcento.current == null && Temporada.tema == null && com.nocheconfy.apolus.datos.Op.acento.v == "blanco") Tenue else Acento
}

/** Un acento propio para una parte de la pantalla (en la página de un álbum o un artista: el color de su portada). */
val LocalAcento = androidx.compose.runtime.compositionLocalOf<Color?> { null }

/** Los acentos que se pueden elegir. */
val ACENTOS = listOf(
    "oro" to "Oro", "plata" to "Plata", "blanco" to "Blanco", "verde" to "Verde", "rosa" to "Rosa", "azul" to "Azul",
    "violeta" to "Violeta", "portada" to "De la portada",
)

fun acentoDe(clave: String): Color = when (clave) {
    "plata" -> Color(0xFFD9DEE6)
    "blanco" -> Color.White
    "verde" -> Color(0xFF7EE2A8)
    "rosa" -> Color(0xFFFF8FAB)
    "azul" -> Color(0xFF8EC5FF)
    "violeta" -> Color(0xFFC4AAFF)
    "portada" -> TintePortada.luz
    else -> Color(0xFFE9C46A)
}

fun sobreAcento(c: Color): Color =
    if (c.red * 0.299f + c.green * 0.587f + c.blue * 0.114f > 0.55f) androidx.compose.ui.graphics.lerp(c, Color.Black, 0.88f) else Color.White

/** El color de la portada de lo que suena, hecho luz (para el acento «De la portada»); lo pone App al cambiar de canción. */
object TintePortada {
    var luz by androidx.compose.runtime.mutableStateOf(Color(0xFFE9C46A))
}

val InterTight: FontFamily get() = Fuentes.interTight

val Inter: FontFamily get() = Fuentes.inter

/** Títulos: Inter Tight muy negra y apretada, como Mochy. */
fun titulo(tam: Int, color: Color = A.Texto) =
    TextStyle(fontFamily = InterTight, fontWeight = FontWeight.ExtraBold, fontSize = tam.sp, letterSpacing = (-0.025).em, color = color, lineHeight = (tam * 1.1).sp)

fun cuerpo(tam: Int, color: Color = A.Texto, peso: FontWeight = FontWeight.Normal) =
    TextStyle(fontFamily = Inter, fontWeight = peso, fontSize = tam.sp, color = color, lineHeight = (tam * 1.3).sp)

/**
 * El cristal de la barra de abajo y del mini reproductor: desenfoca lo que pasa por debajo (Ajustes ›
 * Personalización: se puede apagar y cambiar cuánto desenfoca).
 */
fun cristalBarra(): HazeStyle =
    if (com.nocheconfy.apolus.datos.Op.cristal.v) HazeStyle(
        backgroundColor = Color.Black,
        tints = listOf(HazeTint(Color(0x8C1A1A1E))),
        blurRadius = com.nocheconfy.apolus.datos.Op.cristalRadio.v.dp,
        noiseFactor = 0f,
    ) else HazeStyle(
        backgroundColor = Color.Black,
        tints = listOf(HazeTint(Color(0xF71A1A1E))),
        blurRadius = 0.dp,
        noiseFactor = 0f,
    )

/** Un icono de 24×24 a partir de su trazado (los mismos que en el diseño). */
fun icono(d: String, relleno: Boolean = false, grosor: Float = 1.9f): ImageVector =
    ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f).apply {
        addPath(
            pathData = PathParser().parsePathString(d).toNodes(),
            fill = if (relleno) SolidColor(Color.White) else null,
            stroke = if (relleno) null else SolidColor(Color.White),
            strokeLineWidth = if (relleno) 0f else grosor,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }.build()

object Ic {
    val Casa = icono("M4 11l8-7 8 7v8.5a.5.5 0 0 1-.5.5H15v-6H9v6H4.5a.5.5 0 0 1-.5-.5z")
    val Lupa = icono("M11 4a7 7 0 1 0 0 14a7 7 0 1 0 0-14zM20 20l-3.5-3.5")
    val Biblioteca = icono("M8 6a3 3 0 0 1 3-3h7a3 3 0 0 1 3 3v7a3 3 0 0 1-3 3h-7a3 3 0 0 1-3-3zM4 7v11a3 3 0 0 0 3 3h11M14.5 12.5V7.5l2.5-.8")
    val Amigos = icono("M9 5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7zM2.5 20c1-3.6 3.6-5.5 6.5-5.5s5.5 1.9 6.5 5.5M15.5 5.3a3.4 3.4 0 0 1 0 6.4M18 14.9c1.8.8 3 2.4 3.5 5.1")
    val Camara = icono("M4 8.5A2.5 2.5 0 0 1 6.5 6h1.8l1.4-2h4.6l1.4 2h1.8A2.5 2.5 0 0 1 20 8.5v8a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 16.5zM12 9.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z")
    val Persona = icono("M12 4a4 4 0 1 0 0 8a4 4 0 1 0 0-8zM4 21c1.5-4 4.5-6 8-6s6.5 2 8 6")
    val Play = icono("M8 5.5v13l11-6.5z", relleno = true)
    val Pausa = icono("M6.5 5h4v14h-4zM13.5 5h4v14h-4z", relleno = true)
    val Siguiente = icono("M5 6v12l9-6zM16 6h2.5v12H16z", relleno = true)
    val Anterior = icono("M19 6v12l-9-6zM5.5 6H8v12H5.5z", relleno = true)

    // Ajustes
    val Auriculares = icono("M4 15v-3a8 8 0 0 1 16 0v3M4 15a2 2 0 0 1 2-2h1v7H6a2 2 0 0 1-2-2zM20 15a2 2 0 0 0-2-2h-1v7h1a2 2 0 0 0 2-2z")
    val Volumen = icono("M4 9.5h3.5L12 6v12l-4.5-3.5H4zM16 9a4 4 0 0 1 0 6M18.5 6.5a7.5 7.5 0 0 1 0 11")
    val Mudo = icono("M4 9.5h3.5L12 6v12l-4.5-3.5H4zM16 9.5l5 5M21 9.5l-5 5")
    val Wifi = icono("M2.5 9a14 14 0 0 1 19 0M5.5 12.5a9.5 9.5 0 0 1 13 0M8.5 16a5 5 0 0 1 7 0M12 19.5h.01")
    val Escudo = icono("M12 3l7 3v5c0 4.5-3 8-7 10c-4-2-7-5.5-7-10V6z")
    val Papelera = icono("M4 7h16M9 7V4.5h6V7M6.5 7l1 13h9l1-13")
    val Exportar = icono("M12 15V4M8 8l4-4 4 4M5 14v5h14v-5")
    val Importar = icono("M12 4v11M8 11l4 4 4-4M5 14v5h14v-5")
    val Gesto = icono("M9 11V5.5a1.5 1.5 0 0 1 3 0V11M12 10V8.5a1.5 1.5 0 0 1 3 0V11M15 10.5a1.5 1.5 0 0 1 3 0V15a6 6 0 0 1-6 6h-.5a6 6 0 0 1-4.8-2.4L4.5 15.6a1.5 1.5 0 0 1 2.4-1.8L9 16.5V11")
    val Velocidad = icono("M4.5 17a8 8 0 1 1 15 0M12 13l4-4.5M12 13a1 1 0 1 0 .01 0")
    val Ondas = icono("M4 11v2M8 8v8M12 5v14M16 9v6M20 11v2")
    val Brillo = icono("M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6L7 7M17 17l1.4 1.4M5.6 18.4L7 17M17 7l1.4-1.4M12 8a4 4 0 1 0 0 8a4 4 0 1 0 0-8z")
    val Movil = icono("M7.5 3h9a1.5 1.5 0 0 1 1.5 1.5v15a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 6 19.5v-15A1.5 1.5 0 0 1 7.5 3zM10.5 18h3")
    val Texto = icono("M4 18L9 6l5 12M5.8 14h6.4M15 18l3-7 3 7M15.9 16h4.2")
    val Historial = icono("M4 12a8 8 0 1 0 2.4-5.7M4 4v4h4M12 8v4l3 2")
    val Bluetooth = icono("M7 7l10 10-5 4V3l5 4L7 17")
    val Laboratorio = icono("M9 3h6M10 3v6L4.8 18.2A1.8 1.8 0 0 0 6.4 21h11.2a1.8 1.8 0 0 0 1.6-2.8L14 9V3M7 15h10")
    val Pincel = icono("M14.5 4.5l5 5-9 9H5.5v-5zM12.5 6.5l5 5")

    // los mandos grandes del reproductor: formas rellenas y redondeadas
    val PlayR = icono("M7 6.2v11.6a1.3 1.3 0 0 0 2 1.1l9.2-5.8a1.3 1.3 0 0 0 0-2.2L9 5.1a1.3 1.3 0 0 0-2 1.1z", relleno = true)
    val PausaR = icono("M7 5h2.6a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM14.4 5H17a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-2.6a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z", relleno = true)
    val Retroceder = icono("M11.5 7.2v9.6a1.2 1.2 0 0 1-1.9 1L3.3 13a1.2 1.2 0 0 1 0-2l6.3-4.8a1.2 1.2 0 0 1 1.9 1zM21 7.2v9.6a1.2 1.2 0 0 1-1.9 1L12.8 13a1.2 1.2 0 0 1 0-2l6.3-4.8a1.2 1.2 0 0 1 1.9 1z", relleno = true)
    val Avanzar = icono("M3 7.2v9.6a1.2 1.2 0 0 0 1.9 1l6.3-4.8a1.2 1.2 0 0 0 0-2L4.9 6.2A1.2 1.2 0 0 0 3 7.2zM12.5 7.2v9.6a1.2 1.2 0 0 0 1.9 1l6.3-4.8a1.2 1.2 0 0 0 0-2l-6.3-4.8a1.2 1.2 0 0 0-1.9 1z", relleno = true)
    val Corazon = icono("M12 20.5s-7.5-4.6-9.2-9.3C1.6 7.9 3.8 4.5 7.2 4.5c2 0 3.6 1.1 4.8 2.8 1.2-1.7 2.8-2.8 4.8-2.8 3.4 0 5.6 3.4 4.4 6.7-1.7 4.7-9.2 9.3-9.2 9.3z", relleno = true)
    val Marcador = icono("M7 4.5h10v15.5l-5-3.7-5 3.7z")
    val MarcadorLleno = icono("M7 4.5h10v15.5l-5-3.7-5 3.7z", relleno = true)
    val CorazonLinea = icono("M12 20.5s-7.5-4.6-9.2-9.3C1.6 7.9 3.8 4.5 7.2 4.5c2 0 3.6 1.1 4.8 2.8 1.2-1.7 2.8-2.8 4.8-2.8 3.4 0 5.6 3.4 4.4 6.7-1.7 4.7-9.2 9.3-9.2 9.3z")
    val Sincronizar = icono("M12 4a8 8 0 1 0 0 16a8 8 0 1 0 0-16zM12 8v4.2l2.8 1.8")
    val Estilos = icono("M4 5.5A1.5 1.5 0 0 1 5.5 4h4A1.5 1.5 0 0 1 11 5.5v13A1.5 1.5 0 0 1 9.5 20h-4A1.5 1.5 0 0 1 4 18.5zM14 7.5A1.5 1.5 0 0 1 15.5 6h3A1.5 1.5 0 0 1 20 7.5v9a1.5 1.5 0 0 1-1.5 1.5h-3a1.5 1.5 0 0 1-1.5-1.5z")
    val Aleatorio = icono("M4 7h3c4 0 6 10 10 10h3M4 17h3c1.5 0 2.7-1.4 3.8-3M14 8.6C15 7.6 16 7 17 7h3M18 4l3 3-3 3M18 14l3 3-3 3")
    val Repetir = icono("M17 3l3 3-3 3M4 12V9a3 3 0 0 1 3-3h13M7 21l-3-3 3-3M20 12v3a3 3 0 0 1-3 3H4")
    val RepetirUna = icono("M17 3l3 3-3 3M4 12V9a3 3 0 0 1 3-3h13M7 21l-3-3 3-3M20 12v3a3 3 0 0 1-3 3H4M12 10v4")
    val Abajo = icono("M6 9l6 6 6-6")
    val Arriba = icono("M6 15l6-6 6 6")
    val Atras = icono("M15 6l-6 6 6 6")
    val Derecha = icono("M9 6l6 6-6 6")
    val Mas = icono("M5 10.4a1.6 1.6 0 1 0 0 3.2a1.6 1.6 0 1 0 0-3.2zM12 10.4a1.6 1.6 0 1 0 0 3.2a1.6 1.6 0 1 0 0-3.2zM19 10.4a1.6 1.6 0 1 0 0 3.2a1.6 1.6 0 1 0 0-3.2z", relleno = true)
    val Letra = icono("M4 6h12M4 11h9M4 16h6M17 18.5V10l4-1M15.5 16.7a1.8 1.8 0 1 0 0 3.6a1.8 1.8 0 1 0 0-3.6z")
    val Cola = icono("M4 6h16M4 12h10M4 18h10M17 14l4 2.5-4 2.5z")
    val Disco = icono("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM12 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z")
    val Ajustes = icono("M4 7h10M18 7h2M4 17h4M12 17h8M16 5a2 2 0 1 0 0 4a2 2 0 1 0 0-4zM10 15a2 2 0 1 0 0 4a2 2 0 1 0 0-4z")
    val Nota = icono("M9 18V6l10-2v12M7 16a2 2 0 1 0 0 4a2 2 0 1 0 0-4zM17 14a2 2 0 1 0 0 4a2 2 0 1 0 0-4z")
    val Carpeta = icono("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z")
    val Dado = icono("M8 4h8a4 4 0 0 1 4 4v8a4 4 0 0 1-4 4H8a4 4 0 0 1-4-4V8a4 4 0 0 1 4-4zM9 9h.01M15 15h.01M15 9h.01M9 15h.01", grosor = 2.2f)
    val Cerrar = icono("M6 6l12 12M18 6L6 18")
    val Hecho = icono("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM8 12.5l2.7 2.7L16 10")
    val Pc = icono("M5 4h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM9 20h6M12 16v4")
    val Asa = icono("M5 8h14M5 12h14M5 16h14")
    val Nube = icono("M7 18h10a4 4 0 0 0 .6-7.95A6 6 0 0 0 6.2 9.5 4.3 4.3 0 0 0 7 18z")
    val Barras = icono("M6 20V10M12 20V4M18 20v-7", grosor = 2.2f)
    val Paleta = icono("M12 3a9 9 0 1 0 0 18c1.1 0 1.7-.8 1.7-1.7 0-.5-.2-.9-.5-1.2-.3-.3-.5-.7-.5-1.2 0-.9.8-1.7 1.7-1.7H16a5 5 0 0 0 5-5c0-4-4-7.2-9-7.2z")
    val Cuadro = icono("M9 4h6a5 5 0 0 1 5 5v6a5 5 0 0 1-5 5H9a5 5 0 0 1-5-5V9a5 5 0 0 1 5-5zM12 8.5a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7z")
    val Tableta = icono("M6.5 3h11a2.5 2.5 0 0 1 2.5 2.5v13a2.5 2.5 0 0 1-2.5 2.5h-11A2.5 2.5 0 0 1 4 18.5v-13A2.5 2.5 0 0 1 6.5 3zM11 18h2")
    val Info = icono("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM12 11v5M12 8h.01")

    // internet (versión personal)
    val Descargar = icono("M12 4v11M7.5 10.5L12 15l4.5-4.5M5 20h14")
    val Globo = icono("M12 3a9 9 0 1 0 0 18a9 9 0 1 0 0-18zM3.5 9h17M3.5 15h17M12 3c2.4 2.5 3.6 5.5 3.6 9s-1.2 6.5-3.6 9M12 3c-2.4 2.5-3.6 5.5-3.6 9s1.2 6.5 3.6 9")
    val Rellenar = icono("M17 17L7 7M7 15V7h8")
    val Anadir = icono("M12 5v14M5 12h14")
    // Biblioteca: ordenar y ver en cuadrícula o en lista
    val Ordenar = icono("M7 4v16M3.5 16.5L7 20l3.5-3.5M17 20V4M13.5 7.5L17 4l3.5 3.5")
    val Cuadricula = icono("M5 4h4.5a1 1 0 0 1 1 1v4.5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM14.5 4H19a1 1 0 0 1 1 1v4.5a1 1 0 0 1-1 1h-4.5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zM5 13.5h4.5a1 1 0 0 1 1 1V19a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1v-4.5a1 1 0 0 1 1-1zM14.5 13.5H19a1 1 0 0 1 1 1V19a1 1 0 0 1-1 1h-4.5a1 1 0 0 1-1-1v-4.5a1 1 0 0 1 1-1z")
    val Filas = icono("M4 6h16M4 12h16M4 18h16")
    val Fijada = icono("M9 4h6l-1 6 3.5 3.5v1.5h-11V13.5L10 10zM12 15v5.5", relleno = false)
    val Menos = icono("M5 12h14")
    val Panel = icono("M5 4h14a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM15 4v16")
    val Ampliar = icono("M4 9V4h5M20 9V4h-5M4 15v5h5M20 15v5h-5")
    /** salir de la pantalla completa (las esquinas hacia dentro) */
    val Reducir = icono("M9 4v5H4M15 4v5h5M9 20v-5H4M15 20v-5h5")
    /** el minirreproductor del PC: una ventana con otra pequeña en su esquina */
    val Mini = icono("M5 4.5h14a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-11a2 2 0 0 1 2-2zM13.2 11.8h4.3a.7.7 0 0 1 .7.7v3a.7.7 0 0 1-.7.7h-4.3a.7.7 0 0 1-.7-.7v-3a.7.7 0 0 1 .7-.7z")
    /** volver a la ventana grande (una flecha que sale del cuadro) */
    val AbrirFuera = icono("M14 4.5h5.5V10M19.5 4.5L11.5 12.5M17.5 14v4a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V8.5a2 2 0 0 1 2-2h4")
    /** el temporizador («parar la música en…») */
    val Luna = icono("M19.5 14.6A7.8 7.8 0 1 1 9.4 4.5a6.2 6.2 0 0 0 10.1 10.1z")
    /** la carátula (un cuadro con su disco) */
    val Caratula = icono("M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z")
    val Reintentar = icono("M20 12a8 8 0 1 1-2.4-5.7M20 4v4h-4")

    // las pestañas de «Personalizar»
    val Fondo = icono("M6 4h12a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2zM4 15.5l4.5-4.5 4 4 2.5-2.5 5 5M15.5 8.5h.01")
    val Avance = icono("M3.5 12h17M14 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z")
    val Marco = icono("M8 3.5h8A4.5 4.5 0 0 1 20.5 8v8a4.5 4.5 0 0 1-4.5 4.5H8A4.5 4.5 0 0 1 3.5 16V8A4.5 4.5 0 0 1 8 3.5zM16.5 7.5h.01", grosor = 2.1f)
    val Visto = icono("M5.5 12.5l4.2 4.2L18.5 8", grosor = 2.6f)
    /** tus aparatos (Enlace): un altavoz y un móvil, como el «Connect» de Spotify */
    val Aparatos = icono("M12 3h6.5a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H12a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM15.25 11.5a3 3 0 1 0 0 6a3 3 0 1 0 0-6zM15.25 7h.01M4.5 8h1.5a1 1 0 0 1 1 1v11a1 1 0 0 1-1 1H4.5a1 1 0 0 1-1-1V9a1 1 0 0 1 1-1z")
    /** un altavoz (el escenario del Laboratorio) */
    val Altavoz = icono("M7 3h10a1.5 1.5 0 0 1 1.5 1.5v15A1.5 1.5 0 0 1 17 21H7a1.5 1.5 0 0 1-1.5-1.5v-15A1.5 1.5 0 0 1 7 3zM12 11a3.5 3.5 0 1 0 0 7a3.5 3.5 0 1 0 0-7zM12 6.5h.01")
    /** tres deslizadores (el ecualizador) */
    val Ecualizador = icono("M6 4v16M12 4v16M18 4v16M4 14h4M10 8h4M16 16h4")
    /** algo que da vueltas (el 8D) */
    val Orbita = icono("M12 10a2 2 0 1 0 0 4a2 2 0 1 0 0-4zM19.5 12a7.5 7.5 0 1 1-2.2-5.3M19.6 3.6v3.6H16")
    /** ondas que rebotan (la reverb) */
    val Eco = icono("M4 12h.01M8 8.5a5 5 0 0 1 0 7M12 5.5a9.5 9.5 0 0 1 0 13M16 3a13 13 0 0 1 0 18")

    // los dibujos para el icono de una lista
    val Rayo = icono("M13.5 3L5.5 13.2h5.6L10.2 21l8.3-10.6h-5.7z")
    val Libro = icono("M4 5.5C6.8 4.3 9.6 4.4 12 6c2.4-1.6 5.2-1.7 8-.5v13c-2.8-1.2-5.6-1.1-8 .5-2.4-1.6-5.2-1.7-8-.5zM12 6v13")
    val Estrella = icono("M12 3.5l2.6 5.4 5.9.8-4.3 4.1 1 5.8L12 16.8l-5.2 2.8 1-5.8-4.3-4.1 5.9-.8z")
    val Llama = icono("M12 21c3.9 0 6.5-2.6 6.5-6.2 0-3.4-2.3-5.6-3.9-7.6-.4 1.9-1.4 3-2.6 3.6.2-3-1.1-5.6-3.5-7.3.3 3.4-1.5 5.3-3 7.3-1 1.3-1.9 2.6-1.9 4.3C3.6 18.6 7.6 21 12 21z")
    val Pesa = icono("M3 9.5v5M6 7v10M18 7v10M21 9.5v5M6 12h12")
    val Ola = icono("M2.5 15c2.2 0 2.2-2 4.4-2s2.2 2 4.4 2 2.2-2 4.4-2 2.2 2 4.4 2M2.5 10c2.2 0 2.2-2 4.4-2s2.2 2 4.4 2 2.2-2 4.4-2 2.2 2 4.4 2")

    // las marcas de las listas (ver Marcas.kt)
    /** la flecha de dentro del círculo verde de «descargada» */
    val FlechaAbajo = icono("M12 5.5v11.5M6.8 12l5.2 5.2 5.2-5.2", grosor = 3.4f)
    /** un disco duro: la canción está en tu móvil o en tu PC */
    val DiscoDuro = icono("M3.5 13.5h17v4a2.5 2.5 0 0 1-2.5 2.5H6a2.5 2.5 0 0 1-2.5-2.5zM3.5 13.5l2.7-7.4A2.5 2.5 0 0 1 8.6 4.5h6.8a2.5 2.5 0 0 1 2.4 1.6l2.7 7.4M7.5 17h.01M11 17h.01", grosor = 2.2f)
    /** una chispa (hecha con IA) */
    val Chispa = icono("M12 3c.6 4.6 2.4 6.4 7 7-4.6.6-6.4 2.4-7 7-.6-4.6-2.4-6.4-7-7 4.6-.6 6.4-2.4 7-7zM18.5 15.5c.25 1.7.8 2.25 2.5 2.5-1.7.25-2.25.8-2.5 2.5-.25-1.7-.8-2.25-2.5-2.5 1.7-.25 2.25-.8 2.5-2.5z", relleno = true)
    /** un enlace (dos eslabones) */
    val Cadena = icono("M10.2 13.8a4 4 0 0 0 5.6 0l3.1-3.1a4 4 0 0 0-5.6-5.6l-1.4 1.4M13.8 10.2a4 4 0 0 0-5.6 0l-3.1 3.1a4 4 0 0 0 5.6 5.6l1.4-1.4")
    /** solo tuyo (lo que escuchas no sale de tu aparato) */
    val Candado = icono("M7.5 10.5V8a4.5 4.5 0 0 1 9 0v2.5M6 10.5h12a1 1 0 0 1 1 1V19a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1v-7.5a1 1 0 0 1 1-1zM12 14.2v2.3")
    /** compartir (la tarjeta de tu Odisea) */
    val Compartir = icono("M8.6 13.3l6.8 3.9M15.4 6.8l-6.8 3.9M18 3.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5zM6 9.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5zM18 15.5a2.5 2.5 0 1 0 0 5a2.5 2.5 0 1 0 0-5z")
    /** ver (cómo te ven) */
    val Ojo = icono("M2.5 12c2.2-4.2 5.4-6.5 9.5-6.5s7.3 2.3 9.5 6.5c-2.2 4.2-5.4 6.5-9.5 6.5S4.7 16.2 2.5 12zM12 9a3 3 0 1 0 0 6a3 3 0 1 0 0-6z")
}
