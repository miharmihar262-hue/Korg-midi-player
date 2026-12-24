package com.miharmusik.midiplayer

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import com.miharmusik.midiplayer.audio.MidiNativeEngine

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val status = try {
            val ok = MidiNativeEngine.nativeInit()
            if (ok) "Engine siap (nativeInit = true)" else "Engine gagal init (nativeInit = false)"
        } catch (t: Throwable) {
            "Engine error: ${t.javaClass.simpleName}: ${t.message}"
        }

        val tv = TextView(this).apply {
            text = "Mihar MIDI Player\n\n$status"
            textSize = 20f
            setPadding(48, 96, 48, 48)
        }
        setContentView(tv)
    }
}
