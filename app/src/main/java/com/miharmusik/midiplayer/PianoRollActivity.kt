package com.miharmusik.midiplayer

import android.app.Activity
import android.app.AlertDialog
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
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.miharmusik.midiplayer.audio.MidiNativeEngine
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class PianoRollActivity : Activity() {

    private companion object {
        const val REQ_SF2 = 3001
        const val REQ_MIDI = 3002
    }

    private data class NoteEvent(val startMs: Long, val endMs: Long, val note: Int, val channel: Int)

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private var engineReady = false
    private var isPlaying = false
    private var isExporting = false
    private var bpm = 200.0
    private var posSec = 5
    private var durSec = 325
    private var midiName = "Buat Kawan.MID"
    private var midiPath: String? = null
    private var sf2Path: String? = null
    private var notes: List<NoteEvent> = emptyList()

    private lateinit var rollView: WaterfallView
    private lateinit var keyboardView: KeyboardView
    private lateinit var bpmTv: TextView
    private lateinit var timeTv: TextView
    private lateinit var titleTv: TextView
    private lateinit var progressBar: ProgressBar
    private lateinit var playStopBtn: Button

    private val pollRunnable = object : Runnable {
        override fun run() {
            if (engineReady && !isExporting) {
                io.execute {
                    val snap = try { MidiNativeEngine.nativeGetSnapshot() } catch (_: Throwable) { null }
                    if (snap != null && snap.size >= 4) {
                        main.post {
                            isPlaying = snap[0] != 0
                            posSec = snap[1].coerceAtLeast(0)
                            durSec = snap[2].coerceAtLeast(1)
                            val sBpm = snap[3]
                            if (sBpm in 30..360) bpm = sBpm.toDouble()
                            syncUi()
                        }
                    }
                }
            }
            main.postDelayed(this, 60L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            setPadding(0, dp(24), 0, 0)
        }

        rollView = WaterfallView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }
        root.addView(rollView)

        val metaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0A0C10"))
            setPadding(dp(10), dp(6), dp(10), dp(4))
        }
        bpmTv = TextView(this).apply {
            text = "BPM=200"
            setTextColor(Color.WHITE)
            textSize = 14f
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
        }
        timeTv = TextView(this).apply {
            text = "00:05 - 05:25"
            setTextColor(Color.WHITE)
            textSize = 14f
        }
        metaRow.addView(bpmTv)
        metaRow.addView(timeTv)
        root.addView(metaRow)

        keyboardView = KeyboardView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, dp(86)) }
        root.addView(keyboardView)

        titleTv = TextView(this).apply {
            text = midiName
            setTextColor(Color.WHITE)
            textSize = 16f
            setPadding(dp(10), dp(6), dp(10), dp(4))
        }
        root.addView(titleTv)

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progress = 15
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#38D399"))
            layoutParams = LinearLayout.LayoutParams(-1, dp(10))
        }
        root.addView(progressBar)

        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#11141B"))
            setPadding(dp(4), dp(6), dp(4), dp(8))
        }

        playStopBtn = barBtn("■", active = true) { togglePlayPause() }
        val prevBtn = barBtn("⏮") { seekRelative(-5_000L) }
        val nextBtn = barBtn("⏭") { seekRelative(+5_000L) }
        val mixerBtn = barBtn("♪↓") {
            startActivity(Intent(this, TrackMixerActivity::class.java).putExtra("midi_name", midiName))
        }
        val flagBtn = barBtn("⚑") { showLoadMenu() }
        val loopBtn = barBtn("⇄") { showBpmDialog() }
        val menuBtn = barBtn("⋮") { showGridMenuDialog() }

        listOf(playStopBtn, prevBtn, nextBtn, mixerBtn, flagBtn, loopBtn, menuBtn).forEach {
            bar.addView(it, LinearLayout.LayoutParams(0, dp(58), 1f).apply {
                leftMargin = dp(2)
                rightMargin = dp(2)
            })
        }
        root.addView(bar)

        val container = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        container.addView(root, FrameLayout.LayoutParams(-1, -1))

        val mixerDot = TextView(this).apply {
            text = "•"
            textSize = 22f
            setTextColor(Color.parseColor("#58A6FF"))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#1D2533"))
                setStroke(dp(1), Color.parseColor("#4DA3FF"))
            }
            contentDescription = "Buka Mixer"
            setOnClickListener {
                startActivity(Intent(this@PianoRollActivity, TrackMixerActivity::class.java).putExtra("midi_name", midiName))
            }
        }
        container.addView(mixerDot, FrameLayout.LayoutParams(dp(34), dp(34)).apply {
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
            rightMargin = dp(6)
        })

        setContentView(container)

        io.execute {
            val ok = try { MidiNativeEngine.nativeInit() } catch (_: Throwable) { false }
            main.post {
                engineReady = ok
                if (ok) main.post(pollRunnable)
            }
        }
    }

    private fun syncUi() {
        bpmTv.text = "BPM=${bpm.toInt()}"
        timeTv.text = "${fmtTime(posSec)} - ${fmtTime(durSec)}"
        progressBar.max = durSec.coerceAtLeast(1)
        progressBar.progress = posSec.coerceIn(0, durSec.coerceAtLeast(1))
        playStopBtn.text = if (isPlaying) "❚❚" else "▶"
        val posMs = posSec * 1000L
        rollView.updatePosition(posMs)
        keyboardView.updateActiveNotes(notes.filter { posMs in it.startMs..it.endMs }.map { it.note }.toSet())
    }

    private fun togglePlayPause() {
        if (!engineReady) return
        io.execute {
            try { if (isPlaying) MidiNativeEngine.nativePause() else MidiNativeEngine.nativePlay() } catch (_: Throwable) {}
        }
    }

    private fun seekRelative(deltaMs: Long) {
        if (!engineReady) return
        val target = (posSec * 1000L + deltaMs).coerceAtLeast(0L)
        io.execute { try { MidiNativeEngine.nativeSeek(target) } catch (_: Throwable) {} }
    }

    private fun showLoadMenu() {
        val opts = arrayOf("Muat SoundFont (.sf2)", "Muat MIDI (.mid)", "Buka Track Mixer")
        AlertDialog.Builder(this).setTitle("File & Mixer").setItems(opts) { _, which ->
            when (which) {
                0 -> pickFile(REQ_SF2)
                1 -> pickFile(REQ_MIDI)
                2 -> startActivity(Intent(this, TrackMixerActivity::class.java).putExtra("midi_name", midiName))
            }
        }.show()
    }

    private fun showGridMenuDialog() {
        val items = arrayOf(
            "Open midi file", "Mixer", "+/- title", "MIDI file",
            "Help & more", "Volume", "Settings", "Export MP3"
        )
        AlertDialog.Builder(this).setItems(items) { _, which ->
            when (which) {
                0 -> pickFile(REQ_MIDI)
                1 -> startActivity(Intent(this, TrackMixerActivity::class.java).putExtra("midi_name", midiName))
                2 -> showBpmDialog()
                3 -> AlertDialog.Builder(this).setTitle("MIDI file").setMessage("$midiName\n${midiPath ?: "-"}").setPositiveButton("OK", null).show()
                4 -> AlertDialog.Builder(this).setTitle("Mihar MIDI Player").setMessage("FluidSynth + LAME JNI Engine").setPositiveButton("OK", null).show()
                5 -> startActivity(Intent(this, TrackMixerActivity::class.java).putExtra("midi_name", midiName))
                6 -> startActivity(Intent(this, SoundfontSettingsActivity::class.java))
                7 -> showExportDialog()
            }
        }.show()
    }

    private fun showBpmDialog() {
        val labels = arrayOf("100 BPM", "123 BPM", "140 BPM", "180 BPM", "200 BPM")
        val vals = doubleArrayOf(100.0, 123.0, 140.0, 180.0, 200.0)
        AlertDialog.Builder(this).setTitle("BPM").setItems(labels) { _, i ->
            bpm = vals[i]
            io.execute { try { MidiNativeEngine.nativeSetBpm(bpm) } catch (_: Throwable) {} }
        }.show()
    }

    private fun showExportDialog() {
        val sf2 = sf2Path
        val mid = midiPath
        if (sf2 == null || mid == null) {
            AlertDialog.Builder(this).setMessage("Pilih SF2 dan MIDI dulu lewat tombol bendera (⚑).").setPositiveButton("OK", null).show()
            return
        }
        val bitrates = arrayOf("128 kbps", "192 kbps", "320 kbps")
        val values = intArrayOf(128, 192, 320)
        AlertDialog.Builder(this).setTitle("Export MP3").setItems(bitrates) { _, i ->
            val outDir = getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir
            val outFile = File(outDir, "${midiName.substringBeforeLast('.')}_${values[i]}k.mp3")
            io.execute {
                val ok = try { MidiNativeEngine.nativeExportToMp3(sf2, mid, outFile.absolutePath, bpm, values[i]) } catch (_: Throwable) { false }
                main.post {
                    AlertDialog.Builder(this)
                        .setTitle(if (ok) "Sukses Export MP3" else "Gagal Export")
                        .setMessage(outFile.absolutePath)
                        .setPositiveButton("OK", null).show()
                }
            }
        }.show()
    }

    private fun pickFile(req: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, req)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        val name = queryName(uri) ?: "file"

        io.execute {
            val out = File(cacheDir, "${requestCode}_${name.replace(Regex("[^A-Za-z0-9._-]"), "_")}")
            contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { inp.copyTo(it) } }
            if (requestCode == REQ_SF2) {
                val ok = try { MidiNativeEngine.nativeLoadSoundFont(out.absolutePath) } catch (_: Throwable) { false }
                if (ok) sf2Path = out.absolutePath
            } else {
                val ok = try { MidiNativeEngine.nativeLoadMidi(out.absolutePath) } catch (_: Throwable) { false }
                if (ok) {
                    midiPath = out.absolutePath
                    notes = parseSmfNotes(out)
                    main.post {
                        midiName = name
                        titleTv.text = name
                        rollView.setNotes(notes)
                    }
                }
            }
        }
    }

    private fun parseSmfNotes(file: File): List<NoteEvent> {
        return try {
            val bytes = file.readBytes()
            if (bytes.size < 14 || String(bytes, 0, 4) != "MThd") return emptyList()
            val tracks = ((bytes[10].toInt() and 0xFF) shl 8) or (bytes[11].toInt() and 0xFF)
            val divRaw = ((bytes[12].toInt() and 0xFF) shl 8) or (bytes[13].toInt() and 0xFF)
            val tpq = if (divRaw and 0x8000 == 0) divRaw.coerceAtLeast(1) else 480
            val usPerBeat = 60_000_000.0 / bpm.coerceAtLeast(30.0)

            var pos = 14
            val out = ArrayList<NoteEvent>(2048)
            for (t in 0 until tracks) {
                if (pos + 8 > bytes.size) break
                val len = ((bytes[pos + 4].toInt() and 0xFF) shl 24) or
                    ((bytes[pos + 5].toInt() and 0xFF) shl 16) or
                    ((bytes[pos + 6].toInt() and 0xFF) shl 8) or
                    (bytes[pos + 7].toInt() and 0xFF)
                pos += 8
                val end = (pos + len).coerceAtMost(bytes.size)
                var tick = 0L
                var runningStatus = 0
                val active = HashMap<Int, Pair<Long, Int>>()

                fun readVar(): Int {
                    var v = 0
                    while (pos < end) {
                        val b = bytes[pos++].toInt() and 0xFF
                        v = (v shl 7) or (b and 0x7F)
                        if ((b and 0x80) == 0) break
                    }
                    return v
                }

                while (pos < end) {
                    tick += readVar()
                    if (pos >= end) break
                    var status = bytes[pos].toInt() and 0xFF
                    if (status < 0x80) status = runningStatus else {
                        pos++
                        if (status < 0xF0) runningStatus = status
                    }
                    when {
                        status == 0xFF -> {
                            if (pos >= end) break
                            pos++
                            val mLen = readVar()
                            pos = (pos + mLen).coerceAtMost(end)
                        }
                        status == 0xF0 || status == 0xF7 -> {
                            val sLen = readVar()
                            pos = (pos + sLen).coerceAtMost(end)
                        }
                        (status and 0xF0) == 0x90 -> {
                            if (pos + 1 >= end) break
                            val ch = status and 0x0F
                            val n = bytes[pos++].toInt() and 0x7F
                            val vel = bytes[pos++].toInt() and 0x7F
                            val key = (ch shl 8) or n
                            if (vel > 0) active[key] = tick to ch else active.remove(key)?.let { (st, c) ->
                                val sMs = (st * usPerBeat / tpq / 1000.0).toLong()
                                val eMs = (tick * usPerBeat / tpq / 1000.0).toLong().coerceAtLeast(sMs + 40L)
                                out.add(NoteEvent(sMs, eMs, n, c))
                            }
                        }
                        (status and 0xF0) == 0x80 -> {
                            if (pos + 1 >= end) break
                            val ch = status and 0x0F
                            val n = bytes[pos++].toInt() and 0x7F
                            pos++
                            active.remove((ch shl 8) or n)?.let { (st, c) ->
                                val sMs = (st * usPerBeat / tpq / 1000.0).toLong()
                                val eMs = (tick * usPerBeat / tpq / 1000.0).toLong().coerceAtLeast(sMs + 40L)
                                out.add(NoteEvent(sMs, eMs, n, c))
                            }
                        }
                        else -> {
                            val kind = status and 0xF0
                            pos += if (kind == 0xC0 || kind == 0xD0) 1 else 2
                        }
                    }
                }
                pos = end
            }
            out
        } catch (_: Throwable) { emptyList() }
    }

    private fun queryName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    private fun barBtn(label: String, active: Boolean = false, onClick: () -> Unit) = Button(this).apply {
        text = label
        textSize = 18f
        setTextColor(Color.WHITE)
        setBackgroundColor(if (active) Color.parseColor("#2A5599") else Color.parseColor("#1D222D"))
        setOnClickListener { onClick() }
    }

    private fun fmtTime(sec: Int) = String.format("%02d:%02d", sec / 60, sec % 60)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        main.removeCallbacks(pollRunnable)
        super.onDestroy()
    }

    private inner class WaterfallView(ctx: Context) : View(ctx) {
        private var currentMs = 5_000L
        private var noteList: List<NoteEvent> = emptyList()
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = dp(14).toFloat()
            typeface = Typeface.DEFAULT_BOLD
        }
        private val palette = intArrayOf(
            Color.parseColor("#00D8E6"), Color.parseColor("#16C74E"), Color.parseColor("#F3D21D"),
            Color.parseColor("#C88A4B"), Color.parseColor("#5B7CFA"), Color.parseColor("#E056FD")
        )

        fun setNotes(list: List<NoteEvent>) { noteList = list; invalidate() }
        fun updatePosition(ms: Long) { currentMs = ms; invalidate() }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val hitY = h * 0.56f
            val pxPerMs = 0.14f
            val rollLeft = dp(68).toFloat()
            val rollW = (w - rollLeft).coerceAtLeast(1f)
            val activeNotes = mutableListOf<NoteEvent>()

            for (n in noteList) {
                if (n.endMs < currentMs - 3500L || n.startMs > currentMs + 4500L) continue
                if (currentMs in n.startMs..n.endMs) activeNotes.add(n)
                val x = rollLeft + ((n.note - 21).coerceIn(0, 87) / 88f) * rollW
                val nw = (rollW / 88f) * 1.45f
                val top = hitY - (n.endMs - currentMs) * pxPerMs
                val bot = hitY - (n.startMs - currentMs) * pxPerMs
                paint.color = palette[n.channel % palette.size]
                canvas.drawRoundRect(RectF(x, top, x + nw, bot), 3f, 3f, paint)
            }

            paint.color = Color.parseColor("#2E8B57")
            paint.strokeWidth = dp(2).toFloat()
            canvas.drawLine(0f, hitY, w, hitY, paint)

            detectChord(activeNotes.map { it.note })?.let {
                canvas.drawText(it, dp(8).toFloat(), hitY - dp(10), textPaint)
            }
        }

        private fun detectChord(notes: List<Int>): String? {
            if (notes.size < 2) return null
            val pcs = notes.map { it % 12 }.toSet()
            val names = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
            for (root in 0..11) {
                if (root in pcs && (root + 3) % 12 in pcs && (root + 7) % 12 in pcs) return "${names[root]} Min"
                if (root in pcs && (root + 4) % 12 in pcs && (root + 7) % 12 in pcs) return "${names[root]} Maj"
            }
            return null
        }
    }

    private inner class KeyboardView(ctx: Context) : View(ctx) {
        private var active: Set<Int> = emptySet()
        private val whitePaint = Paint().apply { color = Color.WHITE }
        private val blackPaint = Paint().apply { color = Color.parseColor("#181A1F") }
        private val activePaint = Paint().apply { color = Color.parseColor("#F3D21D") }
        private val borderPaint = Paint().apply { color = Color.BLACK; style = Paint.Style.STROKE; strokeWidth = 2f }

        fun updateActiveNotes(set: Set<Int>) { active = set; invalidate() }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val kw = width.toFloat() / 52f
            val h = height.toFloat()
            val blackSet = setOf(1, 3, 6, 8, 10)
            var wIdx = 0
            for (n in 21..108) {
                if (n % 12 !in blackSet) {
                    val left = wIdx * kw
                    canvas.drawRect(left, 0f, left + kw, h, if (n in active) activePaint else whitePaint)
                    canvas.drawRect(left, 0f, left + kw, h, borderPaint)
                    wIdx++
                }
            }
            wIdx = 0
            for (n in 21..108) {
                if (n % 12 !in blackSet) wIdx++ else {
                    val left = wIdx * kw - kw * 0.3f
                    canvas.drawRect(left, 0f, left + kw * 0.6f, h * 0.62f, if (n in active) activePaint else blackPaint)
                }
            }
        }
    }
}
