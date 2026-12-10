// Los tipos de letra que añades tú (archivos .ttf u .otf, por ejemplo de Google Fonts): se copian a filesDir/fuentes y
// salen en el menú «Tipos de letra» con su ejemplo. En la letra se eligen como «archivo:<nombre del archivo>».
package com.nocheconfy.apolus.datos

import androidx.compose.runtime.mutableIntStateOf
import com.nocheconfy.apolus.plataforma.Contexto
import com.nocheconfy.apolus.plataforma.Fuentes
import java.io.File

object FuentesPropias {
    const val PREFIJO = "archivo:"

    /** Dónde están (se sabe al cargar los ajustes, al abrir la app). */
    var carpeta: File? = null
        private set

    /** Cambia al añadir o borrar una (para que el menú se redibuje). */
    val version = mutableIntStateOf(0)

    fun iniciar(ctx: Contexto) {
        carpeta = File(ctx.filesDir, "fuentes").apply { mkdirs() }
    }

    fun archivo(clave: String): File? = carpeta?.let { File(it, clave.removePrefix(PREFIJO)) }?.takeIf { it.exists() }

    /** Las añadidas: (clave, nombre bonito), por orden alfabético. */
    fun lista(): List<Pair<String, String>> {
        version.intValue
        return carpeta?.listFiles { f -> f.extension.lowercase() in setOf("ttf", "otf") }
            ?.sortedBy { it.name.lowercase() }
            ?.map { PREFIJO + it.name to it.nameWithoutExtension } ?: emptyList()
    }

    /** Copia una fuente y devuelve su clave (null si el archivo no es un tipo de letra que se pueda usar). */
    fun anadir(nombreArchivo: String, datos: ByteArray): String? {
        val dir = carpeta ?: return null
        val ext = nombreArchivo.substringAfterLast('.', "ttf").lowercase().let { if (it in setOf("ttf", "otf")) it else "ttf" }
        var base = bonito(nombreArchivo.substringBeforeLast('.')).ifBlank { "Mi letra" }
        var f = File(dir, "$base.$ext")
        var n = 2
        while (f.exists()) { f = File(dir, "$base $n.$ext"); n++ }
        f.writeBytes(datos)
        if (!Fuentes.valida(f)) {
            f.delete()
            return null
        }
        version.intValue++
        return PREFIJO + f.name
    }

    fun borrar(clave: String) {
        archivo(clave)?.delete()
        if (Op.letFuente.v == clave) Op.letFuente.poner(Op.letFuente.def)
        version.intValue++
    }

    /** «PlayfairDisplay-VariableFont_wght» → «Playfair Display». */
    fun bonito(s: String): String = s
        .replace(Regex("""\[.*?]"""), "")
        .replace(Regex("""[-_ ]?(VariableFont|Variable)[-_A-Za-z,]*"""), "")
        .replace(Regex("""[-_ ](Regular|Medium|Bold|Light|Black|Thin|SemiBold|ExtraBold|Italic)$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""([a-z])([A-Z])"""), "$1 $2")
        .replace('_', ' ').replace('-', ' ')
        .replace(Regex("""[\\/:*?"<>|]"""), "")
        .replace(Regex(" +"), " ").trim()
        .replaceFirstChar { it.uppercase() }
}
