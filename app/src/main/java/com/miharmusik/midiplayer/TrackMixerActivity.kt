package com.miharmusik.midiplayer

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView

class TrackMixerActivity : Activity() {
    private data class ChannelSpec(val ch: String, val name: String, val preset: String, val pan: String, val vol: Int)

    private val channels = listOf(
        ChannelSpec("CH 01", "Piano", "Acoustic Grand Piano", "L30", 85),
        ChannelSpec("CH 02", "Bass", "Fingered Bass", "C", 70),
        ChannelSpec("CH 03", "Guitar", "Overdriven Guitar", "R45", 95),
        ChannelSpec("CH 04", "Strings", "String Ensemble", "R45", 95),
        ChannelSpec("CH 05", "Brass", "Trumpet Section", "L10", 0),
        ChannelSpec("CH 06", "Synth", "Square Lead", "C", 60),
        ChannelSpec("CH 07", "Organ", "Rock Organ", "C", 80),
        ChannelSpec("CH 08", "Pad", "Warm Pad", "C", 80),
        ChannelSpec("CH 09", "Perc", "Tubular Bells", "R20", 60),
        ChannelSpec("CH 10", "Drums", "Standard Drum Kit", "C", 80),
        ChannelSpec("CH 11", "Flute", "Pan Flute", "C", 80)
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val outer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#081422"))
            setPadding(dp(10), dp(18), dp(10), dp(10))
        }

        outer.addView(TextView(this).apply {
            text = "←  TRACK MIXER (16 CHANNELS)"
            setTextColor(Color.WHITE)
            textSize = 16f
            setTypeface(typeface, Typeface.BOLD)
            setOnClickListener { finish() }
        })
        outer.addView(TextView(this).apply {
            text = "CATATAN DUSTA - Gm kmp.mid"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 12f
            setPadding(dp(24), dp(2), 0, dp(8))
        })

        // Master Vol
        val masterBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#112336"))
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        masterBox.addView(TextView(this).apply { text = "MASTER VOL"; setTextColor(Color.WHITE); setTypeface(typeface, Typeface.BOLD) })
        masterBox.addView(SeekBar(this).apply {
            max = 100
            progress = 92
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { leftMargin = dp(8); rightMargin = dp(8) }
        })
        masterBox.addView(TextView(this).apply { text = "92%  M  S"; setTextColor(Color.parseColor("#38BDF8")); setTypeface(typeface, Typeface.BOLD) })
        outer.addView(masterBox)

        // Status chips
        val chips = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, dp(6))
        }
        for (tag in listOf("SF2: FluidSynth", "POLY: 64/128", "CPU: 4%", "RESET ALL", "MUTED: 0 | SOLO: 0")) {
            chips.addView(TextView(this).apply {
                text = tag
                setTextColor(Color.parseColor("#CBD5E1"))
                textSize = 10f
                setBackgroundColor(Color.parseColor("#152A40"))
                setPadding(dp(6), dp(4), dp(6), dp(4))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { rightMargin = dp(4) }
            })
        }
        outer.addView(chips)

        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        for (c in channels) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(Color.parseColor("#0F2032"))
                setPadding(dp(8), dp(8), dp(8), dp(8))
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(6)
                }
            }
            row.addView(TextView(this).apply {
                text = "${c.ch}\nM   S"
                setTextColor(Color.parseColor("#38BDF8"))
                textSize = 11f
                setTypeface(typeface, Typeface.BOLD)
            })
            row.addView(TextView(this).apply {
                text = "${c.name}\n${c.preset}"
                setTextColor(Color.WHITE)
                textSize = 12f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f).apply { leftMargin = dp(8) }
            })
            row.addView(TextView(this).apply {
                text = "PAN ${c.pan}"
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 10f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f)
            })
            row.addView(SeekBar(this).apply {
                max = 100
                progress = c.vol
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            row.addView(TextView(this).apply {
                text = "${c.vol}%"
                setTextColor(Color.parseColor("#38BDF8"))
                textSize = 12f
                setTypeface(typeface, Typeface.BOLD)
            })
            list.addView(row)
        }
        scroll.addView(list)
        outer.addView(scroll)

        // Bottom bar
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        bottom.addView(Button(this).apply {
            text = "← PIANO ROLL"
            textSize = 10f
            setOnClickListener { startActivity(Intent(this@TrackMixerActivity, PianoRollActivity::class.java)) }
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        bottom.addView(Button(this).apply { text = "EXPORT MP3"; textSize = 10f }, LinearLayout.LayoutParams(0, dp(44), 1f))
        bottom.addView(Button(this).apply { text = "FX / REVERB"; textSize = 10f }, LinearLayout.LayoutParams(0, dp(44), 1f))
        bottom.addView(Button(this).apply {
            text = "LOAD SF2"
            textSize = 10f
            setOnClickListener { startActivity(Intent(this@TrackMixerActivity, SoundfontSettingsActivity::class.java)) }
        }, LinearLayout.LayoutParams(0, dp(44), 1f))
        outer.addView(bottom)

        setContentView(outer)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
}
