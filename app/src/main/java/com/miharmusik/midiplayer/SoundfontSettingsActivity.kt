package com.miharmusik.midiplayer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class SoundfontSettingsActivity : Activity() {
    private val REQ_PICK_SF2_SLOT_1 = 2001
    private val REQ_PICK_SF2_SLOT_2 = 2002

    private var slot1TitleTv: TextView? = null
    private var slot2TitleTv: TextView? = null
    private var slot1MetaTv: TextView? = null
    private var slot2MetaTv: TextView? = null
    private var modeSummaryTv: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("mihar_sf2_prefs", Context.MODE_PRIVATE)
        val slot1Name = prefs.getString("sf2_slot1_name", "FluidR3_GM.sf2") ?: "FluidR3_GM.sf2"
        val slot2Name = prefs.getString("sf2_slot2_name", "Roland_SC-55_v3.2.sf2") ?: "Roland_SC-55_v3.2.sf2"
        val slot1Uri = prefs.getString("sf2_slot1_uri", "") ?: ""
        val slot2Uri = prefs.getString("sf2_slot2_uri", "") ?: ""
        val vol1 = prefs.getInt("sf2_slot1_vol", 100)
        val vol2 = prefs.getInt("sf2_slot2_vol", 85)
        val fallbackEnabled = prefs.getBoolean("sf2_fallback_fill", true)
        val velMin = prefs.getInt("vel_min", 100)
        val velMax = prefs.getInt("vel_max", 127)
        val velProg = prefs.getInt("vel_progress", 114)

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#081422"))
            setPadding(dp(12), dp(18), dp(12), dp(12))
        }

        outer.addView(TextView(this).apply {
            text = "←  SOUNDFONT & VELOCITY SETTINGS"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener { finish() }
        })

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        body.addView(sectionTitle("PRIORITY + FALLBACK SF2 MIXER"))

        modeSummaryTv = TextView(this).apply {
            setTextColor(Color.parseColor("#34D399"))
            textSize = 11f
            setPadding(0, 0, 0, dp(6))
        }
        refreshModeSummary(prefs)
        body.addView(modeSummaryTv)

        val card1 = slotCard(
            badge = "SLOT 1 • PRIORITAS UTAMA",
            file = slot1Name,
            meta = if (slot1Uri.isNotEmpty()) "Diutamakan dulu • Tersimpan permanen" else "Diutamakan dulu • Ketuk pilih .sf2",
            vol = vol1,
            accent = Color.parseColor("#10B981"),
            onPick = { pickSf2(REQ_PICK_SF2_SLOT_1) },
            onVolChange = { v -> prefs.edit().putInt("sf2_slot1_vol", v).apply() }
        )
        slot1TitleTv = card1.second
        slot1MetaTv = card1.third
        body.addView(card1.first)

        val card2 = slotCard(
            badge = "SLOT 2 • PENGISI INSTRUMEN KOSONG",
            file = slot2Name,
            meta = if (slot2Uri.isNotEmpty()) "Fallback slot kosong • Tersimpan permanen" else "Fallback slot kosong • Ketuk pilih .sf2",
            vol = vol2,
            accent = Color.parseColor("#8B5CF6"),
            onPick = { pickSf2(REQ_PICK_SF2_SLOT_2) },
            onVolChange = { v -> prefs.edit().putInt("sf2_slot2_vol", v).apply() }
        )
        slot2TitleTv = card2.second
        slot2MetaTv = card2.third
        body.addView(card2.first)

        val sfActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(4), 0, dp(14))
        }
        sfActions.addView(Button(this).apply {
            text = "SLOT 1"
            textSize = 11f
            setOnClickListener { pickSf2(REQ_PICK_SF2_SLOT_1) }
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) })
        sfActions.addView(Button(this).apply {
            text = "SLOT 2"
            textSize = 11f
            setOnClickListener { pickSf2(REQ_PICK_SF2_SLOT_2) }
        }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) })
        sfActions.addView(Switch(this).apply {
            text = "Auto-Fill Slot 2"
            isChecked = fallbackEnabled
            setTextColor(Color.WHITE)
            setOnCheckedChangeListener { _, checked ->
                prefs.edit()
                    .putBoolean("sf2_fallback_fill", checked)
                    .putBoolean("sf2_merge", checked)
                    .putString("sf2_mix_mode", if (checked) "PRIORITY_FALLBACK" else "PRIMARY_ONLY")
                    .apply()
                refreshModeSummary(prefs)
            }
        })
        body.addView(sfActions)

        body.addView(sectionTitle("VELOCITY SETTINGS ($velMin - $velMax)"))
        body.addView(TextView(this).apply {
            text = "Aturan mix: Slot 1 dipakai utama; Slot 2 mengisi preset/channel yang tidak ada di Slot 1. (Render audio SF2 asli butuh native FluidSynth)."
            setTextColor(Color.parseColor("#FBBF24"))
            textSize = 11f
            setPadding(0, dp(4), 0, dp(8))
        })
        body.addView(SeekBar(this).apply {
            max = 127
            progress = velProg
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    if (fromUser) prefs.edit().putInt("vel_progress", p).apply()
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        })

        scroll.addView(body)
        outer.addView(scroll)

        val bottom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        bottom.addView(Button(this).apply {
            text = "← PIANO ROLL"
            setOnClickListener {
                startActivity(Intent(this@SoundfontSettingsActivity, PianoRollActivity::class.java))
            }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        bottom.addView(Button(this).apply {
            text = "SAVE & APPLY"
            setBackgroundColor(Color.parseColor("#10B981"))
            setTextColor(Color.WHITE)
            setOnClickListener {
                prefs.edit()
                    .putBoolean("sf2_locked", true)
                    .putString("sf2_mix_mode", if (prefs.getBoolean("sf2_fallback_fill", true)) "PRIORITY_FALLBACK" else "PRIMARY_ONLY")
                    .apply()
                Toast.makeText(this@SoundfontSettingsActivity, "Mode Priority + Fallback SF2 disimpan", Toast.LENGTH_SHORT).show()
                finish()
            }
        }, LinearLayout.LayoutParams(0, dp(46), 1f).apply { leftMargin = dp(6) })
        outer.addView(bottom)

        setContentView(outer)
    }

    private fun refreshModeSummary(prefs: android.content.SharedPreferences) {
        val s1 = prefs.getString("sf2_slot1_name", "FluidR3_GM.sf2")
        val s2 = prefs.getString("sf2_slot2_name", "Roland_SC-55_v3.2.sf2")
        val fill = prefs.getBoolean("sf2_fallback_fill", true)
        modeSummaryTv?.text = if (fill) {
            "Mode: PRIORITY + FALLBACK • Utama: $s1 | Isi kosong: $s2"
        } else {
            "Mode: PRIMARY ONLY • $s1"
        }
    }

    private fun pickSf2(reqCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        startActivityForResult(intent, reqCode)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        try {
            val flags = data.flags and (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            contentResolver.takePersistableUriPermission(
                uri,
                if (flags != 0) flags else Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: Exception) {}

        val name = queryDisplayName(uri) ?: (uri.lastPathSegment ?: "custom.sf2")
        val prefs = getSharedPreferences("mihar_sf2_prefs", Context.MODE_PRIVATE)
        if (requestCode == REQ_PICK_SF2_SLOT_1) {
            prefs.edit()
                .putString("sf2_slot1_uri", uri.toString())
                .putString("sf2_slot1_name", name)
                .putBoolean("sf2_locked", true)
                .apply()
            slot1TitleTv?.text = name
            slot1MetaTv?.text = "Diutamakan dulu • Tersimpan permanen"
            refreshModeSummary(prefs)
            Toast.makeText(this, "Slot 1 (Utama): $name", Toast.LENGTH_SHORT).show()
        } else if (requestCode == REQ_PICK_SF2_SLOT_2) {
            prefs.edit()
                .putString("sf2_slot2_uri", uri.toString())
                .putString("sf2_slot2_name", name)
                .putBoolean("sf2_locked", true)
                .apply()
            slot2TitleTv?.text = name
            slot2MetaTv?.text = "Fallback slot kosong • Tersimpan permanen"
            refreshModeSummary(prefs)
            Toast.makeText(this, "Slot 2 (Fallback): $name", Toast.LENGTH_SHORT).show()
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        } catch (_: Exception) { null }
    }

    private fun sectionTitle(title: String) = TextView(this).apply {
        text = title
        setTextColor(Color.WHITE)
        textSize = 13f
        setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(4), 0, dp(8))
    }

    private fun slotCard(
        badge: String,
        file: String,
        meta: String,
        vol: Int,
        accent: Int,
        onPick: () -> Unit,
        onVolChange: (Int) -> Unit
    ): Triple<LinearLayout, TextView, TextView> {
        val tvFile = TextView(this).apply {
            text = file
            setTextColor(Color.WHITE)
            textSize = 14f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(4), 0, dp(2))
        }
        val tvMeta = TextView(this).apply {
            text = meta
            setTextColor(Color.parseColor("#94A3B8"))
            textSize = 11f
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#0F2032"))
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
            setOnClickListener { onPick() }
            addView(TextView(this@SoundfontSettingsActivity).apply {
                text = badge
                setTextColor(accent)
                textSize = 11f
                setTypeface(typeface, Typeface.BOLD)
            })
            addView(tvFile)
            addView(tvMeta)
            addView(SeekBar(this@SoundfontSettingsActivity).apply {
                max = 100
                progress = vol
                setPadding(0, dp(6), 0, 0)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        if (fromUser) onVolChange(p)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            })
        }
        return Triple(box, tvFile, tvMeta)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
