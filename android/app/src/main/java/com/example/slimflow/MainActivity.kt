package com.example.slimflow

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import kotlin.math.roundToInt

class MainActivity : Activity() {
    companion object {
        private const val REQ_PERM = 1001
        private const val SCALE_MIN = 0.8f
        private const val SCALE_RANGE = 0.5f // 0.8x .. 1.3x
    }

    private lateinit var prefs: Prefs
    private val main = Handler(Looper.getMainLooper())

    private lateinit var txtBubbleStatus: TextView
    private lateinit var btnBubble: Button
    private lateinit var txtPermMic: TextView
    private lateinit var txtPermOverlay: TextView
    private lateinit var txtPermAccess: TextView
    private lateinit var etApiKey: EditText
    private lateinit var txtKeyStatus: TextView
    private lateinit var chipNl: Button
    private lateinit var chipEn: Button
    private lateinit var chipAuto: Button
    private lateinit var seekSize: SeekBar
    private lateinit var txtSizeValue: TextView
    private lateinit var switchBoot: Switch
    private lateinit var switchClean: Switch
    private lateinit var etTest: EditText
    private lateinit var btnTestTalk: Button
    private lateinit var btnCancelMode: Button
    private lateinit var txtTestStatus: TextView

    private val testRecorder = AudioRecorder()
    private var testRecording = false
    private var testBusy = false
    private var pendingBubbleStart = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        prefs = Prefs(this)
        bindViews()
        setupBubble()
        setupPermissions()
        setupSettings()
        setupTestBox()
    }

    private fun bindViews() {
        txtBubbleStatus = findViewById(R.id.txtBubbleStatus)
        btnBubble = findViewById(R.id.btnBubble)
        txtPermMic = findViewById(R.id.txtPermMic)
        txtPermOverlay = findViewById(R.id.txtPermOverlay)
        txtPermAccess = findViewById(R.id.txtPermAccess)
        etApiKey = findViewById(R.id.etApiKey)
        txtKeyStatus = findViewById(R.id.txtKeyStatus)
        chipNl = findViewById(R.id.chipNl)
        chipEn = findViewById(R.id.chipEn)
        chipAuto = findViewById(R.id.chipAuto)
        seekSize = findViewById(R.id.seekSize)
        txtSizeValue = findViewById(R.id.txtSizeValue)
        switchBoot = findViewById(R.id.switchBoot)
        switchClean = findViewById(R.id.switchClean)
        etTest = findViewById(R.id.etTest)
        btnTestTalk = findViewById(R.id.btnTestTalk)
        btnCancelMode = findViewById(R.id.btnCancelMode)
        txtTestStatus = findViewById(R.id.txtTestStatus)
    }

    // ---------- Bubble ----------

    private fun setupBubble() {
        btnBubble.setOnClickListener {
            if (BubbleService.isRunning) {
                BubbleService.stop(this)
                main.postDelayed({ refreshBubbleUi() }, 250)
            } else {
                startBubbleFlow()
            }
        }
    }

    private fun startBubbleFlow() {
        if (!hasMic()) {
            pendingBubbleStart = true
            requestMicAndNotif()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            pendingBubbleStart = true
            Toast.makeText(
                this, "Allow \"Display over other apps\" for SlimFlow, then come back", Toast.LENGTH_LONG
            ).show()
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
            return
        }
        pendingBubbleStart = false
        try {
            BubbleService.start(this)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not start the bubble service", Toast.LENGTH_SHORT).show()
        }
        main.postDelayed({ refreshBubbleUi() }, 500)
    }

    private fun refreshBubbleUi() {
        val on = BubbleService.isRunning
        txtBubbleStatus.text = if (on) "On top of other apps" else "Off"
        btnBubble.text = if (on) "Hide floating bubble" else "Show floating bubble"
        btnBubble.setBackgroundResource(if (on) R.drawable.bg_btn_secondary else R.drawable.bg_btn_primary)
        btnBubble.setTextColor(getColor(if (on) R.color.text_primary else R.color.accent_ink))
    }

    // ---------- Permissions ----------

    private fun setupPermissions() {
        findViewById<Button>(R.id.btnPermMic).setOnClickListener {
            if (hasMic()) {
                Toast.makeText(this, "Microphone is already allowed", Toast.LENGTH_SHORT).show()
            } else {
                requestMicAndNotif()
            }
        }
        findViewById<Button>(R.id.btnPermOverlay).setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Overlay is already allowed", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }
        findViewById<Button>(R.id.btnPermAccess).setOnClickListener {
            Toast.makeText(
                this, "SlimFlow is under Installed apps or Downloaded apps", Toast.LENGTH_LONG
            ).show()
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
    }

    private fun hasMic(): Boolean =
        checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun hasNotif(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun requestMicAndNotif() {
        val list = ArrayList<String>()
        if (!hasMic()) list.add(Manifest.permission.RECORD_AUDIO)
        if (!hasNotif() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (list.isNotEmpty()) requestPermissions(list.toTypedArray(), REQ_PERM)
    }

    private fun refreshPermissions() {
        val mic = hasMic()
        txtPermMic.text = if (mic) "Allowed" else "Not allowed"
        txtPermMic.setTextColor(getColor(if (mic) R.color.accent else R.color.warn))

        val overlay = Settings.canDrawOverlays(this)
        txtPermOverlay.text = if (overlay) "Allowed" else "Not allowed"
        txtPermOverlay.setTextColor(getColor(if (overlay) R.color.accent else R.color.warn))

        val access = SlimAccessibilityService.isEnabled(this)
        txtPermAccess.text = if (access) "Allowed" else "Not allowed"
        txtPermAccess.setTextColor(getColor(if (access) R.color.accent else R.color.warn))
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_PERM) {
            refreshPermissions()
            if (pendingBubbleStart && hasMic()) {
                startBubbleFlow()
            }
        }
    }

    // ---------- Settings ----------

    private fun setupSettings() {
        etApiKey.setText(prefs.apiKey)
        findViewById<Button>(R.id.btnSaveKey).setOnClickListener {
            val key = etApiKey.text.toString().trim()
            prefs.apiKey = key
            val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(etApiKey.windowToken, 0)
            etApiKey.clearFocus()
            if (key.isEmpty()) {
                txtKeyStatus.text = "Key is empty. Dictation will not work."
                txtKeyStatus.setTextColor(getColor(R.color.warn))
            } else {
                txtKeyStatus.text = "Saved in private app storage."
                txtKeyStatus.setTextColor(getColor(R.color.accent))
            }
        }

        chipNl.setOnClickListener { setLanguage("nl") }
        chipEn.setOnClickListener { setLanguage("en") }
        chipAuto.setOnClickListener { setLanguage("auto") }
        refreshChips()

        seekSize.progress = ((prefs.bubbleScale - SCALE_MIN) / SCALE_RANGE * 100f)
            .roundToInt().coerceIn(0, 100)
        updateSizeLabel(prefs.bubbleScale)
        seekSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                val scale = SCALE_MIN + progress / 100f * SCALE_RANGE
                updateSizeLabel(scale)
                if (fromUser) prefs.bubbleScale = scale
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        switchBoot.isChecked = prefs.startOnBoot
        switchBoot.setOnCheckedChangeListener { _, checked -> prefs.startOnBoot = checked }

        switchClean.isChecked = prefs.cleanDictation
        switchClean.setOnCheckedChangeListener { _, checked -> prefs.cleanDictation = checked }

        findViewById<Button>(R.id.btnResetPos).setOnClickListener {
            prefs.resetBubblePosition()
            if (BubbleService.isRunning) BubbleService.refresh(this)
            Toast.makeText(this, "Bubble position reset", Toast.LENGTH_SHORT).show()
        }
    }

    private fun setLanguage(code: String) {
        prefs.language = code
        refreshChips()
    }

    private fun refreshChips() {
        val selected = prefs.language
        listOf(
            "nl" to chipNl,
            "en" to chipEn,
            "auto" to chipAuto
        ).forEach { (code, chip) ->
            val on = code == selected
            chip.setBackgroundResource(if (on) R.drawable.bg_chip_on else R.drawable.bg_chip)
            chip.setTextColor(getColor(if (on) R.color.accent_ink else R.color.text_primary))
        }
    }

    private fun updateSizeLabel(scale: Float) {
        txtSizeValue.text = "${(scale * 100).roundToInt()}%"
    }

    // ---------- Test box ----------

    private fun setupTestBox() {
        btnTestTalk.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.isPressed = true
                    startTestRecording()
                    true
                }
                MotionEvent.ACTION_UP -> {
                    v.isPressed = false
                    stopTestRecording()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.isPressed = false
                    cancelTestRecording()
                    true
                }
                else -> false
            }
        }
        btnCancelMode.setOnClickListener {
            AppModes.controller.reset()
            setTestStatus("Mode cleared. Normal dictation.", R.color.text_secondary)
        }
    }

    private fun startTestRecording() {
        if (testBusy) return
        if (!hasMic()) {
            requestMicAndNotif()
            setTestStatus("Allow the microphone first.", R.color.warn)
            return
        }
        if (testRecorder.start()) {
            testRecording = true
            testBusy = true
            setTestStatus("Listening… let go to send", R.color.rec)
        } else {
            setTestStatus(testRecorder.lastError ?: "Microphone not available", R.color.warn)
        }
    }

    private fun cancelTestRecording() {
        if (!testRecording) return
        testRecording = false
        testBusy = false
        testRecorder.cancel()
        setTestStatus("Recording cancelled.", R.color.text_secondary)
    }

    private fun stopTestRecording() {
        if (!testRecording) return
        testRecording = false
        val rec = testRecorder.stop()
        if (rec == null) {
            testBusy = false
            setTestStatus("No audio captured. Try again.", R.color.warn)
            return
        }
        setTestStatus("Typing…", R.color.accent)
        DictationEngine.process(this, rec) { result ->
            testBusy = false
            when (result) {
                DictationResult.Silent -> setTestStatus("Silence. Nothing sent.", R.color.text_secondary)
                DictationResult.Filtered -> setTestStatus("Silence phrase. Nothing typed.", R.color.text_secondary)
                is DictationResult.Error -> setTestStatus(result.message, R.color.warn)
                is DictationResult.Mode -> {
                    val notice = result.notice
                    val modeLabel = result.mode.label
                    when {
                        notice != null && modeLabel != null -> setTestStatus("Mode: $modeLabel ($notice)", R.color.accent)
                        notice != null -> setTestStatus(notice, R.color.text_secondary)
                        modeLabel != null -> setTestStatus("Mode: $modeLabel", R.color.accent)
                        else -> setTestStatus("Normal dictation.", R.color.text_secondary)
                    }
                }
                is DictationResult.Text -> {
                    insertTestText(result.text)
                    val message = when (result.kind) {
                        OutputKind.CLEAN -> "Cleaned and typed."
                        OutputKind.RAW -> "Typed into the test box."
                        OutputKind.LIST -> "List typed."
                        OutputKind.TRANSLATED -> "Translated and typed."
                        OutputKind.REWRITTEN -> "Rewritten and typed."
                    }
                    val active = AppModes.controller.mode.label
                    val suffix = if (active != null) " Mode: $active" else ""
                    setTestStatus(message + suffix, R.color.accent)
                }
            }
        }
    }

    private fun insertTestText(text: String) {
        val cur = etTest.text?.toString() ?: ""
        val start: Int
        val end: Int
        if (etTest.hasFocus()) {
            val s = etTest.selectionStart.coerceAtLeast(0)
            val e2 = etTest.selectionEnd.coerceAtLeast(0)
            start = minOf(s, e2).coerceIn(0, cur.length)
            end = maxOf(s, e2).coerceIn(start, cur.length)
        } else {
            start = cur.length
            end = cur.length
        }
        val newText = cur.substring(0, start) + text + cur.substring(end)
        etTest.setText(newText)
        etTest.setSelection((start + text.length).coerceIn(0, newText.length))
    }

    private fun setTestStatus(text: String, colorRes: Int) {
        txtTestStatus.text = text
        txtTestStatus.setTextColor(getColor(colorRes))
    }

    // ---------- Lifecycle ----------

    override fun onResume() {
        super.onResume()
        refreshPermissions()
        refreshBubbleUi()
        if (pendingBubbleStart && hasMic() && Settings.canDrawOverlays(this)) {
            startBubbleFlow()
        }
        main.postDelayed({ refreshBubbleUi() }, 300)
        val active = AppModes.controller.mode.label
        if (active != null) setTestStatus("Mode: $active", R.color.accent)
    }

    override fun onDestroy() {
        testRecorder.cancel()
        super.onDestroy()
    }
}
