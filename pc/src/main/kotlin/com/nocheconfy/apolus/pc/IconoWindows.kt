// El icono de Apolus en Windows (menú Inicio, barra de tareas, escritorio) = el elegido en Ajustes › Personalización.
// Windows saca el icono de la barra de tareas del acceso del menú Inicio (por el AppUserModelID «Apolus»), y ese acceso
// apuntaba a Apolus.exe: Windows guarda ese icono en su caché por ruta y no lo refresca aunque el programa cambie. Por eso
// cada icono se guarda como un .ico propio con su nombre (una ruta nueva no tiene caché vieja) y los accesos apuntan a él.
package com.nocheconfy.apolus.pc

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.nocheconfy.apolus.musica.SesionWindows
import com.nocheconfy.apolus.plataforma.Contexto
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.win32.StdCallLibrary
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

object IconoWindows {
    private val TAMANOS = listOf(16, 20, 24, 32, 40, 48, 64, 128, 256)

    /** Los accesos de Apolus que haya: el del menú Inicio, el anclado a la barra de tareas y el del escritorio. */
    private fun accesos(): List<File> {
        val datos = System.getenv("APPDATA").orEmpty()
        return listOf(
            File(datos, "Microsoft/Windows/Start Menu/Programs/Apolus.lnk"),
            File(datos, "Microsoft/Internet Explorer/Quick Launch/User Pinned/TaskBar/Apolus.lnk"),
            File(System.getProperty("user.home"), "Desktop/Apolus.lnk"),
        ).filter { it.exists() }
    }

    /**
     * Dibuja el icono [clave] a .ico (si no está ya). Hay que llamarlo desde el hilo de la ventana (dibuja con Compose);
     * lo de los accesos va en [ponerEnAccesos], que es lento (fuera de ese hilo).
     */
    fun preparar(ctx: Contexto, clave: String): File {
        val dir = File(ctx.filesDir, "iconos").apply { mkdirs() }
        val ico = File(dir, "apolus-" + clave.lowercase().replace(Regex("[^a-z0-9]"), "") + ".ico")
        if (!ico.exists() || ico.length() == 0L) ico.writeBytes(ico(TAMANOS.map { it to png(clave, it) }))
        return ico
    }

    /** Pone [ico] en los accesos que aún no lo lleven (con su AppUserModelID) y avisa a Windows para que lo repinte. */
    fun ponerEnAccesos(ctx: Contexto, ico: File) {
        val marca = File(ctx.filesDir, "iconos/puesto")
        val hecho = if (marca.exists()) marca.readLines().toSet() else emptySet()
        val faltan = accesos().filter { "${it.path}|${ico.path}|${it.lastModified()}" !in hecho }
        if (faltan.isEmpty()) return
        fun comillas(s: String) = "'" + s.replace("'", "''") + "'"
        val orden = buildString {
            append("\$ws = New-Object -ComObject WScript.Shell; ")
            for (l in faltan) append("\$s = \$ws.CreateShortcut(${comillas(l.path)}); \$s.IconLocation = ${comillas(ico.path + ",0")}; \$s.Save(); ")
        }
        val ps = ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-Command", orden).redirectErrorStream(true).start()
        ps.inputStream.readBytes()
        if (ps.waitFor() != 0) return
        // guardar el acceso puede quitarle el AppUserModelID: se le vuelve a poner (si no, la ventana no se junta con él)
        val ayudante = SesionWindows.ayudante()
        for (l in faltan) runCatching { ayudante?.let { ProcessBuilder(it.path, "--acceso", l.path).start().waitFor() } }
        // lo que Apolus ya sabía del acceso del menú Inicio (ver marcarAcceso): sigue marcado
        accesos().firstOrNull { it.path.endsWith("Programs${File.separator}Apolus.lnk") || it.path.endsWith("Programs/Apolus.lnk") }?.let {
            File(ctx.filesDir, "acceso-marcado").writeText("${it.path}|${it.lastModified()}")
        }
        marca.writeText(accesos().joinToString("\n") { "${it.path}|${ico.path}|${it.lastModified()}" })
        // SHCNE_ASSOCCHANGED: que el Explorador vuelva a leer los iconos
        runCatching { Native.load("shell32", Shell32::class.java).SHChangeNotify(0x08000000, 0, null, null) }
    }

    @Suppress("FunctionName")
    private interface Shell32 : StdCallLibrary {
        fun SHChangeNotify(evento: Int, flags: Int, a: Pointer?, b: Pointer?)
    }

    /** El icono [clave] dibujado a [lado] px, en PNG (cada tamaño dibujado a su tamaño: nítido también en pequeño). */
    internal fun png(clave: String, lado: Int): ByteArray {
        val escena = ImageComposeScene(lado, lado, Density(1f)) { com.nocheconfy.apolus.ui.IconoApp(clave, lado.dp) }
        try {
            escena.render(0)
            return escena.render(16_000_000).encodeToData()!!.bytes
        } finally {
            escena.close()
        }
    }

    /** Un .ico con una imagen PNG por tamaño (Windows lo admite desde Vista). */
    private fun ico(imagenes: List<Pair<Int, ByteArray>>): ByteArray {
        val cabecera = ByteBuffer.allocate(6 + 16 * imagenes.size).order(ByteOrder.LITTLE_ENDIAN)
        cabecera.putShort(0).putShort(1).putShort(imagenes.size.toShort())
        var desplazamiento = 6 + 16 * imagenes.size
        for ((lado, datos) in imagenes) {
            cabecera.put((if (lado >= 256) 0 else lado).toByte()).put((if (lado >= 256) 0 else lado).toByte())
            cabecera.put(0).put(0).putShort(1).putShort(32).putInt(datos.size).putInt(desplazamiento)
            desplazamiento += datos.size
        }
        return ByteArrayOutputStream().apply {
            write(cabecera.array())
            for ((_, datos) in imagenes) write(datos)
        }.toByteArray()
    }
}
