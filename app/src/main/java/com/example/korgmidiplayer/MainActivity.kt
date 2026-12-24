package com.example.korgmidiplayer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.korgmidiplayer.audio.MidiNativeEngine
import com.example.korgmidiplayer.ui.MidiMixerScreen
import com.example.korgmidiplayer.ui.MidiPlayerViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Inisialisasi native engine sekali saat Activity dibuat (aman jika gagal/belum siap)
        runCatching {
            MidiNativeEngine.nativeInit()
        }

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val vm: MidiPlayerViewModel = viewModel()
                MidiMixerScreen(viewModel = vm)
            }
        }
    }

    override fun onDestroy() {
        if (!isChangingConfigurations) {
            runCatching {
                MidiNativeEngine.nativeStop()
            }
        }
        super.onDestroy()
    }
}
