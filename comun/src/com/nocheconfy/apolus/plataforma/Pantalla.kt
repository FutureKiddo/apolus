package com.nocheconfy.apolus.plataforma

/** El tamaño de la pantalla (o de la ventana, en el PC) en dp. [altoReal]: con lo que tapan las barras del sistema. */
data class Pantalla(val ancho: Int, val alto: Int, val altoReal: Int = alto)
