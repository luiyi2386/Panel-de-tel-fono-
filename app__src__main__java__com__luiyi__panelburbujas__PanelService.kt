package com.luiyi.panelburbujas

import android.accessibilityservice.AccessibilityService
import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.*
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.view.*
import android.widget.*

class PanelService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var am: AudioManager
    private lateinit var nm: NotificationManager
    private lateinit var cm: CameraManager
    private var handle: View? = null
    private var panel: View? = null
    private val btn = HashMap<String, ImageView>()
    private var camId: String? = null
    private var torch = false
    private val ui = Handler(Looper.getMainLooper())

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        am = getSystemService(AUDIO_SERVICE) as AudioManager
        nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        cm = getSystemService(CAMERA_SERVICE) as CameraManager
        camId = try {
            cm.cameraIdList.firstOrNull { cm.getCameraCharacteristics(it).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true }
        } catch (e: Exception) { null }
        cm.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(id: String, enabled: Boolean) {
                if (id == camId) { torch = enabled; btn["torch"]?.let { on(it, enabled) } }
            }
        }, ui)
        startFg()
        try { addHandle() } catch (e: Exception) { stopSelf() }
    }

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        if (i?.action == "OPEN") showPanel()
        return START_STICKY
    }

    override fun onDestroy() {
        hidePanel()
        handle?.let { try { wm.removeView(it) } catch (e: Exception) {} }
        super.onDestroy()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun startFg() {
        nm.createNotificationChannel(NotificationChannel("panel", "Panel de burbujas", NotificationManager.IMPORTANCE_MIN))
        val pi = PendingIntent.getService(this, 0, Intent(this, PanelService::class.java).setAction("OPEN"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(this, "panel").setSmallIcon(android.R.drawable.ic_menu_manage)
            .setContentTitle("Panel de burbujas").setContentText("Toca para abrir el panel")
            .setContentIntent(pi).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(1, n)
    }

    private fun addHandle() {
        val v = View(this).apply {
            background = GradientDrawable().apply { cornerRadius = dp(8).toFloat(); setColor(0x88FFFFFF.toInt()); setStroke(dp(1), 0xAA000000.toInt()) }
            setOnClickListener { showPanel() }
        }
        val lp = WindowManager.LayoutParams(dp(14), dp(110), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT)
            .apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        wm.addView(v, lp); handle = v
    }

    private fun hidePanel() { panel?.let { try { wm.removeView(it) } catch (e: Exception) {} }; panel = null; btn.clear() }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun open(i: Intent) {
        hidePanel()
        try { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast("No disponible en este teléfono") }
    }

    private fun needPerm(s: String) {
        hidePanel(); toast("Falta permiso: $s")
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun on(v: ImageView, s: Boolean) {
        if (s) { v.clearColorFilter(); v.alpha = 1f }
        else { v.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.55f) }); v.alpha = 0.85f }
    }

    private fun media(idx: Int) {
        val code = intArrayOf(KeyEvent.KEYCODE_MEDIA_PREVIOUS, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT)[idx]
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    private fun refresh() {
        btn["rot"]?.let { on(it, Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1) }
        btn["bell"]?.let { on(it, am.ringerMode != AudioManager.RINGER_MODE_NORMAL) }
        btn["dn"]?.let { on(it, nm.currentInterruptionFilter in 2..4) }
        btn["torch"]?.let { on(it, torch) }
        btn["mic"]?.let { on(it, am.isMicrophoneMute) }
    }

    private fun act(k: String, v: ImageView) {
        when (k) {
            "plane" -> open(Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
            "data" -> open(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY))
            "wifi" -> open(Intent(Settings.Panel.ACTION_WIFI))
            "bt" -> open(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            "rot" -> if (!Settings.System.canWrite(this)) needPerm("Modificar ajustes del sistema") else {
                val n = if (Settings.System.getInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, 1) == 1) 0 else 1
                Settings.System.putInt(contentResolver, Settings.System.ACCELEROMETER_ROTATION, n); on(v, n == 1)
            }
            "bell" -> try {
                if (am.ringerMode == AudioManager.RINGER_MODE_NORMAL) {
                    am.ringerMode = if (nm.isNotificationPolicyAccessGranted) AudioManager.RINGER_MODE_SILENT else AudioManager.RINGER_MODE_VIBRATE
                    on(v, true)
                } else { am.ringerMode = AudioManager.RINGER_MODE_NORMAL; on(v, false) }
            } catch (e: SecurityException) { needPerm("No molestar") }
            "dn" -> if (!nm.isNotificationPolicyAccessGranted) needPerm("No molestar") else {
                val isOn = nm.currentInterruptionFilter in 2..4
                nm.setInterruptionFilter(if (isOn) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_NONE)
                on(v, !isOn)
            }
            "torch" -> try { camId?.let { cm.setTorchMode(it, !torch) } ?: toast("Este teléfono no tiene flash") } catch (e: Exception) { toast("No se pudo usar la linterna") }
            "timer" -> open(Intent(AlarmClock.ACTION_SHOW_TIMERS))
            "calc" -> open(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALCULATOR))
            "cam" -> open(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
            "voice" -> open(Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION))
            "rec" -> {
                val i = listOf("com.oplus.screenrecorder", "com.coloros.screenrecorder").firstNotNullOfOrNull { packageManager.getLaunchIntentForPackage(it) }
                if (i != null) open(i) else toast("Usa el grabador de pantalla de los ajustes rápidos")
            }
            "bat" -> open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
            "shot" -> {
                hidePanel()
                ui.postDelayed({
                    val a = PanelAccessibility.inst
                    if (a != null) a.performGlobalAction(AccessibilityService.GLOBAL_ACTION_TAKE_SCREENSHOT) else needPerm("Accesibilidad")
                }, 450)
            }
            "gear" -> open(Intent(Settings.ACTION_SETTINGS))
            "mic" -> { am.isMicrophoneMute = !am.isMicrophoneMute; on(v, am.isMicrophoneMute) }
        }
    }

    private fun showPanel() {
        if (panel != null) return
        val m = dp(16); val g = dp(12); val top = dp(56)
        val cell = (resources.displayMetrics.widthPixels - 2 * m - 3 * g) / 4
        val root = FrameLayout(this).apply { setBackgroundColor(0xB8000000.toInt()); setOnClickListener { hidePanel() } }
        val content = FrameLayout(this).apply { setOnClickListener { hidePanel() } }

        fun putXY(v: View, x: Int, y: Int, w: Int, h: Int) {
            content.addView(v, FrameLayout.LayoutParams(w, h).apply { leftMargin = x; topMargin = y })
        }
        fun put(v: View, r: Int, c: Int, rs: Int = 1, cs: Int = 1) =
            putXY(v, m + c * (cell + g), top + r * (cell + g), cs * cell + (cs - 1) * g, rs * cell + (rs - 1) * g)
        fun img(n: String) = ImageView(this).apply {
            setImageResource(resources.getIdentifier("s_$n", "drawable", packageName)); scaleType = ImageView.ScaleType.FIT_XY
        }
        fun tb(k: String): ImageView {
            val v = img(k); btn[k] = v
            v.setOnClickListener {
                it.animate().scaleX(0.9f).scaleY(0.9f).setDuration(80).withEndAction { it.animate().scaleX(1f).scaleY(1f).setDuration(80) }
                act(k, v)
            }
            return v
        }

        // Cuadro de 4 botones
        val S = 2 * cell + g
        put(View(this).apply {
            background = GradientDrawable().apply { cornerRadius = dp(34).toFloat(); setColor(0x40FFFFFF); setStroke(dp(2), 0x99FFFFFF.toInt()) }
        }, 0, 0, 2, 2)
        val pad = (S * 0.09f).toInt(); val gq = (S * 0.06f).toInt(); val bs = (S - 2 * pad - gq) / 2
        listOf("plane", "data", "wifi", "bt").forEachIndexed { i, k ->
            putXY(tb(k), m + pad + (i % 2) * (bs + gq), top + pad + (i / 2) * (bs + gq), bs, bs)
        }

        // Música
        put(img("mus").apply {
            setOnTouchListener { v, e ->
                if (e.action == MotionEvent.ACTION_UP && e.y > v.height * 0.78f && e.x > v.width * 0.5f)
                    media(((e.x - v.width * 0.5f) / (v.width * 0.5f) * 3).toInt().coerceIn(0, 2))
                true
            }
        }, 0, 2, 2, 2)

        put(tb("rot"), 2, 0); put(tb("bell"), 2, 1)

        val bw = cell; val bh = 2 * cell + g

        // Brillo
        val navy = img("navy"); val cream = img("cream")
        val brF = FrameLayout(this).apply { addView(navy, FrameLayout.LayoutParams(-1, -1)); addView(cream, FrameLayout.LayoutParams(-1, -1)) }
        fun setBr(f: Float) { cream.clipBounds = Rect(0, ((1 - f) * bh).toInt(), bw, bh) }
        setBr(Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128) / 255f)
        brF.setOnTouchListener { v, e ->
            v.parent.requestDisallowInterceptTouchEvent(true)
            val f = (1 - e.y / bh).coerceIn(0f, 1f)
            if (Settings.System.canWrite(this)) {
                setBr(f)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, (f * 255).toInt().coerceAtLeast(1))
            } else if (e.action == MotionEvent.ACTION_DOWN) needPerm("Modificar ajustes del sistema")
            true
        }
        put(brF, 2, 2, 2, 1)

        // Volumen
        val fill = View(this).apply { setBackgroundColor(0x55FFFFFF); pivotY = bh.toFloat() }
        fun setVo(f: Float) { fill.scaleY = f }
        val maxV = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        setVo(am.getStreamVolume(AudioManager.STREAM_MUSIC) / maxV.toFloat())
        val voF = FrameLayout(this).apply { addView(img("vo"), FrameLayout.LayoutParams(-1, -1)); addView(fill, FrameLayout.LayoutParams(-1, -1)) }
        voF.setOnTouchListener { v, e ->
            v.parent.requestDisallowInterceptTouchEvent(true)
            val f = (1 - e.y / bh).coerceIn(0f, 1f)
            setVo(f); am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(f * maxV), 0)
            true
        }
        put(voF, 2, 3, 2, 1)

        put(tb("dn"), 3, 0, 1, 2)
        listOf("torch", "timer", "calc", "cam").forEachIndexed { i, k -> put(tb(k), 4, i) }
        listOf("voice", "rec", "bat", "shot").forEachIndexed { i, k -> put(tb(k), 5, i) }
        put(tb("gear"), 6, 0); put(tb("mic"), 6, 1)

        refresh()
        val sv = ScrollView(this)
        sv.addView(content, FrameLayout.LayoutParams(-1, top + 7 * cell + 6 * g + dp(40)))
        root.addView(sv, FrameLayout.LayoutParams(-1, -1))
        val lp = WindowManager.LayoutParams(-1, -1, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        try { wm.addView(root, lp); panel = root } catch (e: Exception) { toast("Falta el permiso de mostrar sobre otras apps") }
    }
}
