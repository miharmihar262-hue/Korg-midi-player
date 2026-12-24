package com.miharmusik.midiplayer

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import com.miharmusik.midiplayer.audio.MidiNativeEngine
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors

class SoundfontSettingsActivity : Activity() {

    private companion object {
        const val REQ_ADD_SF2 = 4001
        const val PREFS = "mihar_sf2_prefs"
        const val KEY_SF2_PATHS = "sf2_paths"
    }

    private data class Sf2Slot(
        val name: String,
        val path: String,
        var loaded: Boolean,
        var volume: Int = 100,
        var modeLabel: String = "All banks"
    )

    private val io = Executors.newSingleThreadExecutor()
    private val slots = mutableListOf<Sf2Slot>()
    private var activeTab = "Soundfont"
    private var maxSamples = 100

    private lateinit var slotsContainer: LinearLayout
    private lateinit var tabContainer: LinearLayout
    private lateinit var maxSamplesTv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val bg = Color.parseColor("#0B0D10")
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            setPadding(dp(6), dp(24), dp(6), dp(12))
        }

        val tabs = listOf(
            "Soundfont", "Piano", "Visualisation",
            "Playback", "Karaoke", "USB", "Misc",
            "Chord analysis", "Slice Playback", "MIDI export"
        )
        tabContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        buildTabGrid(tabs)
        root.addView(tabContainer)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) }
        }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        slotsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(slotsContainer)

        val infoCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundColor(Color.parseColor("#14171D"))
        }
        val infoIcon = TextView(this).apply {
            text = "i"
            textSize = 20f
            setTypeface(typeface, Typeface.BOLD_ITALIC)
            setTextColor(Color.WHITE)
            setPadding(0, 0, dp(14), 0)
        }
        val infoText = TextView(this).apply {
            text = "Jika beberapa SoundFont memiliki preset yang sama, urutan teratas diprioritaskan saat dimuat ke FluidSynth."
            textSize = 12f
            setTextColor(Color.parseColor("#D6DCE6"))
        }
        infoCard.addView(infoIcon)
        infoCard.addView(infoText)
        body.addView(infoCard, lpCol(top = 10, bottom = 10))

        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val addBtn = Button(this).apply {
            text = "+  Add another soundfont..."
            textSize = 13f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#2A2E37"))
            layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f).apply { rightMargin = dp(6) }
            setOnClickListener { pickSf2() }
        }
        val colBtn = Button(this).apply {
            text = "MyCollection1  ✎"
            textSize = 13f
            isAllCaps = false
            setTextColor(Color.parseColor("#58C472"))
            setBackgroundColor(Color.parseColor("#232730"))
            layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f)
            setOnClickListener { reloadAllSlots() }
        }
        actionRow.addView(addBtn)
        actionRow.addView(colBtn)
        body.addView(actionRow, lpCol(bottom = 12))

        maxSamplesTv = TextView(this).apply {
            text = "Max. number of samples playing at a time:"
            textSize = 13f
            setTextColor(Color.WHITE)
        }
        body.addView(maxSamplesTv, lpCol(bottom = 6))

        val samplesRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#1B1E24"))
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }
        val valTv = TextView(this).apply {
            text = "$maxSamples"
            textSize = 16f
            setTextColor(Color.WHITE)
            setPadding(0, 0, dp(10), 0)
        }
        val seekSamples = SeekBar(this).apply {
            max = 256
            progress = maxSamples
            progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#F5C000"))
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    maxSamples = p.coerceAtLeast(16)
                    valTv.text = "$maxSamples"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        val helpBtn = Button(this).apply {
            text = "?"
            textSize = 18f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.TRANSPARENT)
            setOnClickListener { finish() }
        }
        samplesRow.addView(valTv)
        samplesRow.addView(seekSamples)
        samplesRow.addView(helpBtn)
        body.addView(samplesRow)

        scroll.addView(body)
        root.addView(scroll)
        setContentView(root)

        loadSavedSlots()
        renderSlots()
    }

    private fun buildTabGrid(tabs: List<String>) {
        tabContainer.removeAllViews()
        val rows = listOf(
            tabs.subList(0, 3),
            tabs.subList(3, 7),
            tabs.subList(7, 10)
        )
        rows.forEach { rowItems ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(4) }
            }
            rowItems.forEach { label ->
                val selected = label == activeTab
                val btn = Button(this).apply {
                    text = label
                    textSize = 13f
                    isAllCaps = false
                    setTextColor(Color.WHITE)
                    background = GradientDrawable().apply {
                        setColor(if (selected) Color.parseColor("#24497A") else Color.parseColor("#262A32"))
                        if (selected) setStroke(dp(2), Color.parseColor("#58A6FF"))
                    }
                    layoutParams = LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                        leftMargin = dp(2)
                        rightMargin = dp(2)
                    }
                    setOnClickListener {
                        activeTab = label
                        buildTabGrid(tabs)
                    }
                }
                row.addView(btn)
            }
            tabContainer.addView(row)
        }
    }

    private fun renderSlots() {
        slotsContainer.removeAllViews()
        slots.forEachIndexed { idx, slot ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(10), dp(10), dp(10))
                setBackgroundColor(Color.parseColor("#14171D"))
            }

            val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val nameTv = TextView(this).apply {
                text = slot.name
                textSize = 16f
                setTextColor(Color.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            val stateTv = TextView(this).apply {
                text = "State: ${if (slot.loaded) "Loaded" else "Ready"}"
                textSize = 14f
                setTextColor(if (slot.loaded) Color.parseColor("#67D97A") else Color.LTGRAY)
            }
            top.addView(nameTv)
            top.addView(stateTv)
            card.addView(top)

            val mid = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutParams = lpCol(top = 6, bottom = 8)
            }
            val volCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(10) }
            }
            val volLbl = TextView(this).apply {
                text = "Vol: ${slot.volume}"
                textSize = 13f
                setTextColor(Color.WHITE)
            }
            val volBar = SeekBar(this).apply {
                max = 127
                progress = slot.volume
                progressTintList = android.content.res.ColorStateList.valueOf(Color.parseColor("#F5C000"))
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        slot.volume = p
                        volLbl.text = "Vol: $p"
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            volCol.addView(volLbl)
            volCol.addView(volBar)

            val editBtn = Button(this).apply {
                text = "✎"
                textSize = 18f
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#3B3F48"))
                layoutParams = LinearLayout.LayoutParams(dp(54), dp(50))
                setOnClickListener {
                    slots.removeAt(idx)
                    saveSlots()
                    renderSlots()
                }
            }
            mid.addView(volCol)
            mid.addView(editBtn)
            card.addView(mid)

            val bot = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val modeBtn = Button(this).apply {
                text = "${slot.modeLabel}  ▾"
                textSize = 12f
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#2A2E37"))
                setOnClickListener {
                    slot.modeLabel = if (slot.modeLabel == "All banks") "melodic only!" else "All banks"
                    renderSlots()
                }
            }
            val loadBtn = Button(this).apply {
                text = "Activate SF2"
                textSize = 12f
                isAllCaps = false
                setTextColor(Color.WHITE)
                setBackgroundColor(Color.parseColor("#24497A"))
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8) }
                setOnClickListener { activateSlot(slot) }
            }
            bot.addView(modeBtn)
            bot.addView(loadBtn)
            card.addView(bot)

            slotsContainer.addView(card, lpCol(bottom = 8))
        }
    }

    private fun pickSf2() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, REQ_ADD_SF2)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || requestCode != REQ_ADD_SF2) return
        val uri: Uri = data?.data ?: return
        val displayName = queryName(uri) ?: "soundfont.sf2"
        io.execute {
            val safe = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val out = File(cacheDir, "sf2_${System.currentTimeMillis()}_$safe")
            contentResolver.openInputStream(uri)?.use { inp -> FileOutputStream(out).use { inp.copyTo(it) } }
            val ok = try { MidiNativeEngine.nativeLoadSoundFont(out.absolutePath) } catch (_: Throwable) { false }
            runOnUiThread {
                slots.add(Sf2Slot(displayName, out.absolutePath, ok))
                saveSlots()
                renderSlots()
            }
        }
    }

    private fun activateSlot(slot: Sf2Slot) {
        io.execute {
            val ok = try { MidiNativeEngine.nativeLoadSoundFont(slot.path) } catch (_: Throwable) { false }
            runOnUiThread {
                slot.loaded = ok
                renderSlots()
            }
        }
    }

    private fun reloadAllSlots() {
        io.execute {
            slots.forEach { s ->
                s.loaded = try { MidiNativeEngine.nativeLoadSoundFont(s.path) } catch (_: Throwable) { false }
            }
            runOnUiThread { renderSlots() }
        }
    }

    private fun loadSavedSlots() {
        val raw = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_SF2_PATHS, "") ?: ""
        if (raw.isBlank()) return
        raw.split("|").forEach { item ->
            val parts = item.split("::", limit = 2)
            if (parts.size == 2 && File(parts[1]).exists()) {
                slots.add(Sf2Slot(parts[0], parts[1], loaded = false))
            }
        }
    }

    private fun saveSlots() {
        val encoded = slots.joinToString("|") { "${it.name}::${it.path}" }
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_SF2_PATHS, encoded).apply()
    }

    private fun queryName(uri: Uri): String? {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }

    private fun lpCol(top: Int = 0, bottom: Int = 0) = LinearLayout.LayoutParams(-1, -2).apply {
        topMargin = dp(top)
        bottomMargin = dp(bottom)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
