// Lo que suena y cómo, tal como lo enseña la interfaz (en el móvil lo rellena el mando de Media3; en el PC, el suyo).
package com.nocheconfy.apolus.musica

import com.nocheconfy.apolus.datos.Cancion

data class EstadoMusica(
    val cancion: Cancion? = null,
    val sonando: Boolean = false,
    val duracion: Long = 0,
    /** lo que viene después de la de ahora, en el orden en que va a sonar (con el aleatorio incluido) */
    val siguientes: List<Pair<Int, Cancion>> = emptyList(),
    val aleatorio: Boolean = false,
    /** Repetir.NO / UNA / TODAS */
    val repetir: Int = Repetir.NO,
    val desde: String = "",
)

/** Cómo se repite (los mismos números que Media3). */
object Repetir {
    const val NO = 0
    const val UNA = 1
    const val TODAS = 2
}
