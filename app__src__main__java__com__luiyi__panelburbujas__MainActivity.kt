package com.luiyi.panelburbujas

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.*

class MainActivity : Activity() {
    private class P(val name: String, val ok: () -> Boolean, val ask: () -> Unit)

    private lateinit var list: List<P>
    private val rows = ArrayList<TextView>()
    private var chain = -1

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val pkg = Uri.parse("package:$packageName")
        list = listOf(
            P("Mostrar sobre otras apps (panel flotante)", { Settings.canDrawOverlays(this) },
                { go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)) }),
            P("Modificar ajustes del sistema (brillo, rotación)", { Settings.System.canWrite(this) },
                { go(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, pkg)) }),
            P("No molestar y modo silencio", { nm.isNotificationPolicyAccessGranted },
                { go(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }),
            P("Notificaciones (aviso del panel)",
                { Build.VERSION.SDK_INT < 33 || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED },
                { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }),
            P("Accesibilidad (botón de captura)",
                { Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains(packageName) == true },
                { go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        )

        val d = resources.displayMetrics.density
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val p = (20 * d).toInt(); setPadding(p, (48 * d).toInt(), p, p)
        }
        col.addView(TextView(this).apply { text = "Panel de burbujas"; textSize = 26f })
        col.addView(TextView(this).apply { text = "Da cada permiso para que todos los botones funcionen."; setPadding(0, 0, 0, (12 * d).toInt()) })
        list.forEach { p ->
            val tv = TextView(this).apply { textSize = 16f; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
            rows.add(tv)
            val btn = Button(this).apply { text = "Dar"; setOnClickListener { p.ask() } }
            col.addView(LinearLayout(this).apply { gravity = android.view.Gravity.CENTER_VERTICAL; addView(tv); addView(btn) })
        }
        col.addView(Button(this).apply { text = "Pedir todos los permisos"; setOnClickListener { chain = 0; next() } })
        col.addView(Button(this).apply {
            text = "Iniciar panel"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) toast("Falta el permiso de mostrar sobre otras apps")
                else startForegroundService(Intent(this@MainActivity, PanelService::class.java).setAction("OPEN"))
            }
        })
        col.addView(Button(this).apply { text = "Detener panel"; setOnClickListener { stopService(Intent(this@MainActivity, PanelService::class.java)) } })
        setContentView(ScrollView(this).apply { addView(col) })
    }

    override fun onResume() {
        super.onResume()
        list.forEachIndexed { i, p -> rows[i].text = (if (p.ok()) "✅ " else "⬜ ") + p.name }
        if (chain >= 0) next()
    }

    private fun next() {
        while (chain < list.size && list[chain].ok()) chain++
        if (chain >= list.size) { chain = -1; toast("¡Todo listo!") } else { val p = list[chain]; chain++; p.ask() }
    }

    private fun go(i: Intent) {
        try { startActivity(i) } catch (e: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
