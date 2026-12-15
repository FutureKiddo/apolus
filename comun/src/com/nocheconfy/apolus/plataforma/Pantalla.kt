package com.nocheconfy.apolus.plataforma

/** El tamaño de la pantalla (o de la ventana, en el PC) en dp. [altoReal]: con lo que tapan las barras del sistema. */
data class Pantalla(val ancho: Int, val alto: Int, val altoReal: Int = alto)

/** «este móvil», «esta tablet», «este PC». */
val Dispositivo.este: String get() = if (nombre == "tablet") "esta tablet" else "este $nombre"

/** «el móvil», «la tablet», «el PC». */
val Dispositivo.conEl: String get() = if (nombre == "tablet") "la tablet" else "el $nombre"

/** «del móvil», «de la tablet», «del PC». */
val Dispositivo.conDel: String get() = if (nombre == "tablet") "de la tablet" else "del $nombre"
