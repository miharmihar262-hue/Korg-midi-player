package com.example.korgmidiplayer

import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File
import java.io.FileOutputStream

class MainActivity : ComponentActivity() {

    private lateinit var spinnerSf2: Spinner
    private lateinit var btnAddSf2: Button
    private lateinit var btnSaveSf2: Button
    private lateinit var tvActiveSf2: TextView

    private lateinit var tvMidiFile: TextView
    private lateinit var btnPickMidi: Button
    private lateinit var btnPlayMidi: Button
    private lateinit var btnStopMidi: Button
    private lateinit var spinnerTracks: Spinner
    private lateinit var btnConvertMp3: Button
    private lateinit var tvConvertStatus: TextView

    private val sf2Entries = mutableListOf<Sf2Entry>()
    private lateinit var spinnerAdapter: ArrayAdapter<String>

    private val trackItems = mutableListOf("All Tracks")
    private lateinit var trackAdapter: ArrayAdapter<String>

    private var selectedMidiFile: File? = null
    private var mediaPlayer: MediaPlayer? = null

    private val pickMultipleSf2Launcher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        importMultipleSf2(uris)
    }

    private val pickMidiLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        importMidiFile(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(buildUi())

        spinnerAdapter = ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            mutableListOf()
        ).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinnerSf2.adapter = spinnerAdapter

        trackAdapter = ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            trackItems
        ).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinnerTracks.adapter = trackAdapter

        btnAddSf2.setOnClickListener {
            pickMultipleSf2Launcher.launch(arrayOf("*/*"))
        }

        spinnerSf2.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                val entry = sf2Entries.getOrNull(position) ?: return
                tvActiveSf2.text = "Dipilih: ${entry.label} (tekan Save)"
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        btnSaveSf2.setOnClickListener {
            val selected = sf2Entries.getOrNull(spinnerSf2.selectedItemPosition) ?: return@setOnClickListener
            if (selected.path == null) {
                Sf2Manager.saveActiveSf2(this, "")
                applySoundFont(null)
                updateActiveLabel("Default (Assets)")
                Toast.makeText(this, "Disimpan: Default (Assets)", Toast.LENGTH_SHORT).show()
            } else {
                Sf2Manager.saveActiveSf2(this, selected.path)
                applySoundFont(selected.path)
                updateActiveLabel(selected.label)
                Toast.makeText(this, "SF2 tersimpan: ${selected.label}", Toast.LENGTH_SHORT).show()
            }
        }

        btnPickMidi.setOnClickListener {
            pickMidiLauncher.launch(arrayOf("*/*"))
        }

        btnPlayMidi.setOnClickListener { playSelectedMidi() }
        btnStopMidi.setOnClickListener { stopMidi() }

        spinnerTracks.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                applySelectedTrackFilter(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        btnConvertMp3.setOnClickListener { convertMidiToMp3HighQuality() }

        restoreSavedSoundFont()
    }

    private fun buildUi(): View {
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val gap = (12 * density).toInt()

        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#18181B"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        fun sectionTitle(textValue: String) = TextView(this).apply {
            text = textValue
            textSize = 18f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = gap
                bottomMargin = gap / 2
            }
        }

        root.addView(sectionTitle("Korg MIDI Player — SF2 Manager"))

        tvActiveSf2 = TextView(this).apply {
            text = "Aktif: Default (Assets)"
            textSize = 14f
            setTextColor(Color.parseColor("#D4D4D8"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap / 2 }
        }
        root.addView(tvActiveSf2)

        spinnerSf2 = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#27272A"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (48 * density).toInt()
            ).apply { bottomMargin = gap }
        }
        root.addView(spinnerSf2)

        val sf2Row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        btnAddSf2 = Button(this).apply {
            text = "Add SF2"
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_input_add, 0, 0, 0)
            compoundDrawablePadding = (8 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { rightMargin = gap / 2 }
        }
        btnSaveSf2 = Button(this).apply {
            text = "Save"
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_save, 0, 0, 0)
            compoundDrawablePadding = (8 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = gap / 2 }
        }
        sf2Row.addView(btnAddSf2)
        sf2Row.addView(btnSaveSf2)
        root.addView(sf2Row)

        root.addView(sectionTitle("MIDI Player & Tracks"))

        tvMidiFile = TextView(this).apply {
            text = "MIDI: Belum dipilih"
            textSize = 14f
            setTextColor(Color.parseColor("#D4D4D8"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap / 2 }
        }
        root.addView(tvMidiFile)

        btnPickMidi = Button(this).apply {
            text = "Pick MIDI"
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_search, 0, 0, 0)
            compoundDrawablePadding = (8 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap / 2 }
        }
        root.addView(btnPickMidi)

        val ctrlRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap }
        }
        btnPlayMidi = Button(this).apply {
            text = "Play"
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_media_play, 0, 0, 0)
            compoundDrawablePadding = (8 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { rightMargin = gap / 2 }
        }
        btnStopMidi = Button(this).apply {
            text = "Stop"
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_media_stop, 0, 0, 0)
            compoundDrawablePadding = (8 * density).toInt()
            layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                .apply { leftMargin = gap / 2 }
        }
        ctrlRow.addView(btnPlayMidi)
        ctrlRow.addView(btnStopMidi)
        root.addView(ctrlRow)

        spinnerTracks = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#27272A"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (48 * density).toInt()
            ).apply { bottomMargin = gap }
        }
        root.addView(spinnerTracks)

        root.addView(sectionTitle("Convert MIDI → MP3 (320 kbps HQ)"))

        btnConvertMp3 = Button(this).apply {
            text = "Convert MP3 (320k)"
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap / 2 }
        }
        root.addView(btnConvertMp3)

        tvConvertStatus = TextView(this).apply {
            text = "Output MP3: - (48 kHz / 320 kbps stereo)"
            textSize = 13f
            setTextColor(Color.parseColor("#A1A1AA"))
            gravity = Gravity.START
        }
        root.addView(tvConvertStatus)

        scroll.addView(root)
        return scroll
    }

    private fun importMidiFile(uri: Uri) {
        try {
            val rawName = queryDisplayName(uri) ?: "song_${System.currentTimeMillis()}.mid"
            val safeName = if (
                rawName.endsWith(".mid", true) ||
                rawName.endsWith(".midi", true) ||
                rawName.endsWith(".kar", true)
            ) {
                rawName
            } else {
                "$rawName.mid"
            }
            val midiDir = File(filesDir, "midi").apply { mkdirs() }
            val outFile = File(midiDir, safeName)
            contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(outFile).use { output -> input.copyTo(output) }
            }
            selectedMidiFile = outFile
            tvMidiFile.text = "MIDI: ${outFile.name}"
            loadTracksForMidi(outFile)
            Toast.makeText(this, "MIDI dimuat: ${outFile.name}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal memuat MIDI: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun loadTracksForMidi(file: File) {
        trackItems.clear()
        trackItems.add("All Tracks")
        for (i in 1..16) {
            trackItems.add("Track / Ch $i")
        }
        trackAdapter.notifyDataSetChanged()
        spinnerTracks.setSelection(0, false)
    }

    private fun applySelectedTrackFilter(index: Int) {
        val label = trackItems.getOrNull(index) ?: "All Tracks"
        if (selectedMidiFile != null) {
            tvConvertStatus.text = "Filter Track: $label (320 kbps)"
        }
    }

    private fun playSelectedMidi() {
        val file = selectedMidiFile ?: run {
            Toast.makeText(this, "Pilih file MIDI dulu lewat Pick MIDI", Toast.LENGTH_SHORT).show()
            return
        }
        stopMidi()
        try {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                prepare()
                start()
            }
            Toast.makeText(this, "Memutar: ${file.name}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Format MIDI perlu engine SF2/JNI: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun stopMidi() {
        mediaPlayer?.run {
            try {
                stop()
            } catch (_: Exception) {
            }
            release()
        }
        mediaPlayer = null
    }

    private fun convertMidiToMp3HighQuality() {
        val midi = selectedMidiFile ?: run {
            Toast.makeText(this, "Pilih file MIDI dulu lewat Pick MIDI", Toast.LENGTH_SHORT).show()
            return
        }
        val activeSf2Path = Sf2Manager.getActiveSf2(this)?.absolutePath
        val selectedTrack = trackItems.getOrNull(spinnerTracks.selectedItemPosition) ?: "All Tracks"
        val mp3Dir = getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir
        val outMp3 = File(mp3Dir, "${midi.nameWithoutExtension}_320k.mp3")

        val sampleRate = 48000
        val bitrateKbps = 320

        // 1. Render MIDI + SF2 aktif + track terpilih ke buffer/PCM sementara di engine/JNI
        // 2. Encode PCM ke MP3 (320 kbps CBR, 48 kHz stereo) via LAME / encoder native
        tvConvertStatus.text =
            "Target MP3: ${outMp3.name} | $bitrateKbps kbps | ${sampleRate}Hz | $selectedTrack | SF2: ${activeSf2Path?.let { File(it).name } ?: "Default"}"
        Toast.makeText(
            this,
            "UI MP3 320k siap; hubungkan render PCM + encoder LAME/JNI untuk menulis file",
            Toast.LENGTH_LONG
        ).show()
    }

    private fun importMultipleSf2(uris: List<Uri>) {
        var lastImported: File? = null
        var successCount = 0
        for (uri in uris) {
            try {
                val file = Sf2Manager.importSf2(this, uri, queryDisplayName(uri))
                lastImported = file
                successCount++
            } catch (e: Exception) {
                Toast.makeText(this, "Gagal impor 1 SF2: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
        if (lastImported != null) {
            Sf2Manager.saveActiveSf2(this, lastImported.absolutePath)
            rebuildSpinner(lastImported.absolutePath)
            applySoundFont(lastImported.absolutePath)
            updateActiveLabel(lastImported.name)
            Toast.makeText(
                this,
                "$successCount SF2 ditambahkan & aktif: ${lastImported.name}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun restoreSavedSoundFont() {
        val savedFile = Sf2Manager.getActiveSf2(this)
        if (savedFile != null) {
            rebuildSpinner(savedFile.absolutePath)
            applySoundFont(savedFile.absolutePath)
            updateActiveLabel(savedFile.name)
        } else {
            rebuildSpinner(null)
            applySoundFont(null)
            updateActiveLabel("Default (Assets)")
        }
    }

    private fun rebuildSpinner(selectedPath: String?) {
        sf2Entries.clear()
        sf2Entries.add(Sf2Entry("Default (Assets)", null))
        Sf2Manager.getCustomSf2List(this).forEach { file ->
            sf2Entries.add(Sf2Entry(file.name, file.absolutePath))
        }
        spinnerAdapter.clear()
        spinnerAdapter.addAll(sf2Entries.map { it.label })
        spinnerAdapter.notifyDataSetChanged()
        val idx = if (selectedPath != null) {
            sf2Entries.indexOfFirst { it.path == selectedPath }.takeIf { it >= 0 } ?: 0
        } else {
            0
        }
        spinnerSf2.setSelection(idx, false)
    }

    private fun updateActiveLabel(name: String) {
        tvActiveSf2.text = "Aktif: $name"
    }

    private fun applySoundFont(path: String?) {
        if (path.isNullOrBlank()) return
        if (File(path).exists()) {
            // Hubungkan ke fungsi JNI di midi_engine.cpp jika tersedia
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    override fun onDestroy() {
        stopMidi()
        super.onDestroy()
    }

    private data class Sf2Entry(val label: String, val path: String?)
}
