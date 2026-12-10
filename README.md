<p align="center"><img src="pc/src/main/resources/icono.png" width="112" alt="Apolus"></p>

<h1 align="center">Apolus</h1>

<p align="center">Tu música del móvil, del PC y de internet, con letras que van al segundo.<br>Para Android y Windows.</p>

---

## Qué hace

- **Tu música y la de internet.** La de tu carpeta Música, con sus portadas, y la de YouTube Music para buscar, escuchar y guardar sin conexión (con [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor)).
- **Letras palabra a palabra.** De LyricsPlus y LRCLIB, ajustadas solas a tu versión de cada canción, con duetos a cada lado.
- **Enlace.** El móvil, la tablet y el PC se ven en la misma Wi-Fi: pasa lo que suena de uno a otro o usa uno como mando del otro. Cifrado de punta a punta y con un código de 6 cifras para enlazar.
- **Laboratorio de sonido.** Ecualizador de 10 bandas, «Escenario» (coloca la voz, los graves y el ambiente por una sala), espacial, 8D, reverb y sonoridad. Todo el procesado es propio.
- **Lo que escuchas.** Eco (lo último), Olimpo (lo que más), mezclas automáticas y tu tiempo de escucha. Puedes traer tus listas y tu historial de Spotify («Descargar tus datos»).
- **Estilos del reproductor.** Portada, tocadiscos con el título escrito en el disco y más; con el color de lo que suena.
- **Widgets** en Android y sesión multimedia de Windows (teclas multimedia, panel de volumen).

## Descargar

En [Releases](../../releases): `Apolus-x.y.z.apk` para Android (10 o más nuevo) e `Instalar Apolus x.y.z.exe` para Windows 10/11.
También está en la tienda de Elysium.

## Compilar

Hace falta JDK 17 y el SDK de Android (compileSdk 36).

```sh
# Android (la versión completa, con internet)
./gradlew :app:assemblePersonalRelease

# Android sin internet (solo la música del móvil)
./gradlew :app:assembleTiendaRelease

# Windows
./gradlew :pc:createDistributable
```

La versión de Windows lleva un pequeño ayudante en C# (`pc/sesion`) que se presenta a Windows como el reproductor «Apolus». Se compila con .NET 10 y va en `pc/recursos/windows`:

```sh
dotnet publish pc/sesion -c Release -r win-x64 --self-contained true -p:PublishSingleFile=true -o pc/recursos/windows
```

## Estructura

| Carpeta | Qué hay |
|---|---|
| `comun/src` | Lo que comparten el móvil y el PC: datos, letras, Enlace, Laboratorio de sonido y casi toda la interfaz (Compose). |
| `comun/red-personal` | Lo de internet: búsqueda y audio de YouTube Music (NewPipe Extractor). |
| `app` | Android: reproductor (Media3), widgets, iconos y lo propio del móvil. |
| `pc` | Windows: Compose Desktop, motor de audio, bandeja y el ayudante de la sesión multimedia. |

## Licencia

Apolus es software libre con licencia **GNU GPL v3** (ver [LICENSE](LICENSE)), la misma de NewPipe Extractor.

Usa también: AndroidX Media3 y Compose (Apache 2.0), Haze (Apache 2.0), jaudiotagger (LGPL), JNA (Apache 2.0 / LGPL), org.json y las fuentes Inter, Inter Tight, Unbounded y Bricolage Grotesque (SIL Open Font License 1.1).

Apolus no está afiliado con YouTube, Google, Spotify ni Apple. Las letras y la música son de sus autores.
