package com.miharmusik.midiplayer

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.miharmusik.midiplayer.audio.MidiNativeEngine
import java.util.concurrent.Executors

class TrackMixerActivity : Activity() {

    private data class RowUi(
        val ch: Int,
        val titleTv: TextView,
        val seek: SeekBar,
        val pBtn: Button,
        val mBtn: Button,
        val sBtn: Button,
        var vol: Int = 100,
        var pan: Int = 64,
        var mute: Boolean = false,
        var solo: Boolean = false,
        var prg: Int = 0
    )

    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val rows = mutableListOf<RowUi>()
    private var panMode = false
    private var fileVol = 127

    private lateinit var modeBtn: Button
    private lateinit var fileVolSeek: SeekBar

    private val poll = object : Runnable {
        override fun run() {
            io.execute {
                val snap = try { MidiNativeEngine.nativeGetSnapshot() } catch (_: Throwable) { null }
                if (snap != null && snap.size >= 4 + 16 * 4) {
                    main.post { applySnap(snap) }
                }
            }
            main.postDelayed(this, 300L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#07090D"))
            setPadding(0, dp(24), 0, 0)
        }

        val songTitle = TextView(this).apply {
            text = intent.getStringExtra("midi_name") ?: "Mihar MIDI Track Mixer"
            setTextColor(Color.parseColor("#4DA3FF"))
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, dp(8))
        }
        root.addView(songTitle)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#11151C"))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        header.addView(tv("Ch.", 13f, Color.LTGRAY).apply { layoutParams = LinearLayout.LayoutParams(dp(36), -2) })
        header.addView(tv("Instrument", 13f, Color.LTGRAY).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        header.addView(tv("Mute  Solo", 13f, Color.LTGRAY).apply { setPadding(0, 0, dp(6), 0) })
        root.addView(header)

        val scroll = ScrollView(this).apply { layoutParams = LinearLayout.LayoutParams(-1, 0, 1f) }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        for (ch in 0 until 16) list.addView(buildRow(ch))
        scroll.addView(list)
        root.addView(scroll)

        val fileBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#12161E"))
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        fileBar.addView(tv("File Vol.", 13f, Color.parseColor("#F5C451")).apply { setPadding(0, 0, dp(8), 0) })
        fileVolSeek = SeekBar(this).apply {
            max = 127
            progress = fileVol
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#F5C000"))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    fileVol = p
                    io.execute {
                        for (c in 0 until 16) {
                            try { MidiNativeEngine.nativeSetChannelVolume(c, p) } catch (_: Throwable) {}
                        }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        fileBar.addView(fileVolSeek)
        root.addView(fileBar)

        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#181C24"))
            setPadding(dp(6), dp(6), dp(6), dp(10))
        }
        modeBtn = Button(this).apply {
            text = "VOLUME\nPAN"
            textSize = 11f
            setTextColor(Color.parseColor("#FF8A3D"))
            setBackgroundColor(Color.parseColor("#222732"))
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(54))
            setOnClickListener {
                panMode = !panMode
                modeBtn.setTextColor(if (panMode) Color.parseColor("#58A6FF") else Color.parseColor("#FF8A3D"))
                rows.forEach { r -> r.seek.progress = if (panMode) r.pan else r.vol }
            }
        }
        val modeInfo = Button(this).apply {
            text = "VOL.MODE\nDYNAMIC"
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#222732"))
            layoutParams = LinearLayout.LayoutParams(0, dp(54), 1f).apply { leftMargin = dp(4) }
        }
        val muteInfo = Button(this).apply {
            text = "MUTE MODE\nhidden and muted"
            textSize = 11f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#222732"))
            layoutParams = LinearLayout.LayoutParams(0, dp(54), 1.4f).apply { leftMargin = dp(4) }
        }
        val backBtn = Button(this).apply {
            text = "⋮"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#222732"))
            layoutParams = LinearLayout.LayoutParams(dp(44), dp(54)).apply { leftMargin = dp(4) }
            setOnClickListener { finish() }
        }
        bottom.addView(modeBtn)
        bottom.addView(modeInfo)
        bottom.addView(muteInfo)
        bottom.addView(backBtn)
        root.addView(bottom)

        setContentView(root)
        main.post(poll)
    }

    private fun buildRow(ch: Int): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#0A0D12"))
                setStroke(dp(1), Color.parseColor("#1D232E"))
            }
        }
        val chTv = tv("${ch + 1}", 15f, Color.WHITE).apply { layoutParams = LinearLayout.LayoutParams(dp(28), -2) }
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(8) }
        }
        val titleTv = tv("Program #0", 13f, Color.WHITE)
        val seek = SeekBar(this).apply {
            max = 127
            progress = 100
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#F5C000"))
            thumbTintList = android.content.res.ColorStateList.valueOf(Color.WHITE)
        }
        col.addView(titleTv)
        col.addView(seek)

        val pBtn = sqBtn("P", Color.parseColor("#3B3F48"))
        val mBtn = sqBtn("M", Color.parseColor("#4D1919"))
        val sBtn = sqBtn("S", Color.parseColor("#13421C"))
        val ui = RowUi(ch, titleTv, seek, pBtn, mBtn, sBtn)
        rows.add(ui)

        seek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                if (!fromUser) return
                io.execute {
                    try {
                        if (panMode) {
                            ui.pan = p
                            MidiNativeEngine.nativeSetChannelPan(ch, p)
                        } else {
                            ui.vol = p
                            MidiNativeEngine.nativeSetChannelVolume(ch, p)
                        }
                    } catch (_: Throwable) {}
                }
            }
            override fun onStartTrackingTouch(sb: SeekBar?) {}
            override fun onStopTrackingTouch(sb: SeekBar?) {}
        })
        pBtn.setOnClickListener {
            panMode = true
            modeBtn.setTextColor(Color.parseColor("#58A6FF"))
            seek.progress = ui.pan
        }
        mBtn.setOnClickListener {
            ui.mute = !ui.mute
            mBtn.setBackgroundColor(if (ui.mute) Color.parseColor("#C62828") else Color.parseColor("#4D1919"))
            io.execute { try { MidiNativeEngine.nativeSetChannelMute(ch, ui.mute) } catch (_: Throwable) {} }
        }
        sBtn.setOnClickListener {
            ui.solo = !ui.solo
            sBtn.setBackgroundColor(if (ui.solo) Color.parseColor("#2E7D32") else Color.parseColor("#13421C"))
            io.execute { try { MidiNativeEngine.nativeSetChannelSolo(ch, ui.solo) } catch (_: Throwable) {} }
        }
        row.addView(chTv)
        row.addView(col)
        row.addView(pBtn)
        row.addView(mBtn)
        row.addView(sBtn)
        return row
    }

    private fun applySnap(snap: IntArray) {
        rows.forEach { ui ->
            val base = 4 + ui.ch * 4
            if (base + 3 < snap.size) {
                ui.vol = snap[base].coerceIn(0, 127)
                ui.pan = snap[base + 1].coerceIn(0, 127)
                ui.mute = snap[base + 2] != 0
                ui.prg = snap[base + 3].coerceAtLeast(0)
                ui.titleTv.text = if (ui.ch == 9) "Drums (#${ui.prg})" else "Program #${ui.prg}"
                ui.seek.progress = if (panMode) ui.pan else ui.vol
                ui.mBtn.setBackgroundColor(if (ui.mute) Color.parseColor("#C62828") else Color.parseColor("#4D1919"))
            }
        }
    }

    private fun tv(text: String, size: Float, color: Int) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        setTypeface(typeface, Typeface.BOLD)
    }

    private fun sqBtn(label: String, bg: Int) = Button(this).apply {
        text = label
        textSize = 13f
        setTextColor(Color.WHITE)
        setBackgroundColor(bg)
        layoutParams = LinearLayout.LayoutParams(dp(42), dp(46)).apply { leftMargin = dp(3) }
        setPadding(0, 0, 0, 0)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        main.removeCallbacks(poll)
        super.onDestroy()
    }
}
