<p align="center"><img src="docs/media/apolus.png" width="112" alt="Apolus"></p>

<h1 align="center">Apolus</h1>

<p align="center">Tu música, con su letra. Un reproductor gratis y libre para Android y Windows:<br>tu música, la de YouTube Music y letras que se encienden palabra a palabra.</p>

<p align="center">
  <a href="https://futurekiddo.github.io/apolus/"><b>La web</b></a> ·
  <a href="https://github.com/FutureKiddo/apolus/releases/latest/download/Apolus-Android.apk"><b>Descargar para Android</b></a> ·
  <a href="https://github.com/FutureKiddo/apolus/releases/latest/download/Instalar-Apolus-Windows.exe"><b>Descargar para Windows</b></a>
</p>

<p align="center">
  <img src="docs/media/inicio.webp" width="190" alt="Inicio: Oráculo, lo que suena y tus mezclas">
  <img src="docs/media/letra.webp" width="190" alt="La letra palabra a palabra">
  <img src="docs/media/biblioteca.webp" width="190" alt="La Biblioteca con listas, álbumes y artistas">
  <img src="docs/media/traer.webp" width="190" alt="Traer una lista de Spotify, YouTube Music o Amazon Music">
</p>

<p align="center"><img src="docs/media/pc-letra.webp" width="780" alt="Apolus en Windows, con la letra a pantalla completa"></p>

<p align="center"><sub>Los artistas, canciones y portadas de las capturas son de ejemplo.</sub></p>

---

## Descargar

Apolus se descarga por su cuenta: **no hace falta Elysium** ni ninguna otra app.

| | Archivo | Para |
|---|---|---|
| Android | [`Apolus-Android.apk`](https://github.com/FutureKiddo/apolus/releases/latest/download/Apolus-Android.apk) | Móviles y tablets con Android 10 o más nuevo |
| Windows | [`Instalar-Apolus-Windows.exe`](https://github.com/FutureKiddo/apolus/releases/latest/download/Instalar-Apolus-Windows.exe) | Windows 10 y 11 de 64 bits (se instala en tu usuario, sin permisos de administrador) |

Los enlaces llevan siempre a la última versión. Las anteriores están en [Releases](https://github.com/FutureKiddo/apolus/releases).

- **Android** te pedirá permiso para instalar apps de fuera de Google Play: dale a «Permitir» una vez.
- **Windows** puede avisar con SmartScreen porque el instalador no está firmado: «Más información» y luego «Ejecutar de todas formas».
- Si ya usas **Elysium**, Apolus también está en su tienda y se actualiza igual. Es opcional.

## Qué hace

- **Letras palabra a palabra.** De LyricsPlus y LRCLIB, ajustadas solas a tu versión de cada canción, con los duetos a cada lado. En el PC y la tablet, a pantalla completa y en grande.
- **Tu música y la de internet.** La de tu carpeta Música, con sus portadas, y la de YouTube Music para buscar, escuchar y guardar sin conexión (con [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor)).
- **Biblioteca, toda junta.** Listas, álbumes y artistas en una sola vista, con lo último que escuchaste arriba. Pastillas para quedarte con una cosa (Listas, Álbumes, Artistas, Canciones, Carpetas), orden por recientes o de la A a la Z, en lista o en cuadrícula, y un corazón para los artistas que te gustan.
- **Traer tus listas.** Pega el enlace de una lista de Spotify, YouTube Music o YouTube y entra en tu Biblioteca. Las de Amazon Music, Apple Music, Deezer o Tidal se traen con capturas: Apolus lee el texto en tu aparato, sin subirlo a ningún sitio. Los álbumes y sencillos traídos van a Álbumes, no a Listas.
- **Laboratorio de sonido.** Ecualizador de 10 bandas, «Escenario» (coloca la voz, los graves y el ambiente por una sala), espacial, 8D, reverb y sonoridad. Todo el procesado es propio.
- **Amigos.** Añade a tus amigos con un código de seis letras y mira lo que escuchan en ese momento, sus listas, sus discos y sus artistas. El mismo perfil en el móvil, la tablet y el PC.
- **Enlace.** El móvil, la tablet y el PC se ven en la misma Wi-Fi: pasa lo que suena de uno a otro o usa uno como mando del otro. Cifrado de punta a punta, con un código de 6 cifras para enlazar.
- **Álbumes y artistas.** Cada página se tiñe del color de su carátula, con sus canciones más escuchadas, sus álbumes y sus vídeos.
- **Lo que escuchas.** Musas (tus «Me gusta»), Eco (lo último), Olimpo (lo que más), Oráculo (aleatorio de todo), mezclas automáticas y tu tiempo de escucha. También tu historial de Spotify, con el archivo de «Descargar tus datos».
- **Estilos del reproductor.** Portada, tocadiscos, carrusel de portadas a los lados y más, con el color de lo que suena. El color de los botones se elige: dorado de serie.
- **Widgets** en Android y sesión multimedia de Windows (teclas multimedia, panel de volumen, mini reproductor).

<p align="center">
  <img src="docs/media/reproductor.webp" width="190" alt="El reproductor">
  <img src="docs/media/albumes.webp" width="190" alt="Álbumes en cuadrícula">
  <img src="docs/media/amigos.webp" width="190" alt="Tu perfil y tus amigos">
  <img src="docs/media/laboratorio.webp" width="190" alt="El Laboratorio de sonido">
</p>

<p align="center"><img src="docs/media/pc-biblioteca.webp" width="780" alt="Apolus en Windows, con la Biblioteca a la izquierda"></p>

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
| `servidor` | El servidor de Amigos (tablas y funciones SQL para Supabase) y sus pruebas en local. |
| `docs` | La web, [futurekiddo.github.io/apolus](https://futurekiddo.github.io/apolus/) (GitHub Pages). |

## Licencia

Apolus es software libre con licencia **GNU GPL v3** (ver [LICENSE](LICENSE)), la misma de NewPipe Extractor.

Usa también: AndroidX Media3 y Compose (Apache 2.0), Haze (Apache 2.0), jaudiotagger (LGPL), JNA (Apache 2.0 / LGPL), org.json y las fuentes Inter, Inter Tight, Unbounded y Bricolage Grotesque (SIL Open Font License 1.1).

Apolus no está afiliado con YouTube, Google, Spotify, Amazon ni Apple. Las letras y la música son de sus autores.
