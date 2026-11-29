package com.mori.downloader.service

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import com.mori.downloader.MainActivity
import com.mori.downloader.MoriApplication
import com.mori.downloader.data.model.DownloadStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingIslandOverlayService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var wm: WindowManager? = null
    private var pillView: LinearLayout? = null
    private var titleView: TextView? = null
    private var statusView: TextView? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        attachOverlayPill()
        observeState()
    }

    private fun attachOverlayPill() {
        val density = resources.displayMetrics.density
        val padH = (16 * density).toInt()
        val padV = (9 * density).toInt()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(padH, padV, padH, padV)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EE161218"))
                cornerRadius = 28 * density
                setStroke((1.5f * density).toInt(), Color.parseColor("#E11D48"))
            }
        }
        val tvTitle = TextView(this).apply {
            text = "Alisa"
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(0, 0, (10 * density).toInt(), 0)
        }
        val tvStatus = TextView(this).apply {
            text = "Siaga"
            setTextColor(Color.parseColor("#FDA4AF"))
            textSize = 12f
        }
        root.addView(tvTitle)
        root.addView(tvStatus)
        titleView = tvTitle
        statusView = tvStatus
        pillView = root

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (42 * density).toInt()
        }

        var startX = 0
        var startY = 0
        var downRawX = 0f
        var downRawY = 0f
        root.setOnTouchListener { _, ev ->
            when (ev.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = params.x
                    startY = params.y
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    params.x = startX + (ev.rawX - downRawX).toInt()
                    params.y = startY + (ev.rawY - downRawY).toInt()
                    runCatching { wm?.updateViewLayout(root, params) }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (abs(ev.rawX - downRawX) < 10 && abs(ev.rawY - downRawY) < 10) {
                        val open = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        startActivity(open)
                    }
                    true
                }
                else -> false
            }
        }
        wm?.addView(root, params)
    }

    private fun observeState() {
        val container = (application as MoriApplication).container
        scope.launch {
            combine(
                container.downloadManager.tasks,
                container.playerController.uiState,
            ) { tasks, playState -> tasks to playState }.collect { (tasks, playState) ->
                val active = tasks.firstOrNull {
                    it.status == DownloadStatus.DOWNLOADING ||
                        it.status == DownloadStatus.RESOLVING ||
                        it.status == DownloadStatus.QUEUED
                }
                if (active != null) {
                    val pct = (active.progress * 100).toInt().coerceIn(0, 100)
                    titleView?.text = active.platform
                    statusView?.text = if (active.status == DownloadStatus.DOWNLOADING) "$pct% • Mengunduh" else "Menyiapkan…"
                } else if (playState.hasMedia && playState.isPlaying) {
                    titleView?.text = "♪ ${playState.currentTitle.take(18)}"
                    statusView?.text = "Memutar"
                } else {
                    titleView?.text = "Alisa Island"
                    statusView?.text = "Siap"
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        scope.cancel()
        pillView?.let { runCatching { wm?.removeView(it) } }
        pillView = null
        super.onDestroy()
    }
}
