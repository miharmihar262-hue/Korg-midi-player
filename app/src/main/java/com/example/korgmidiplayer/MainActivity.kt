package com.example.korgmidiplayer

import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var spinnerSf2: Spinner
    private lateinit var btnAddSf2: Button
    private lateinit var btnSaveSf2: Button
    private lateinit var tvActiveSf2: TextView

    private val sf2Entries = mutableListOf<Sf2Entry>()
    private lateinit var spinnerAdapter: ArrayAdapter<String>

    private val pickMultipleSf2Launcher = registerForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isEmpty()) return@registerForActivityResult
        importMultipleSf2(uris)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = buildUi()
        setContentView(root)

        val initialItems = mutableListOf<String>()
        spinnerAdapter = ArrayAdapter<String>(
            this,
            android.R.layout.simple_spinner_item,
            initialItems
        ).also { adapter ->
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinnerSf2.adapter = spinnerAdapter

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

        restoreSavedSoundFont()
    }

    private fun buildUi(): View {
        val pad = (16 * resources.displayMetrics.density).toInt()
        val gap = (12 * resources.displayMetrics.density).toInt()

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(pad, pad, pad, pad)
            setBackgroundColor(Color.parseColor("#18181B"))
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        val tvTitle = TextView(this).apply {
            text = "Korg MIDI Player — SF2 Manager"
            textSize = 20f
            setTextColor(Color.WHITE)
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap }
        }
        root.addView(tvTitle)

        tvActiveSf2 = TextView(this).apply {
            text = "Aktif: Default (Assets)"
            textSize = 14f
            setTextColor(Color.parseColor("#D4D4D8"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = gap }
        }
        root.addView(tvActiveSf2)

        spinnerSf2 = Spinner(this).apply {
            setBackgroundColor(Color.parseColor("#27272A"))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                (48 * resources.displayMetrics.density).toInt()
            ).apply { bottomMargin = gap }
        }
        root.addView(spinnerSf2)

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        }

        btnAddSf2 = Button(this).apply {
            text = "Add SF2"
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_input_add, 0, 0, 0)
            compoundDrawablePadding = (8 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { rightMargin = gap / 2 }
        }
        btnRow.addView(btnAddSf2)

        btnSaveSf2 = Button(this).apply {
            text = "Save"
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_save, 0, 0, 0)
            compoundDrawablePadding = (8 * resources.displayMetrics.density).toInt()
            layoutParams = LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            ).apply { leftMargin = gap / 2 }
        }
        btnRow.addView(btnSaveSf2)

        root.addView(btnRow)
        return root
    }

    private fun importMultipleSf2(uris: List<Uri>) {
        var lastImported: File? = null
        var successCount = 0

        for (uri in uris) {
            try {
                val displayName = queryDisplayName(uri)
                val file = Sf2Manager.importSf2(this, uri, displayName)
                lastImported = file
                successCount++
            } catch (e: Exception) {
                Toast.makeText(this, "Gagal impor 1 SF2: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        if (lastImported != null) {
            Sf2Manager.saveActiveSf2(this, lastImported.absolutePath)
            rebuildSpinner(selectedPath = lastImported.absolutePath)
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
            rebuildSpinner(selectedPath = savedFile.absolutePath)
            applySoundFont(savedFile.absolutePath)
            updateActiveLabel(savedFile.name)
        } else {
            rebuildSpinner(selectedPath = null)
            applySoundFont(null)
            updateActiveLabel("Default (Assets)")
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

    private fun updateActiveLabel(name: String) {
        tvActiveSf2.text = "Aktif: $name"
    }

    private fun applySoundFont(path: String?) {
        if (path.isNullOrBlank()) {
            return
        }
        if (File(path).exists()) {
            // Hubungkan ke fungsi JNI di midi_engine.cpp / folder audio milikmu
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
