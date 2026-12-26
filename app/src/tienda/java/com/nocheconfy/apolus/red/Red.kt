// La versión de la tienda no tiene internet: solo la música del móvil (lo de YouTube va solo en tu versión personal).
// Mismas funciones que el Red.kt de la versión personal, para que el resto de la app sea igual en las dos.
package com.nocheconfy.apolus.red

import com.nocheconfy.apolus.datos.Cancion

object Red {
    const val disponible = false

    suspend fun sugerencias(texto: String): List<String> = emptyList()

    suspend fun buscar(texto: String, tipo: TipoRed): ResultadosRed = ResultadosRed()

    suspend fun album(a: AlbumRed): List<Cancion> = emptyList()

    suspend fun canal(url: String): CanalRed = throw FalloRed("Esta versión de Apolus no tiene internet")

    suspend fun artista(a: ArtistaRed): PerfilArtista = throw FalloRed("Esta versión de Apolus no tiene internet")

    suspend fun mezcla(video: String): List<Cancion> = emptyList()

    suspend fun relacionados(nombre: String): List<String> = emptyList()

    suspend fun cancionPara(titulo: String, artista: String): Cancion? = null

    data class Pedida(val titulo: String, val artista: String, val portada: String?)

    suspend fun tendencias(pais: String, cuantas: Int = 25): List<Pedida> = emptyList()

    suspend fun buscarListas(texto: String): List<AlbumRed> = emptyList()

    suspend fun listaSpotify(enlace: String): com.nocheconfy.apolus.datos.Spotify.Lista =
        throw FalloRed("Traer una lista por su enlace solo está en tu versión personal de Apolus")

    suspend fun portadaSpotify(uri: String): String? = null

    suspend fun listaYoutube(enlace: String, maximo: Int = 200): ListaRed =
        throw FalloRed("Traer una lista por su enlace solo está en tu versión personal de Apolus")

    suspend fun lista(url: String, maximo: Int = 120): List<Cancion> = emptyList()

    fun audio(video: String, calidad: String): AudioRed = throw FalloRed("Esta versión de Apolus no tiene internet")

    fun olvidarAudio(video: String) {}

    fun calentar() {}
}
