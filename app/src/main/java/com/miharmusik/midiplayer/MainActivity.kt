package com.miharmusik.midiplayer

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.miharmusik.midiplayer.audio.MidiNativeEngine
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {

    private companion object {
        const val REQ_SF2 = 1001
        const val REQ_MIDI = 1002
    }

    private lateinit var statusView: TextView
    private lateinit var sf2View: TextView
    private lateinit var midiView: TextView

    private var sf2Path: String? = null
    private var midiPath: String? = null
    private var engineReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 72, 40, 72)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        val titleView = TextView(this).apply {
            text = "Mihar MIDI Player"
            textSize = 24f
        }

        statusView = TextView(this).apply {
            textSize = 16f
            setPadding(0, 16, 0, 24)
        }

        sf2View = TextView(this).apply {
            text = "SoundFont (.sf2): belum dipilih"
            textSize = 14f
            setPadding(0, 12, 0, 12)
        }

        midiView = TextView(this).apply {
            text = "MIDI (.mid): belum dipilih"
            textSize = 14f
            setPadding(0, 0, 0, 20)
        }

        val btnPickSf2 = Button(this).apply {
            text = "Pilih SoundFont (.sf2)"
            setOnClickListener { pickFile(REQ_SF2) }
        }

        val btnPickMidi = Button(this).apply {
            text = "Pilih File MIDI (.mid)"
            setOnClickListener { pickFile(REQ_MIDI) }
        }

        val btnPlay = Button(this).apply {
            text = "Play"
            setOnClickListener {
                runEngineAction("Play") { MidiNativeEngine.nativePlay() }
            }
        }

        val btnPause = Button(this).apply {
            text = "Pause"
            setOnClickListener {
                runEngineAction("Pause") { MidiNativeEngine.nativePause() }
            }
        }

        val btnStop = Button(this).apply {
            text = "Stop"
            setOnClickListener {
                runEngineAction("Stop") { MidiNativeEngine.nativeStop() }
            }
        }

        layout.addView(titleView)
        layout.addView(statusView)
        layout.addView(btnPickSf2)
        layout.addView(sf2View)
        layout.addView(btnPickMidi)
        layout.addView(midiView)
        layout.addView(btnPlay)
        layout.addView(btnPause)
        layout.addView(btnStop)

        root.addView(layout)
        setContentView(root)

        initEngine()
    }

    private fun initEngine() {
        try {
            engineReady = MidiNativeEngine.nativeInit()
            statusView.text = if (engineReady) {
                "Status: Engine siap (nativeInit = true)"
            } else {
                "Status: Gagal init (nativeInit = false)"
            }
        } catch (t: Throwable) {
            engineReady = false
            statusView.text = "Status: Error ${t.javaClass.simpleName}: ${t.message}"
        }
    }

    private fun pickFile(requestCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, requestCode)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return

        when (requestCode) {
            REQ_SF2 -> handleSf2(uri)
            REQ_MIDI -> handleMidi(uri)
        }
    }

    private fun handleSf2(uri: Uri) {
        try {
            val file = copyUriToCache(uri, "soundfont.sf2")
            sf2Path = file.absolutePath
            val ok = MidiNativeEngine.nativeLoadSoundFont(file.absolutePath)
            sf2View.text = "SoundFont: ${file.name} (load=$ok)"
            statusView.text = if (ok) "Status: SoundFont dimuat" else "Status: Gagal memuat SoundFont"
        } catch (t: Throwable) {
            sf2View.text = "SoundFont error: ${t.message}"
        }
    }

    private fun handleMidi(uri: Uri) {
        try {
            val file = copyUriToCache(uri, "song.mid")
            midiPath = file.absolutePath
            val ok = MidiNativeEngine.nativeLoadMidi(file.absolutePath)
            midiView.text = "MIDI: ${file.name} (load=$ok)"
            statusView.text = if (ok) "Status: MIDI dimuat" else "Status: Gagal memuat MIDI"
        } catch (t: Throwable) {
            midiView.text = "MIDI error: ${t.message}"
        }
    }

    private fun copyUriToCache(uri: Uri, targetName: String): File {
        val outFile = File(cacheDir, targetName)
        contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output ->
                input.copyTo(output)
            }
        } ?: error("Tidak bisa membuka file")
        return outFile
    }

    private fun runEngineAction(label: String, block: () -> Unit) {
        if (!engineReady) {
            statusView.text = "Status: Engine belum siap"
            return
        }
        try {
            block()
            statusView.text = "Status: $label dijalankan"
        } catch (t: Throwable) {
            statusView.text = "Status: $label error (${t.message})"
        }
    }
}
