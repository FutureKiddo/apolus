// La prueba del Enlace, sin ventana: dos Apolus de prueba en el mismo PC (cada uno con su carpeta, en 127.0.0.1 y
// mudos), uno que suena («a») y otro que lo manda y luego se trae la música («b»). Escriben lo que ven en enlace.log
// de su carpeta. Nunca tocan tus datos de verdad.
//
//   Apolus.exe --prueba-enlace=a -Dapolus.datos=…\a -Dapolus.enlace.puerto=48866 -Dapolus.enlace.soloLocal=1 -Dapolus.enlace.aceptar=1
//   Apolus.exe --prueba-enlace=b -Dapolus.datos=…\b -Dapolus.enlace.puerto=48876 -Dapolus.enlace.soloLocal=1 -Dapolus.enlace.aceptar=1 -Dapolus.enlace.sinCoincidir=1
package com.nocheconfy.apolus.pc

import com.nocheconfy.apolus.datos.Biblioteca
import com.nocheconfy.apolus.datos.EnRed
import com.nocheconfy.apolus.datos.Escuchas
import com.nocheconfy.apolus.datos.Opciones
import com.nocheconfy.apolus.datos.Sincronias
import com.nocheconfy.apolus.enlace.Enlace
import com.nocheconfy.apolus.musica.Mando
import com.nocheconfy.apolus.plataforma.Contexto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

internal fun pruebaEnlace(papel: String) {
    System.setProperty("apolus.prueba", "1")
    System.setProperty("apolus.mudo", "1")
    val ctx = Contexto.app
    val log = File(ctx.filesDir, "enlace.log").apply { writeText("") }
    val t0 = System.currentTimeMillis()
    fun di(s: String) {
        val l = "[%5.1f s] %s: %s".format((System.currentTimeMillis() - t0) / 1000.0, papel, s)
        println(l)
        log.appendText(l + "\n")
    }
    fun ver(que: String) = runBlocking(Dispatchers.Main) {
        val e = Mando.estado.value
        di("$que → «${e.cancion?.titulo}» suena=${e.sonando} pos=${Mando.posicion() / 1000} s cola=${e.siguientes.size}" +
            " · mando=${Enlace.controlando.value?.let { Enlace.nombreDe(it) }} · escuchas=${Escuchas.totalMs.value / 1000} s" +
            " · ruta=${e.cancion?.ruta?.take(40)}")
    }
    fun aparatos() = di("aparatos: " + Enlace.aparatos.value.joinToString { "${it.nombre}(enlazado=${it.enlazado}, conectado=${it.conectado}, suena=${it.suena?.cancion?.titulo}/${it.suena?.sonando})" })
    Opciones.cargar(ctx); Escuchas.cargar(ctx); Sincronias.cargar(ctx); EnRed.cargar(ctx)
    runBlocking {
        Biblioteca.cargar(ctx)
        di("${Biblioteca.canciones.value.size} canciones")
        withContext(Dispatchers.Main) { Enlace.iniciar(ctx) }
        when (papel) {
            "a" -> {
                val lista = Biblioteca.buscar(Biblioteca.canciones.value, "humble").take(1) + Biblioteca.canciones.value.shuffled().take(5)
                withContext(Dispatchers.Main) { Mando.tocar(lista, 0, nombre = "Prueba A") }
                repeat(38) { Thread.sleep(2000); ver("A"); if (it % 5 == 0) aparatos() }
            }
            else -> {
                var ok = false
                val hecho = java.util.concurrent.CountDownLatch(1)
                Enlace.probarEnlace(48866) { ok = it; hecho.countDown() }
                hecho.await()
                di("enlazado: $ok")
                Thread.sleep(2500); aparatos()
                // como Spotify: aquí no suena nada y en A sí → B ya lo enseña y lo manda, sin tocar nada
                ver("B sin tocar nada")
                val a = Enlace.primero() ?: return@runBlocking di("FALLO: sin conexión")
                withContext(Dispatchers.Main) { Enlace.escucharEn(a) }
                Thread.sleep(1500); ver("B mandando A")
                withContext(Dispatchers.Main) { Mando.alternar() }
                Thread.sleep(1500); ver("B: pausa en A")
                withContext(Dispatchers.Main) { Mando.alternar() }
                Thread.sleep(1500); ver("B: sigue en A")
                withContext(Dispatchers.Main) { Mando.saltar(60_000) }
                Thread.sleep(1500); ver("B: A a 1:00")
                withContext(Dispatchers.Main) { Mando.siguiente() }
                Thread.sleep(1500); ver("B: siguiente en A")
                withContext(Dispatchers.Main) { Mando.anterior() }
                Thread.sleep(1500); ver("B: anterior en A")
                withContext(Dispatchers.Main) { Mando.saltar(30_000) }
                Thread.sleep(1500); ver("B: A a 0:30")
                withContext(Dispatchers.Main) { Enlace.escucharEn(null) }
                repeat(6) { Thread.sleep(1500); ver("B: traída aquí") }
                // a los 30 s cuenta una escucha, y al medio minuto se manda a A
                Thread.sleep(32_000); ver("B tras 40 s")
                Thread.sleep(8_000); aparatos(); ver("B fin")
            }
        }
    }
    di("fin")
    kotlin.system.exitProcess(0)
}

/**
 * ¿Escucha en la red el PC al abrir? Sin aparatos enlazados no (para que Windows no pregunte por el cortafuegos en un PC
 * que no es tuyo) y, al abrir «Dispositivos» (despertar), sí. Con -Dapolus.datos=… (una carpeta de prueba) y
 * -Dapolus.enlace.soloLocal=1 (127.0.0.1: tampoco pregunta nada aquí).
 */
internal fun pruebaEscucha() {
    System.setProperty("apolus.prueba", "1")
    System.setProperty("apolus.mudo", "1")
    val ctx = Contexto.app
    Opciones.cargar(ctx)
    fun puerto() = runCatching { java.net.Socket().use { it.connect(java.net.InetSocketAddress("127.0.0.1", System.getProperty("apolus.enlace.puerto")?.toIntOrNull() ?: 47766), 500) }; true }.getOrDefault(false)
    runBlocking {
        withContext(Dispatchers.Main) { Enlace.iniciar(ctx) }
        Thread.sleep(1500)
        println("escucha: al abrir activo=${Enlace.activo.value} puerto=${puerto()}")
        withContext(Dispatchers.Main) { Enlace.despertar() }
        Thread.sleep(1500)
        println("escucha: tras despertar activo=${Enlace.activo.value} puerto=${puerto()}")
    }
    kotlin.system.exitProcess(0)
}
