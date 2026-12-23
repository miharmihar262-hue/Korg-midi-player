package com.example.korgmidiplayer

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var spinnerSf2: Spinner
    private lateinit var btnAddSf2: Button
    private lateinit var btnSaveSf2: Button

    private val sf2Entries = mutableListOf<Sf2Entry>()
    private lateinit var spinnerAdapter: ArrayAdapter<String>

    private val pickSf2Launcher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri ?: return@registerForActivityResult
        importAndActivateSf2(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Sesuaikan dengan layout XML milikmu jika sudah ada
        // setContentView(R.layout.activity_main)

        // Jika ID di XML berbeda, ganti sesuai nama view kamu
        spinnerSf2 = findViewById(resources.getIdentifier("spinnerSf2", "id", packageName))
        btnAddSf2 = findViewById(resources.getIdentifier("btnAddSf2", "id", packageName))
        btnSaveSf2 = findViewById(resources.getIdentifier("btnSaveSf2", "id", packageName))

        spinnerAdapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            mutableListOf()
        ).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinnerSf2.adapter = spinnerAdapter

        btnAddSf2.setOnClickListener {
            pickSf2Launcher.launch(arrayOf("*/*"))
        }

        btnSaveSf2.setOnClickListener {
            val selected = sf2Entries.getOrNull(spinnerSf2.selectedItemPosition) ?: return@setOnClickListener
            Sf2Manager.saveActiveSf2(this, selected.path ?: "")
            applySoundFont(selected.path)
            Toast.makeText(this, "SF2 tersimpan: ${selected.label}", Toast.LENGTH_SHORT).show()
        }

        restoreSavedSoundFont()
    }

    private fun importAndActivateSf2(uri: Uri) {
        try {
            val displayName = queryDisplayName(uri)
            val importedFile = Sf2Manager.importSf2(this, uri, displayName)
            Sf2Manager.saveActiveSf2(this, importedFile.absolutePath)

            rebuildSpinner(selectedPath = importedFile.absolutePath)
            applySoundFont(importedFile.absolutePath)

            Toast.makeText(this, "SF2 ditambahkan: ${importedFile.name}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Gagal import SF2: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun restoreSavedSoundFont() {
        val savedFile = Sf2Manager.getActiveSf2(this)
        if (savedFile != null) {
            rebuildSpinner(selectedPath = savedFile.absolutePath)
            applySoundFont(savedFile.absolutePath)
        } else {
            rebuildSpinner(selectedPath = null)
            applySoundFont(null)
        }
    }

    private fun rebuildSpinner(selectedPath: String?) {
        sf2Entries.clear()
        sf2Entries.add(Sf2Entry(label = "Default (Assets)", path = null))

        Sf2Manager.getCustomSf2List(this).forEach { file ->
            sf2Entries.add(Sf2Entry(label = file.name, path = file.absolutePath))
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

    private fun applySoundFont(path: String?) {
        if (path.isNullOrBlank()) {
            // Muat SF2 bawaan dari assets jika belum ada pilihan custom
            return
        }
        if (File(path).exists()) {
            // Sambungkan ke fungsi JNI di midi_engine.cpp milikmu[span_4](start_span)[span_4](end_span)
            // nativeSetSoundFont(path)
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
        }
    }

    private data class Sf2Entry(val label: String, val path: String?)
}
