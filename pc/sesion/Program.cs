// ApolusSesion: Apolus para PC es Java y Java no puede hablar con la «sesión multimedia» de Windows (lo que ven el
// panel de volumen, las teclas de música, FluentFlyout y Orbit). Este ayudante lo hace por él:
//
//   · Apolus le escribe por su entrada una línea JSON con lo que suena cada vez que cambia
//     {"t":título,"a":artista,"al":álbum,"p":portada.jpg,"s":"sonando|pausa|nada","pos":ms,"dur":ms}
//   · él contesta por su salida lo que se pulsa fuera: play, pause, next, prev, seek <ms>.
//
// Se presenta como «Apolus» (AppUserModelID), el mismo que lleva su acceso del menú Inicio, así que Windows y Orbit lo
// enseñan con su nombre y su icono. Se cierra solo cuando Apolus se cierra (se acaba su entrada).
//
// `ApolusSesion --acceso <archivo.lnk>`: le pone ese AppUserModelID al acceso de Apolus (una vez, al instalar).
using System.Runtime.InteropServices;
using System.Text;
using System.Text.Json;
using Windows.Media;
using Windows.Media.Playback;
using Windows.Storage;
using Windows.Storage.Streams;

const string Id = "Apolus";

if (args.Length == 2 && args[0] == "--acceso")
{
    return Acceso.Poner(args[1], Id) ? 0 : 1;
}

Nativo.SetCurrentProcessExplicitAppUserModelID(Id);
Console.InputEncoding = Encoding.UTF8;
var salida = new StreamWriter(Console.OpenStandardOutput(), new UTF8Encoding(false)) { AutoFlush = true };
var cerrojo = new object();
void Decir(string s)
{
    lock (cerrojo) salida.WriteLine(s);
}

var reproductor = new MediaPlayer();
reproductor.CommandManager.IsEnabled = false; // los botones no tocan este reproductor (vacío): se los pasamos a Apolus
var smtc = reproductor.SystemMediaTransportControls;
smtc.IsEnabled = true;
smtc.IsPlayEnabled = true;
smtc.IsPauseEnabled = true;
smtc.IsNextEnabled = true;
smtc.IsPreviousEnabled = true;
smtc.IsStopEnabled = true;
smtc.PlaybackStatus = MediaPlaybackStatus.Closed;

smtc.ButtonPressed += (_, e) =>
{
    string? orden = e.Button switch
    {
        SystemMediaTransportControlsButton.Play => "play",
        SystemMediaTransportControlsButton.Pause => "pause",
        SystemMediaTransportControlsButton.Stop => "pause",
        SystemMediaTransportControlsButton.Next => "next",
        SystemMediaTransportControlsButton.Previous => "prev",
        _ => null,
    };
    if (orden != null) Decir(orden);
};
smtc.PlaybackPositionChangeRequested += (_, e) => Decir("seek " + (long)e.RequestedPlaybackPosition.TotalMilliseconds);

string clave = "";
string? linea;
while ((linea = Console.ReadLine()) != null)
{
    try
    {
        using var doc = JsonDocument.Parse(linea);
        var j = doc.RootElement;
        string T(string k) => j.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.String ? v.GetString() ?? "" : "";
        long N(string k) => j.TryGetProperty(k, out var v) && v.ValueKind == JsonValueKind.Number ? v.GetInt64() : 0;

        string estado = T("s");
        if (estado == "nada")
        {
            smtc.PlaybackStatus = MediaPlaybackStatus.Closed;
            smtc.DisplayUpdater.ClearAll();
            smtc.DisplayUpdater.Update();
            clave = "";
            continue;
        }

        // lo que se ve (título, artista, portada): solo cuando cambia la canción o llega su portada
        string nueva = T("t") + "\u0001" + T("a") + "\u0001" + T("al") + "\u0001" + T("p");
        if (nueva != clave)
        {
            clave = nueva;
            var d = smtc.DisplayUpdater;
            d.ClearAll();
            d.Type = MediaPlaybackType.Music;
            d.AppMediaId = Id;
            d.MusicProperties.Title = T("t");
            d.MusicProperties.Artist = T("a");
            d.MusicProperties.AlbumTitle = T("al");
            string portada = T("p");
            if (portada.Length > 0 && File.Exists(portada))
            {
                try
                {
                    var archivo = await StorageFile.GetFileFromPathAsync(portada);
                    d.Thumbnail = RandomAccessStreamReference.CreateFromFile(archivo);
                }
                catch
                {
                    // sin portada
                }
            }
            d.Update();
        }

        smtc.PlaybackStatus = estado == "sonando" ? MediaPlaybackStatus.Playing : MediaPlaybackStatus.Paused;
        long dur = Math.Max(0, N("dur"));
        long pos = Math.Clamp(N("pos"), 0, Math.Max(dur, 0));
        smtc.UpdateTimelineProperties(new SystemMediaTransportControlsTimelineProperties
        {
            StartTime = TimeSpan.Zero,
            EndTime = TimeSpan.FromMilliseconds(dur),
            MinSeekTime = TimeSpan.Zero,
            MaxSeekTime = TimeSpan.FromMilliseconds(dur),
            Position = TimeSpan.FromMilliseconds(pos),
        });
    }
    catch
    {
        // una línea rota: se espera a la siguiente
    }
}

smtc.PlaybackStatus = MediaPlaybackStatus.Closed;
smtc.DisplayUpdater.ClearAll();
smtc.DisplayUpdater.Update();
reproductor.Dispose();
return 0;

static class Nativo
{
    [DllImport("shell32.dll", CharSet = CharSet.Unicode)]
    public static extern int SetCurrentProcessExplicitAppUserModelID(string id);
}

/// <summary>Ponerle el AppUserModelID a un acceso directo (para que Windows sepa el nombre y el icono de «Apolus»).</summary>
static class Acceso
{
    [ComImport, Guid("886D8EEB-8CF2-4446-8D02-CDBA1DBDCF99"), InterfaceType(ComInterfaceType.InterfaceIsIUnknown)]
    private interface IPropertyStore
    {
        void GetCount(out uint n);
        void GetAt(uint i, out ClavePropiedad k);
        void GetValue(ref ClavePropiedad k, out Variante v);
        void SetValue(ref ClavePropiedad k, ref Variante v);
        void Commit();
    }

    [StructLayout(LayoutKind.Sequential, Pack = 4)]
    private struct ClavePropiedad
    {
        public Guid Formato;
        public uint Id;
    }

    [StructLayout(LayoutKind.Explicit, Size = 24)]
    private struct Variante
    {
        [FieldOffset(0)] public ushort Tipo;
        [FieldOffset(8)] public IntPtr Puntero;
    }

    [DllImport("shell32.dll", CharSet = CharSet.Unicode, PreserveSig = false)]
    private static extern void SHGetPropertyStoreFromParsingName(string ruta, IntPtr bind, int flags, ref Guid iid,
        [MarshalAs(UnmanagedType.Interface)] out IPropertyStore store);

    public static bool Poner(string lnk, string id)
    {
        try
        {
            var iid = typeof(IPropertyStore).GUID;
            SHGetPropertyStoreFromParsingName(lnk, IntPtr.Zero, 2 /* GPS_READWRITE */, ref iid, out var store);
            var clave = new ClavePropiedad { Formato = new Guid("9F4C2855-9F79-4B39-A8D0-E1D42DE1D5F3"), Id = 5 };
            var v = new Variante { Tipo = 31 /* VT_LPWSTR */, Puntero = Marshal.StringToCoTaskMemUni(id) };
            try
            {
                store.SetValue(ref clave, ref v);
                store.Commit();
            }
            finally
            {
                Marshal.FreeCoTaskMem(v.Puntero);
                Marshal.ReleaseComObject(store);
            }
            return true;
        }
        catch
        {
            return false;
        }
    }
}
