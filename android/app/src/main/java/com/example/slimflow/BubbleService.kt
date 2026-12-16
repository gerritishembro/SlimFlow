package com.example.slimflow

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

class BubbleService : Service() {
    companion object {
        const val ACTION_START = "com.example.slimflow.action.START_BUBBLE"
        const val ACTION_STOP = "com.example.slimflow.action.STOP_BUBBLE"
        const val ACTION_REFRESH = "com.example.slimflow.action.REFRESH_BUBBLE"
        private const val CHANNEL_ID = "slimflow_bubble"
        private const val NOTIFICATION_ID = 4201
        private const val HOLD_DELAY_MS = 170L

        @Volatile var isRunning = false
            private set

        fun start(context: Context) {
            val i = Intent(context, BubbleService::class.java).setAction(ACTION_START)
            context.startForegroundService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BubbleService::class.java))
        }

        fun refresh(context: Context) {
            context.startService(Intent(context, BubbleService::class.java).setAction(ACTION_REFRESH))
        }
    }

    private enum class State { IDLE, RECORDING, TYPING }

    private lateinit var wm: WindowManager
    private lateinit var prefs: Prefs
    private var rootView: LinearLayout? = null
    private var bubbleView: ImageView? = null
    private var pillView: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private val main = Handler(Looper.getMainLooper())
    private val recorder = AudioRecorder()
    private var state = State.IDLE
    private var recording = false
    private var dragging = false
    private var pressRunnable: Runnable? = null
    private var noticeRunnable: Runnable? = null
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var touchSlop = 0
    private var bubbleSizePx = 0
    private var density = 1f

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == "bubble_scale" || key == "bubble_x" || key == "bubble_y") {
            applySizeAndPosition()
        }
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        prefs = Prefs(this)
        density = resources.displayMetrics.density
        touchSlop = ViewConfiguration.get(this).scaledTouchSlop
        createChannel()
        prefs.register(prefListener)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH -> {
                if (rootView == null) stopSelf() else applySizeAndPosition()
                return START_NOT_STICKY
            }
            else -> {
                if (!Settings.canDrawOverlays(this) ||
                    checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED
                ) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (!startAsForeground()) {
                    postStartHint()
                    stopSelf()
                    return START_NOT_STICKY
                }
                ensureOverlay()
            }
        }
        return START_NOT_STICKY
    }

    private fun startAsForeground(): Boolean {
        val notification = buildNotification()
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            false
        }
    }

    private fun postStartHint() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) return
            val pm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val open = PendingIntent.getActivity(
                this, 2,
                Intent(this, MainActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                ),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.notification_title))
                .setContentText("Tap here to start the talk bubble")
                .setContentIntent(open)
                .setAutoCancel(true)
                .setColor(getColor(R.color.accent))
                .build()
            pm.notify(NOTIFICATION_ID + 1, n)
        } catch (_: Exception) {
        }
    }

    private fun createChannel() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        )
        channel.description = getString(R.string.notification_channel_desc)
        channel.setShowBadge(false)
        nm.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            ),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, BubbleService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hideAction = Notification.Action.Builder(
            Icon.createWithResource(this, R.drawable.ic_close),
            getString(R.string.notification_stop),
            stop
        ).build()
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setContentIntent(open)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setColor(getColor(R.color.accent))
            .addAction(hideAction)
            .build()
    }

    private fun ensureOverlay() {
        if (rootView != null) {
            applySizeAndPosition()
            return
        }
        val view = LayoutInflater.from(this).inflate(R.layout.overlay_bubble, null) as LinearLayout
        bubbleView = view.findViewById(R.id.bubble)
        pillView = view.findViewById(R.id.bubblePill)
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        )
        lp.gravity = Gravity.TOP or Gravity.START
        params = lp
        bubbleView?.setOnTouchListener { v, e -> onBubbleTouch(v, e) }
        rootView = view
        applySizeAndPosition()
        try {
            wm.addView(view, lp)
        } catch (e: Exception) {
            rootView = null
            stopSelf()
            return
        }
        isRunning = true
        setState(State.IDLE)
    }

    private fun applySizeAndPosition() {
        val view = rootView ?: return
        val lp = params ?: return
        val dm = resources.displayMetrics
        val base = (56 * density).toInt()
        bubbleSizePx = (base * prefs.bubbleScale).toInt().coerceAtLeast((36 * density).toInt())
        bubbleView?.let { b ->
            val pad = (bubbleSizePx * 0.27f).toInt()
            b.layoutParams = b.layoutParams.apply {
                width = bubbleSizePx
                height = bubbleSizePx
            }
            b.setPadding(pad, pad, pad, pad)
        }
        val pillRoom = (36 * density).toInt()
        val maxX = (dm.widthPixels - bubbleSizePx).coerceAtLeast(0)
        val maxY = (dm.heightPixels - bubbleSizePx - pillRoom).coerceAtLeast(0)
        val x = if (prefs.bubbleX < 0) {
            (dm.widthPixels - bubbleSizePx - (14 * density).toInt()).coerceIn(0, maxX)
        } else {
            prefs.bubbleX.coerceIn(0, maxX)
        }
        val y = if (prefs.bubbleY < 0) {
            (dm.heightPixels * 0.62f).toInt().coerceIn(0, maxY)
        } else {
            prefs.bubbleY.coerceIn(0, maxY)
        }
        lp.x = x
        lp.y = y
        if (view.isAttachedToWindow) {
            try {
                wm.updateViewLayout(view, lp)
            } catch (_: Exception) {
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        density = resources.displayMetrics.density
        applySizeAndPosition()
    }

    private fun onBubbleTouch(v: View, e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (state != State.IDLE) return true
                clearNotice()
                downRawX = e.rawX
                downRawY = e.rawY
                startX = params?.x ?: 0
                startY = params?.y ?: 0
                dragging = false
                v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                pressRunnable = Runnable {
                    if (state == State.IDLE) beginRecording()
                }.also { main.postDelayed(it, HOLD_DELAY_MS) }
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = e.rawX - downRawX
                val dy = e.rawY - downRawY
                if (!dragging && !recording && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                    dragging = true
                    cancelPress()
                }
                if (dragging) {
                    val lp = params ?: return true
                    val dm = resources.displayMetrics
                    lp.x = (startX + dx.toInt()).coerceIn(0, (dm.widthPixels - bubbleSizePx).coerceAtLeast(0))
                    lp.y = (startY + dy.toInt()).coerceIn(0, (dm.heightPixels - bubbleSizePx).coerceAtLeast(0))
                    rootView?.let {
                        try { wm.updateViewLayout(it, lp) } catch (_: Exception) {}
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                cancelPress()
                if (dragging) {
                    dragging = false
                    params?.let {
                        prefs.bubbleX = it.x
                        prefs.bubbleY = it.y
                    }
                } else if (recording) {
                    if (e.actionMasked == MotionEvent.ACTION_CANCEL) {
                        cancelRecording()
                    } else {
                        endRecordingAndTranscribe()
                    }
                } else if (e.actionMasked == MotionEvent.ACTION_UP && AppModes.controller.mode.isActive) {
                    cancelActiveMode()
                }
                return true
            }
        }
        return false
    }

    private fun cancelActiveMode() {
        AppModes.controller.reset()
        setState(State.IDLE)
        showNotice("Mode cancelled")
    }

    private fun cancelPress() {
        pressRunnable?.let { main.removeCallbacks(it) }
        pressRunnable = null
    }

    private fun beginRecording() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            showNotice("Allow microphone in SlimFlow")
            return
        }
        if (recorder.start()) {
            recording = true
            setState(State.RECORDING)
        } else {
            showNotice(recorder.lastError ?: "Microphone not available")
        }
    }

    private fun cancelRecording() {
        recording = false
        recorder.cancel()
        setState(State.IDLE)
    }

    private fun endRecordingAndTranscribe() {
        val rec = recorder.stop()
        recording = false
        if (rec == null) {
            showNotice("No audio captured")
            return
        }
        setState(State.TYPING)
        DictationEngine.process(this, rec) { result -> handleResult(result) }
    }

    private fun handleResult(result: DictationResult) {
        when (result) {
            DictationResult.Silent -> showNotice("Silence. Nothing typed")
            DictationResult.Filtered -> showNotice("Silence phrase. Nothing typed")
            is DictationResult.Error -> {
                setState(State.IDLE)
                showNotice(result.message)
            }
            is DictationResult.Mode -> {
                setState(State.IDLE)
                val notice = result.notice
                if (notice != null) showNotice(notice)
            }
            is DictationResult.Text -> {
                val svc = SlimAccessibilityService.instance
                if (svc == null || !SlimAccessibilityService.isEnabled(this)) {
                    copyToClipboard(result.text)
                    setState(State.IDLE)
                    showNotice("Turn on input access. Copied")
                    return
                }
                when (svc.injectText(result.text)) {
                    is SlimAccessibilityService.InjectResult.Ok -> setState(State.IDLE)
                    is SlimAccessibilityService.InjectResult.PasswordField -> {
                        setState(State.IDLE)
                        showNotice("Password field. Not typed")
                    }
                    is SlimAccessibilityService.InjectResult.NoField -> {
                        copyToClipboard(result.text)
                        setState(State.IDLE)
                        showNotice("No text field. Copied")
                    }
                    is SlimAccessibilityService.InjectResult.Failed -> {
                        copyToClipboard(result.text)
                        setState(State.IDLE)
                        showNotice("Could not type. Copied")
                    }
                }
            }
        }
    }

    private fun copyToClipboard(text: String) {
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("SlimFlow", text))
        } catch (_: Exception) {
        }
    }

    private fun setState(s: State) {
        state = s
        clearNotice()
        val bubble = bubbleView ?: return
        val pill = pillView ?: return
        val modeLabel = AppModes.controller.mode.label
        when (s) {
            State.IDLE -> {
                if (modeLabel != null) {
                    pill.text = modeLabel
                    pill.visibility = View.VISIBLE
                } else {
                    pill.visibility = View.GONE
                }
                bubble.setBackgroundResource(R.drawable.bg_bubble_idle)
                bubble.setImageResource(R.drawable.ic_wave)
                bubble.imageTintList = ColorStateList.valueOf(getColor(R.color.text_primary))
            }
            State.RECORDING -> {
                pill.text = if (modeLabel != null) "Listening… · $modeLabel" else "Listening…"
                pill.visibility = View.VISIBLE
                bubble.setBackgroundResource(R.drawable.bg_bubble_rec)
                bubble.setImageResource(R.drawable.ic_mic)
                bubble.imageTintList = ColorStateList.valueOf(Color.WHITE)
            }
            State.TYPING -> {
                pill.text = if (modeLabel != null) "Typing… · $modeLabel" else "Typing…"
                pill.visibility = View.VISIBLE
                bubble.setBackgroundResource(R.drawable.bg_bubble_type)
                bubble.setImageResource(R.drawable.ic_dots)
                bubble.imageTintList = ColorStateList.valueOf(getColor(R.color.accent))
            }
        }
    }

    private fun showNotice(message: String) {
        val bubble = bubbleView ?: return
        val pill = pillView ?: return
        state = State.IDLE
        clearNotice()
        pill.text = message
        pill.visibility = View.VISIBLE
        bubble.setBackgroundResource(R.drawable.bg_bubble_idle)
        bubble.setImageResource(R.drawable.ic_wave)
        bubble.imageTintList = ColorStateList.valueOf(getColor(R.color.text_primary))
        noticeRunnable = Runnable { hideNotice() }.also { main.postDelayed(it, 2200) }
    }

    private fun clearNotice() {
        noticeRunnable?.let { main.removeCallbacks(it) }
        noticeRunnable = null
    }

    private fun hideNotice() {
        clearNotice()
        if (AppModes.controller.mode.isActive) {
            setState(State.IDLE)
        } else {
            state = State.IDLE
            pillView?.visibility = View.GONE
        }
    }

    override fun onDestroy() {
        clearNotice()
        cancelPress()
        recorder.cancel()
        prefs.unregister(prefListener)
        rootView?.let {
            try { wm.removeView(it) } catch (_: Exception) {}
        }
        AppModes.controller.reset()
        rootView = null
        bubbleView = null
        pillView = null
        params = null
        isRunning = false
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
