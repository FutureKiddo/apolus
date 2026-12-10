// El widget «Cascos»: la batería de tus auriculares Bluetooth, con el mismo cristal que el de Apolus.
//
// La batería la manda el propio aparato por el perfil de manos libres (lo mismo que enseña Ajustes › Bluetooth); se
// lee con BluetoothDevice.getBatteryLevel (oculto en el SDK, pero abierto a las apps; si algún día se cierra, se queda
// el último valor que llegó por el aviso BATTERY_LEVEL_CHANGED). Se repinta al conectar o quitar los cascos
// (CascosReceptor), cada 15 min mientras están conectados (alarma que no despierta el móvil), al tocarlo y, con
// Apolus en marcha, cada vez que cambia su batería (Servicio). Sin cascos: el último nivel y hace cuánto.
package com.nocheconfy.apolus.musica

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.SizeF
import android.widget.RemoteViews
import com.nocheconfy.apolus.MainActivity
import com.nocheconfy.apolus.R

class WidgetCascos : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) = pintar(context)

    override fun onAppWidgetOptionsChanged(context: Context, appWidgetManager: AppWidgetManager, appWidgetId: Int, newOptions: android.os.Bundle) =
        pintar(context)

    override fun onDisabled(context: Context) = alarma(context, false)

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == REFRESCAR) pintar(context) else super.onReceive(context, intent)
    }

    companion object {
        private const val REFRESCAR = "com.nocheconfy.apolus.cascos.REFRESCAR"
        /** en el intent que abre Apolus desde el widget: pide el permiso de «Dispositivos cercanos» */
        const val PEDIR_PERMISO = "com.nocheconfy.apolus.cascos.PERMISO"
        /** el aviso (oculto en el SDK) de que unos cascos han cambiado de batería */
        const val AVISO_BATERIA = "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED"
        private const val EXTRA_BATERIA = "android.bluetooth.device.extra.BATTERY_LEVEL"

        private val PLATA = 0xFFE2E4EA.toInt()
        private val APAGADO = 0xFF6A6C74.toInt()

        fun permiso(ctx: Context) = Build.VERSION.SDK_INT < 31 ||
            ctx.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

        private fun prefs(ctx: Context) = ctx.getSharedPreferences("cascos", Context.MODE_PRIVATE)

        /** Unos cascos conectados: su nombre y su batería (-1: no la dicen). */
        private class Lectura(val nombre: String, val nivel: Int)

        private fun nivelDe(d: BluetoothDevice): Int =
            runCatching { BluetoothDevice::class.java.getMethod("getBatteryLevel").invoke(d) as Int }.getOrDefault(-1)

        private fun conectado(d: BluetoothDevice): Boolean =
            runCatching { BluetoothDevice::class.java.getMethod("isConnected").invoke(d) as Boolean }.getOrDefault(false)

        /** Los cascos (aparatos de audio) conectados ahora mismo. */
        @SuppressLint("MissingPermission")
        private fun conectados(ctx: Context): List<Lectura>? {
            if (!permiso(ctx)) return null
            val bt = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
            if (!bt.isEnabled) return emptyList()
            val tipos = buildSet {
                add(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP)
                add(AudioDeviceInfo.TYPE_BLUETOOTH_SCO)
                if (Build.VERSION.SDK_INT >= 31) { add(AudioDeviceInfo.TYPE_BLE_HEADSET); add(AudioDeviceInfo.TYPE_BLE_SPEAKER) }
            }
            val salidas = ctx.getSystemService(AudioManager::class.java)
                ?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.filter { it.type in tipos }.orEmpty()
            val macs = salidas.map { it.address.uppercase() }.toSet()
            val nombres = salidas.map { it.productName.toString() }.toSet()
            return runCatching { bt.bondedDevices }.getOrNull().orEmpty()
                .filter { d ->
                    val audio = d.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.AUDIO_VIDEO
                    d.address.uppercase() in macs || (d.name != null && d.name in nombres) || (audio && conectado(d))
                }
                .map { Lectura(it.name ?: "Cascos", nivelDe(it)) }
        }

        /** Con Apolus en marcha llega el aviso con el nivel: se guarda (por si getBatteryLevel dejara de ir) y se pinta. */
        fun avisoBateria(ctx: Context, i: Intent) {
            val nivel = i.getIntExtra(EXTRA_BATERIA, -1)
            if (nivel >= 0) prefs(ctx).edit().putInt("aviso", nivel).putLong("avisoCuando", System.currentTimeMillis()).apply()
            pintar(ctx)
        }

        private fun hace(ms: Long): String {
            val min = (System.currentTimeMillis() - ms) / 60_000
            return when {
                min < 1 -> "ahora"
                min < 60 -> "hace $min min"
                min < 24 * 60 -> "hace ${min / 60} h"
                min < 48 * 60 -> "ayer"
                else -> "hace ${min / (24 * 60)} días"
            }
        }

        /** Mientras haya cascos, una alarma cada ~15 min (no despierta el móvil: llega cuando ya está despierto). */
        private fun alarma(ctx: Context, si: Boolean) {
            val p = prefs(ctx)
            if (p.getBoolean("alarma", false) == si) return
            val am = ctx.getSystemService(AlarmManager::class.java) ?: return
            val pi = PendingIntent.getBroadcast(
                ctx, 0, Intent(ctx, WidgetCascos::class.java).setAction(REFRESCAR),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            if (si) am.setInexactRepeating(
                AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + AlarmManager.INTERVAL_FIFTEEN_MINUTES,
                AlarmManager.INTERVAL_FIFTEEN_MINUTES, pi,
            ) else am.cancel(pi)
            p.edit().putBoolean("alarma", si).apply()
        }

        fun pintar(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, WidgetCascos::class.java))
            if (ids.isEmpty()) { alarma(ctx, false); return }
            val p = prefs(ctx)
            val ahora = conectados(ctx)
            val e = when {
                ahora == null -> Vista("Cascos", "—", "Toca para dar permiso", 0, false)
                ahora.isNotEmpty() -> {
                    // si hay varios, los que dicen su batería (y de ellos, los más gastados)
                    val c = ahora.filter { it.nivel >= 0 }.minByOrNull { it.nivel } ?: ahora.first()
                    val aviso = p.getInt("aviso", -1).takeIf { System.currentTimeMillis() - p.getLong("avisoCuando", 0) < 30 * 60_000 }
                    val nivel = if (c.nivel >= 0) c.nivel else aviso ?: -1
                    if (nivel >= 0) p.edit().putString("nombre", c.nombre).putInt("nivel", nivel).putLong("cuando", System.currentTimeMillis()).apply()
                    if (nivel >= 0) Vista("Conectados", "$nivel %", c.nombre, nivel, true)
                    else Vista("Conectados", "··", "${c.nombre} · sin dato de batería", 0, true)
                }
                p.contains("nivel") -> {
                    val nivel = p.getInt("nivel", 0)
                    Vista("Sin conectar", "$nivel %", "${p.getString("nombre", "Cascos")} · ${hace(p.getLong("cuando", 0))}", nivel, false)
                }
                else -> Vista("Sin conectar", "—", "Conecta tus cascos", 0, false)
            }
            alarma(ctx, ahora?.isNotEmpty() == true)
            val tocar = if (ahora == null) PendingIntent.getActivity(
                ctx, 71, Intent(ctx, MainActivity::class.java).putExtra(PEDIR_PERMISO, true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ) else PendingIntent.getBroadcast(
                ctx, 1, Intent(ctx, WidgetCascos::class.java).setAction(REFRESCAR),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val grande = e.en(RemoteViews(ctx.packageName, R.layout.widget_cascos), tocar, conBarra = true)
            val vistas = if (Build.VERSION.SDK_INT >= 31) {
                val peq = e.en(RemoteViews(ctx.packageName, R.layout.widget_cascos_peq), tocar, conBarra = false)
                RemoteViews(mapOf(SizeF(100f, 40f) to peq, SizeF(100f, 100f) to grande))
            } else grande
            mgr.updateAppWidget(ids, vistas)
        }

        private class Vista(val estado: String, val nivel: String, val nombre: String, val barra: Int, val vivo: Boolean) {
            fun en(v: RemoteViews, tocar: PendingIntent, conBarra: Boolean): RemoteViews {
                if (conBarra) {
                    v.setTextViewText(R.id.c_estado, estado)
                    v.setProgressBar(R.id.c_barra, 100, barra, false)
                }
                v.setTextViewText(R.id.c_nivel, nivel)
                v.setTextColor(R.id.c_nivel, if (vivo) PLATA else APAGADO)
                v.setTextViewText(R.id.c_nombre, nombre)
                v.setOnClickPendingIntent(R.id.c_tocar, tocar)
                return v
            }
        }
    }
}

/** Al conectar o quitar unos cascos: se repinta «Cascos» ahora y otra vez a los 3 y 8 s (la batería llega un poco después). */
class CascosReceptor : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendiente = goAsync()
        val h = Handler(Looper.getMainLooper())
        WidgetCascos.pintar(context)
        h.postDelayed({ WidgetCascos.pintar(context) }, 3_000)
        h.postDelayed({ WidgetCascos.pintar(context); pendiente.finish() }, 8_000)
    }
}
