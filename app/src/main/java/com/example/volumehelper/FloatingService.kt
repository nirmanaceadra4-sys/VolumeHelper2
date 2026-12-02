package com.example.volumehelper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import kotlin.math.abs

class FloatingService : Service() {

    companion object {
        const val ACTION_STOP = "com.example.volumehelper.ACTION_STOP"
        private const val CHANNEL_ID = "volume_helper_channel"
        private const val NOTIFICATION_ID = 1
        private const val IDLE_ALPHA = 0.4f   // hidden wage pennanna (0.2 - 0.6 athara wenas karanna puluwan)
        private const val PRESSED_ALPHA = 0.9f
    }

    private lateinit var windowManager: WindowManager
    private lateinit var audioManager: AudioManager
    private var button: ImageView? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        startAsForeground()
        if (button == null) createButton()
        return START_NOT_STICKY
    }

    private fun startAsForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Volume Helper", NotificationManager.IMPORTANCE_LOW)
        )

        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, FloatingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle("Volume Helper")
            .setContentText("Floating volume button eka on")
            .setOngoing(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Stop", stopIntent)
            .build()

        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createButton() {
        val density = resources.displayMetrics.density
        val size = (40 * density).toInt()
        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop

        val circle = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.parseColor("#99000000"))
        }

        val view = ImageView(this).apply {
            background = circle
            setImageResource(android.R.drawable.ic_lock_silent_mode_off)
            setColorFilter(Color.WHITE)
            val pad = (8 * density).toInt()
            setPadding(pad, pad, pad, pad)
            alpha = IDLE_ALPHA
        }

        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = resources.displayMetrics.widthPixels - size   // right edge ekata
            y = (150 * density).toInt()
        }

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var downTime = 0L
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    downTime = System.currentTimeMillis()
                    moved = false
                    view.alpha = PRESSED_ALPHA
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop) moved = true
                    if (moved) {
                        params.x = startX + dx
                        params.y = startY + dy
                        windowManager.updateViewLayout(view, params)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    view.alpha = IDLE_ALPHA
                    if (!moved) {
                        if (System.currentTimeMillis() - downTime > 800) {
                            stopSelf()          // long press = button eka ain wenawa
                        } else {
                            showVolumePanel()   // tap = phone eke volume panel eka
                        }
                    }
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    view.alpha = IDLE_ALPHA
                    true
                }
                else -> false
            }
        }

        windowManager.addView(view, params)
        button = view
    }

    private fun showVolumePanel() {
        audioManager.adjustSuggestedStreamVolume(
            AudioManager.ADJUST_SAME,   // volume wenas karanne na, panel eka witharai pennanne
            AudioManager.USE_DEFAULT_STREAM_TYPE,
            AudioManager.FLAG_SHOW_UI
        )
    }

    override fun onDestroy() {
        try {
            button?.let { windowManager.removeView(it) }
        } catch (e: Exception) {
            // already removed
        }
        button = null
        super.onDestroy()
    }
}
