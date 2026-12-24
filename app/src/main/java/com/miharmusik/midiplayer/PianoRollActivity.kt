package com.miharmusik.midiplayer

import android.app.Activity
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.widget.Toast
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView

class PianoRollActivity : Activity() {
    private var isPlaying = false
    private val handler = Handler(Looper.getMainLooper())
    private var rollViewRef: WaterfallKeyboardView? = null
    private var mediaPlayer: MediaPlayer? = null
    private var selectedMidiUri: Uri? = null
    private var bpm = 142
    private var volume = 85
    private var transpose = 2
    private var titleView: TextView? = null
    private var statusBadgeTv: TextView? = null
    private val REQ_PICK_MIDI = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#0B1829"), Color.parseColor("#060E18"))
            )
            setPadding(dp(10), dp(18), dp(10), dp(10))
        }

        // Header
        root.addView(TextView(this).apply {
            text = "MIHAR MIDI PLAYER"
            setTextColor(Color.WHITE)
            textSize = 18f
            setTypeface(typeface, Typeface.BOLD)
        })

        // Status Engine
        val statusRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(6), 0, dp(6))
        }
        statusRow.addView(TextView(this).apply {
            text = "● ENGINE: ACTIVE (SF2: FluidSynth)"
            setTextColor(Color.parseColor("#34D399"))
            textSize = 11f
            setBackgroundColor(Color.parseColor("#10293A"))
            setPadding(dp(10), dp(4), dp(10), dp(4))
        })
        statusRow.addView(TextView(this).apply {
            text = "   Buffetime  11 ny"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11f
        })
        root.addView(statusRow)

        // Track Info & Chips
        root.addView(TextView(this).apply {
            text = "CATATAN DUSTA - Gm kmp.mid"
            titleView = this
            setTextColor(Color.WHITE)
            textSize = 15f
            setTypeface(typeface, Typeface.BOLD)
        })

        val metaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(6))
        }
        metaRow.addView(chip("Ch: 16 | Poly: 64 | Tick: 480").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(6)
            }
        })
        metaRow.addView(chip("Tempo: 123 BPM"))
        root.addView(metaRow)

        // Progress Bar
        val timeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        timeRow.addView(TextView(this).apply {
            text = "02:14 / 04:35"
            setTextColor(Color.WHITE)
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        timeRow.addView(TextView(this).apply {
            text = "Remaining: 04:35"
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11f
        })
        root.addView(timeRow)

        root.addView(SeekBar(this).apply {
            max = 275
            progress = 134
            setPadding(0, dp(2), 0, dp(6))
        })

        // Waterfall + Keyboard Canvas
        val waterfallView = WaterfallKeyboardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        rollViewRef = waterfallView
        root.addView(waterfallView)

        // Tool Buttons Row
        val toolRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(6))
        }
        fun toolBtn(label: String, onClick: (Button) -> Unit) = Button(this).apply {
            text = label
            textSize = 10f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#13263B"))
            setOnClickListener { onClick(this) }
        }
        toolRow.addView(toolBtn("+ SF2") {
            startActivity(Intent(this, SoundfontSettingsActivity::class.java))
        }, lpWeight())
        toolRow.addView(toolBtn("MIDI") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(intent, REQ_PICK_MIDI)
        }, lpWeight())
        toolRow.addView(toolBtn("A-B") {}, lpWeight())
        val transBtn = toolBtn("T: +$transpose") { btn ->
            transpose = if (transpose >= 12) -12 else transpose + 1
            btn.text = "T: ${if (transpose >= 0) "+$transpose" else "$transpose"}"
        }
        toolRow.addView(transBtn, lpWeight())
        toolRow.addView(toolBtn("MIXER") {
            openingMixer = true
            startActivity(Intent(this, TrackMixerActivity::class.java))
        }, lpWeight())
        toolRow.addView(toolBtn("SET") {
            startActivity(Intent(this, SoundfontSettingsActivity::class.java))
        }, lpWeight())
        root.addView(toolRow)

        // Transport Row
        val transportRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(2), 0, dp(6))
        }
        val playBtn = Button(this).apply {
            text = "▶ / ❚❚"
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#0EA5E9"))
            setOnClickListener {
                isPlaying = !isPlaying
                text = if (isPlaying) "❚❚" else "▶ / ❚❚"
                if (isPlaying) {
                    startMidiPlayback()
                    startAnimationLoop()
                } else {
                    pauseMidiPlayback()
                    stopAnimationLoop()
                }
            }
        }
        transportRow.addView(Button(this).apply { text = "■"; setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#172A40")) }, lpWeight())
        transportRow.addView(Button(this).apply { text = "⏮"; setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#172A40")) }, lpWeight())
        transportRow.addView(playBtn, LinearLayout.LayoutParams(0, dp(44), 1.6f).apply { leftMargin = dp(4); rightMargin = dp(4) })
        transportRow.addView(Button(this).apply { text = "⏭"; setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#172A40")) }, lpWeight())
        transportRow.addView(Button(this).apply { text = "🔁"; setTextColor(Color.WHITE); setBackgroundColor(Color.parseColor("#172A40")) }, lpWeight())
        root.addView(transportRow)

        // Bottom Bar
        val bottomRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val bpmTv = TextView(this).apply {
            text = "BPM: $bpm"
            setTextColor(Color.WHITE)
            textSize = 12f
            setTypeface(typeface, Typeface.BOLD)
        }
        bottomRow.addView(bpmTv)
        bottomRow.addView(Button(this).apply {
            text = "-"
            setOnClickListener { bpm = (bpm - 1).coerceAtLeast(40); bpmTv.text = "BPM: $bpm" }
        })
        bottomRow.addView(Button(this).apply {
            text = "+"
            setOnClickListener { bpm = (bpm + 1).coerceAtMost(240); bpmTv.text = "BPM: $bpm" }
        })
        bottomRow.addView(TextView(this).apply {
            text = "  VOL: $volume%"
            setTextColor(Color.parseColor("#E2E8F0"))
            textSize = 12f
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        bottomRow.addView(Button(this).apply {
            text = "EXPORT MP3"
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#1B314A"))
        })
        if (this.rollView == null) {
            val view = com.miharmusik.midiplayer.ui.PianoRollCanvasView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(220)
                )
            }
            root.addView(view)
            this.rollView = view
        }
        root.addView(bottomRow)

        setContentView(root)
    }

    private fun chip(label: String) = TextView(this).apply {
        text = label
        setTextColor(Color.parseColor("#CBD5E1"))
        textSize = 11f
        setBackgroundColor(Color.parseColor("#132437"))
        setPadding(dp(8), dp(4), dp(8), dp(4))
    }

    private fun lpWeight() = LinearLayout.LayoutParams(0, dp(42), 1f).apply {
        rightMargin = dp(3)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()


    private val animTick = object : Runnable {
        override fun run() {
            if (!isPlaying) return
            val speed = (bpm / 120f).coerceIn(0.4f, 2.5f) * 10f
            rollViewRef?.advance(speed)
            handler.postDelayed(this, 24L)
        }
    }

    private fun startAnimationLoop() {
        handler.removeCallbacks(animTick)
        handler.post(animTick)
    }

    private fun stopAnimationLoop() {
        handler.removeCallbacks(animTick)
    }


    private fun prepareMidiPlayer(uri: Uri) {
        releaseMidiPlayer()
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(applicationContext, uri)
                setVolume(volume / 100f, volume / 100f)
                prepare()
                setOnCompletionListener {
                    this@PianoRollActivity.isPlaying = false
                    stopAnimationLoop()
                }
            }
            mediaPlayer = mp
        } catch (e: Exception) {
            mediaPlayer = null
            Toast.makeText(this, "Gagal memuat audio MIDI: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    
    private var nativeEngineReady = false
    private var openingMixer = false
    private var loadedMidiPath: String? = null
    private var loadedMidiKey: String? = null
    private var loadedSf2Key: String? = null

    private fun copyUriToCacheFile(uri: android.net.Uri, fileName: String): String? {
        return try {
            val dir = java.io.File(cacheDir, "midi_engine").apply { mkdirs() }
            val outFile = java.io.File(dir, fileName)
            contentResolver.openInputStream(uri)?.use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return null
            if (outFile.length() > 0L) outFile.absolutePath else null
        } catch (_: Exception) {
            null
        }
    }

    private fun resolveSf2PathsFromPrefs(): Pair<String?, String?> {
        val prefs = getSharedPreferences("mihar_sf2_prefs", android.content.Context.MODE_PRIVATE)
        val p1 = prefs.getString("sf2_slot1_path", null)?.takeIf { java.io.File(it).exists() }
            ?: prefs.getString("sf2_slot1_uri", null)?.let {
                copyUriToCacheFile(android.net.Uri.parse(it), "slot1.sf2")
            }
        val p2 = prefs.getString("sf2_slot2_path", null)?.takeIf { java.io.File(it).exists() }
            ?: prefs.getString("sf2_slot2_uri", null)?.let {
                copyUriToCacheFile(android.net.Uri.parse(it), "slot2.sf2")
            }
        return p1 to p2
    }

    private fun buildMidiKey(uri: android.net.Uri): String {
        val size = try {
            contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        } catch (_: Exception) {
            -1L
        }
        return "${uri}|$size"
    }

    private fun ensureNativeEngineReady(midiUri: android.net.Uri): Boolean {
        return try {
            val midiKey = buildMidiKey(midiUri)
            val cacheName = "track_${Integer.toHexString(midiKey.hashCode())}.mid"
            val midiPath = copyUriToCacheFile(midiUri, cacheName) ?: return false
            loadRollForMidiFile(midiKey, midiPath)
            if (!nativeEngineReady) {
                nativeEngineReady = com.miharmusik.midiplayer.audio.MidiNativeEngine.nativeInit()
            }
            if (!nativeEngineReady) return false

            val (slot1Path, slot2Path) = resolveSf2PathsFromPrefs()
            val primarySf2 = slot1Path ?: slot2Path
            val sf2Key = "${slot1Path.orEmpty()}|${slot2Path.orEmpty()}"
            if (primarySf2 != null && sf2Key != loadedSf2Key) {
                val ok = com.miharmusik.midiplayer.audio.MidiNativeEngine.nativeLoadSoundFont(primarySf2)
                if (!ok) return false
                loadedSf2Key = sf2Key
            }

            if (midiKey != loadedMidiKey || midiPath != loadedMidiPath) {
                try {
                    com.miharmusik.midiplayer.audio.MidiNativeEngine.nativeStop()
                stopRollTicker(true)
                } catch (_: Throwable) {
                }
                val ok = com.miharmusik.midiplayer.audio.MidiNativeEngine.nativeLoadMidi(midiPath)
                if (!ok) return false
                loadedMidiKey = midiKey
                loadedMidiPath = midiPath
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    private var rollView: com.miharmusik.midiplayer.ui.PianoRollCanvasView? = null
    private var rollLoadedKey: String? = null
    private var rollDurationMs: Long = 0L
    private var rollPositionMs: Long = 0L
    private var rollLastTickMs: Long = 0L
    private var rollPlaying: Boolean = false
    private val rollHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val rollTicker = object : Runnable {
        override fun run() {
            if (!rollPlaying) return
            val now = android.os.SystemClock.uptimeMillis()
            val delta = (now - rollLastTickMs).coerceAtLeast(0L)
            rollLastTickMs = now
            rollPositionMs += delta
            if (rollDurationMs > 0L && rollPositionMs >= rollDurationMs) {
                rollPositionMs = rollDurationMs
                rollPlaying = false
                rollView?.setPlaybackPositionMs(rollPositionMs)
                return
            }
            rollView?.setPlaybackPositionMs(rollPositionMs)
            rollHandler.postDelayed(this, 33L)
        }
    }

    private fun loadRollForMidiFile(key: String, pathStr: String) {
        if (rollLoadedKey == key) return
        val file = java.io.File(pathStr)
        val parsed = com.miharmusik.midiplayer.ui.MidiRollParser.parse(file, bpm)
        rollLoadedKey = key
        rollDurationMs = parsed.durationMs
        rollPositionMs = 0L
        rollView?.setRollData(parsed.notes, parsed.durationMs)
        rollView?.setPlaybackPositionMs(0L)
    }

    private fun startRollTicker() {
        rollPlaying = true
        rollLastTickMs = android.os.SystemClock.uptimeMillis()
        rollHandler.removeCallbacks(rollTicker)
        rollHandler.post(rollTicker)
    }

    private fun stopRollTicker(resetPos: Boolean = false) {
        rollPlaying = false
        rollHandler.removeCallbacks(rollTicker)
        if (resetPos) {
            rollPositionMs = 0L
            rollView?.setPlaybackPositionMs(0L)
        }
    }

    private fun startMidiPlayback() {
        val uri = selectedMidiUri
        if (uri == null) {
            Toast.makeText(this, "Pilih file .mid dulu lewat tombol MIDI", Toast.LENGTH_SHORT).show()
            return
        }
        if (ensureNativeEngineReady(uri)) {
            releaseMediaPlayerOnly()
            try {
                com.miharmusik.midiplayer.audio.MidiNativeEngine.nativePlay()
                return
            } catch (_: Throwable) {
            }
        }
        if (mediaPlayer == null) {
            prepareMidiPlayer(uri)
        }
        val mp = mediaPlayer ?: return
        try {
            mp.setVolume(volume / 100f, volume / 100f)
            if (!mp.isPlaying) mp.start()
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal memutar MIDI: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun pauseMidiPlayback() {
        try {
            if (nativeEngineReady) {
                com.miharmusik.midiplayer.audio.MidiNativeEngine.nativePause()
                stopRollTicker(false)
            }
        } catch (_: Throwable) {
        }
        try {
            mediaPlayer?.let { if (it.isPlaying) it.pause() }
        } catch (_: Exception) {
        }
    }

    private fun releaseMediaPlayerOnly() {
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
    }

    private fun releaseMidiPlayer() {
        try {
            if (nativeEngineReady) {
                com.miharmusik.midiplayer.audio.MidiNativeEngine.nativeStop()
            }
        } catch (_: Throwable) {
        }
        releaseMediaPlayerOnly()
    }

    override fun onResume() {
        super.onResume()
        openingMixer = false
    }

    override fun onDestroy() {
        val wasOpeningMixer = openingMixer
        openingMixer = false
        runCatching {
            if (wasOpeningMixer) {
                releaseMediaPlayerOnly()
            } else {
                releaseMidiPlayer()
            }
        }.onFailure {
            android.util.Log.e("PianoRollActivity", "onDestroy release error", it)
        }
        super.onDestroy()
    }

    override fun onPause() {
        super.onPause()
        isPlaying = false
        stopAnimationLoop()
        pauseMidiPlayback()
    }

    private class WaterfallKeyboardView(context: Context) : View(context) {
        private val bgPaint = Paint().apply { color = Color.parseColor("#0A1624") }
        private val gridPaint = Paint().apply {
            color = Color.parseColor("#1B2E45")
            strokeWidth = 1.5f
        }
        private val notePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val whiteKeyPaint = Paint().apply { color = Color.parseColor("#F1F5F9") }
        private val blackKeyPaint = Paint().apply { color = Color.parseColor("#0F172A") }
        private val goldKeyPaint = Paint().apply { color = Color.parseColor("#F59E0B") }
        private val cyanKeyPaint = Paint().apply { color = Color.parseColor("#38BDF8") }
        private val borderPaint = Paint().apply {
            color = Color.parseColor("#334155")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        private val badgeBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1E293B") }
        private val badgeText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 26f
        }

        private var scrollOffset = 0f

        fun advance(dy: Float) {
            scrollOffset += dy
            invalidate()
        }

        private val notes = listOf(
            Triple(0.18f, 0.14f, Color.parseColor("#38BDF8")),
            Triple(0.24f, 0.42f, Color.parseColor("#34D399")),
            Triple(0.37f, 0.25f, Color.parseColor("#34D399")),
            Triple(0.44f, 0.12f, Color.parseColor("#FBBF24")),
            Triple(0.54f, 0.34f, Color.parseColor("#F472B6")),
            Triple(0.62f, 0.21f, Color.parseColor("#A855F7")),
            Triple(0.78f, 0.28f, Color.parseColor("#FB923C"))
        )

        override fun onDraw(canvas: Canvas) {
            val w = width.toFloat()
            val h = height.toFloat()
            val kbTop = h * 0.68f

            canvas.drawRect(0f, 0f, w, h, bgPaint)
            for (i in 1..7) {
                val x = w * (i / 8f)
                canvas.drawLine(x, 0f, x, kbTop, gridPaint)
            }
            for ((idx, item) in notes.withIndex()) {
                val (nx, ny, col) = item
                notePaint.color = col
                val left = w * nx
                val noteH = kbTop * (0.18f + (idx % 2) * 0.06f)
                val rawTop = kbTop * ny + scrollOffset
                val span = kbTop + noteH
                val top = ((rawTop % span) + span) % span - noteH
                canvas.drawRoundRect(RectF(left, top, left + w * 0.055f, top + kbTop * (0.18f + (idx % 2) * 0.06f)), 10f, 10f, notePaint)
            }

            // Chord badge
            canvas.drawRoundRect(RectF(18f, kbTop - 76f, 340f, kbTop - 18f), 28f, 28f, badgeBg)
            canvas.drawText("Gm7 (G Minor 7)", 40f, kbTop - 38f, badgeText)

            // White keys
            val whiteCount = 14
            val kw = w / whiteCount
            val goldIdx = setOf(2, 5)
            val cyanIdx = setOf(7)
            for (i in 0 until whiteCount) {
                val left = i * kw
                val paint = when (i) {
                    in goldIdx -> goldKeyPaint
                    in cyanIdx -> cyanKeyPaint
                    else -> whiteKeyPaint
                }
                canvas.drawRect(left, kbTop, left + kw, h, paint)
                canvas.drawRect(left, kbTop, left + kw, h, borderPaint)
            }

            // Black keys
            val blackOffsets = listOf(0, 1, 3, 4, 5, 7, 8, 10, 11, 12)
            for (i in blackOffsets) {
                val left = (i + 0.68f) * kw
                canvas.drawRect(left, kbTop, left + kw * 0.58f, kbTop + (h - kbTop) * 0.6f, blackKeyPaint)
            }
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_MIDI && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Exception) {}
            val name = queryDisplayName(uri) ?: (uri.lastPathSegment ?: "MIDI")
            selectedMidiUri = uri
            titleView?.text = name
            prepareMidiPlayer(uri)
            Toast.makeText(this, "MIDI dipilih: $name", Toast.LENGTH_SHORT).show()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun invokeNativeExportToMp3Direct(
            sf2Path: String,
            midiPath: String,
            outMp3Path: String,
            customBpm: Double = 0.0,
            bitrateKbps: Int = 192
        ): Boolean {
            val sf2File = java.io.File(sf2Path)
        val midiFile = java.io.File(midiPath)
        val outFile = java.io.File(outMp3Path)
        if (!sf2File.exists() || !midiFile.exists()) {
            android.util.Log.e(
                "PianoRollExport",
                "Missing input file sf2=${sf2File.exists()} ($sf2Path) midi=${midiFile.exists()} ($midiPath)"
            )
            return false
        }
        outFile.parentFile?.mkdirs()
        return try {
            val ok = com.miharmusik.midiplayer.audio.MidiNativeEngine.nativeExportToMp3(
                sf2Path = sf2Path,
                midiPath = midiPath,
                outMp3Path = outMp3Path,
                customBpm = customBpm,
                bitrateKbps = bitrateKbps
            )
            if (!ok || !outFile.exists() || outFile.length() <= 0L) {
                android.util.Log.e(
                    "PianoRollExport",
                    "nativeExportToMp3 returned ok=$ok, exists=${outFile.exists()}, size=${if (outFile.exists()) outFile.length() else -1L}, out=$outMp3Path"
                )
                false
            } else {
                true
            }
        } catch (e: Throwable) {
            android.util.Log.e("PianoRollExport", "nativeExportToMp3 error", e)
            false
        }
        }
}

