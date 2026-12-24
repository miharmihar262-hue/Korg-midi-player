package com.miharmusik.midiplayer.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.miharmusik.midiplayer.Sf2Manager
import com.miharmusik.midiplayer.audio.MidiNativeEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

enum class MiharVelocityCurve(val id: Int, val label: String) {
    LINEAR(0, "Linear"),
    MIHAR_SOFT(1, "Mihar Soft (1-2)"),
    MIHAR_MEDIUM(2, "Mihar Medium (4)"),
    MIHAR_HARD(3, "Mihar Hard (7-8)"),
    FIXED_110(4, "Fixed (110)")
}

data class TrackState(
    val channel: Int,
    val volume: Int = 100,
    val pan: Int = 64,
    val chorus: Int = 0,
    val program: Int = 0,
    val velocityLevel: Int = 0,
    val velocityScale: Int = 100,
    val isMuted: Boolean = false,
    val isSolo: Boolean = false
)

data class PlayerUiState(
    val sf2Name: String = "Pilih SoundFont (.sf2/.sf3)",
    val loadedSoundFonts: List<String> = emptyList(),
    val midiName: String = "Pilih File MIDI (.mid)",
    val isPlaying: Boolean = false,
    val currentTick: Int = 0,
    val totalTicks: Int = 0,
    val bpm: Int = 120,
    val selectedCurve: MiharVelocityCurve = MiharVelocityCurve.MIHAR_MEDIUM,
    val tracks: List<TrackState> = List(16) { TrackState(channel = it) },
    val isExporting: Boolean = false,
    val exportProgress: Int = 0,
    val statusMessage: String = "Siap. Muat SoundFont terlebih dahulu."
)

class MidiPlayerViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(PlayerUiState())
    val uiState = _uiState.asStateFlow()

    private var activeSf2File: File? = null
    private var activeMidiFile: File? = null
    private val loadedSf2Files = mutableMapOf<String, File>()

    init {
        MidiNativeEngine.nativeInit()
        MidiNativeEngine.nativeSetVelocityCurve(MiharVelocityCurve.MIHAR_MEDIUM.id)
        restoreLockedSoundFonts()
        startPolling()
    }

    private fun restoreLockedSoundFonts() {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val lockedFiles = withContext(Dispatchers.IO) {
                Sf2Manager.getCustomSf2List(ctx)
            }
            val activeFile = withContext(Dispatchers.IO) {
                Sf2Manager.getActiveSf2(ctx)
            }
            val orderedFiles = when {
                lockedFiles.isNotEmpty() -> lockedFiles
                activeFile != null -> listOf(activeFile)
                else -> emptyList()
            }
            if (orderedFiles.isEmpty()) return@launch

            loadedSf2Files.clear()
            val loadedKeys = mutableListOf<String>()

            withContext(Dispatchers.IO) {
                for (file in orderedFiles) {
                    if (MidiNativeEngine.nativeLoadSoundFont(file.absolutePath)) {
                        val key = "locked/${file.name}"
                        loadedSf2Files[key] = file
                        loadedKeys.add(key)
                        activeSf2File = file
                    }
                }
            }

            if (loadedKeys.isNotEmpty()) {
                val lastName = loadedKeys.last().substringAfterLast("/")
                _uiState.update {
                    it.copy(
                        sf2Name = if (loadedKeys.size > 1) "$lastName (+${loadedKeys.size - 1})" else lastName,
                        loadedSoundFonts = loadedKeys,
                        statusMessage = "SF2 terkunci dimuat ulang: $lastName"
                    )
                }
            }
        }
    }

    private fun startPolling() {
        viewModelScope.launch {
            while (true) {
                val snap = MidiNativeEngine.nativeGetSnapshot()
                if (snap.size >= 85) {
                    _uiState.update { state ->
                        val updatedTracks = state.tracks.mapIndexed { idx, track ->
                            val base = 5 + idx * 5
                            track.copy(
                                volume = snap[base + 0],
                                pan = snap[base + 1],
                                program = snap[base + 2],
                                velocityLevel = snap[base + 3],
                                velocityScale = snap[base + 4]
                            )
                        }
                        state.copy(
                            isPlaying = snap[0] == 1,
                            currentTick = snap[1],
                            totalTicks = snap[2],
                            bpm = if (snap[3] > 0) snap[3] else state.bpm,
                            tracks = updatedTracks
                        )
                    }
                }
                delay(60L)
            }
        }
    }

    fun loadSoundFont(uri: Uri) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            loadedSf2Files.values.forEach { it.delete() }
            loadedSf2Files.clear()
            withContext(Dispatchers.IO) {
                Sf2Manager.clearAllCustomSf2(ctx)
            }
            _uiState.update { it.copy(loadedSoundFonts = emptyList()) }
            loadSingleSoundFontInternal(uri, replaceExisting = true)
        }
    }

    fun addSoundFonts(uris: List<Uri>) {
        viewModelScope.launch {
            for (uri in uris) {
                loadSingleSoundFontInternal(uri, replaceExisting = false)
            }
        }
    }

    fun removeSoundFont(item: String) {
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val removed = loadedSf2Files.remove(item)
            if (removed != null) {
                withContext(Dispatchers.IO) {
                    Sf2Manager.removeCustomSf2(ctx, removed.absolutePath)
                }
                removed.delete()
            }

            val remainingKeys = loadedSf2Files.keys.toList()
            val remainingFiles = loadedSf2Files.values.toList()

            val ok = withContext(Dispatchers.IO) {
                MidiNativeEngine.nativeStop()
                var allLoaded = true
                for (file in remainingFiles) {
                    if (!MidiNativeEngine.nativeLoadSoundFont(file.absolutePath)) {
                        allLoaded = false
                    }
                }
                allLoaded
            }

            activeSf2File = remainingFiles.lastOrNull()
            _uiState.update { state ->
                state.copy(
                    loadedSoundFonts = remainingKeys,
                    sf2Name = remainingKeys.lastOrNull()?.substringAfterLast("/") ?: "Pilih SoundFont (.sf2/.sf3)",
                    statusMessage = when {
                        remainingKeys.isEmpty() -> "Semua SoundFont dihapus."
                        ok -> "SF2 diperbarui (${remainingKeys.size} aktif)."
                        else -> "Sebagian SF2 gagal dimuat ulang."
                    }
                )
            }
        }
    }

    private suspend fun loadSingleSoundFontInternal(uri: Uri, replaceExisting: Boolean) {
        _uiState.update { it.copy(statusMessage = "Menyalin & memuat SoundFont...") }
        val uniqueId = UUID.randomUUID().toString().take(8)
        val prefix = if (replaceExisting) "sf2_main_$uniqueId" else "sf2_stack_$uniqueId"
        val (name, destFile) = copyUriToInternal(uri, prefix, deleteSamePrefix = replaceExisting)
        if (destFile == null) {
            _uiState.update { it.copy(statusMessage = "Gagal menyalin SF2 (cek sisa memori HP).") }
            return
        }
        val sizeMb = destFile.length() / (1024 * 1024)
        _uiState.update { it.copy(statusMessage = "Memuat $name ($sizeMb MB)...") }
        val ok = withContext(Dispatchers.IO) {
            MidiNativeEngine.nativeLoadSoundFont(destFile.absolutePath)
        }
        if (!ok) {
            destFile.delete()
            _uiState.update {
                it.copy(statusMessage = "Gagal memuat $name ($sizeMb MB)")
            }
            return
        }

        val ctx = getApplication<Application>()
        withContext(Dispatchers.IO) {
            Sf2Manager.addCustomSf2(ctx, destFile.absolutePath)
            Sf2Manager.saveActiveSf2(ctx, destFile.absolutePath)
        }

        val chipKey = "$uniqueId/$name"
        loadedSf2Files[chipKey] = destFile
        activeSf2File = destFile

        val keys = loadedSf2Files.keys.toList()
        _uiState.update {
            it.copy(
                sf2Name = if (keys.size > 1) "$name (+${keys.size - 1})" else name,
                loadedSoundFonts = keys,
                statusMessage = "SoundFont siap: $name ($sizeMb MB) • Total ${keys.size} SF2"
            )
        }
    }

    fun loadMidiFile(uri: Uri) {
        viewModelScope.launch {
            val (name, destFile) = copyUriToInternal(uri, "active_song", deleteSamePrefix = true)
            val ok = withContext(Dispatchers.IO) {
                destFile != null && MidiNativeEngine.nativeLoadMidi(destFile.absolutePath)
            }
            if (ok) {
                activeMidiFile = destFile
                MidiNativeEngine.nativePlay()
            }
            _uiState.update {
                it.copy(
                    midiName = if (ok) name else it.midiName,
                    statusMessage = if (ok) "Memutar: $name" else "Gagal memuat file MIDI"
                )
            }
        }
    }

    fun togglePlayPause() {
        if (_uiState.value.isPlaying) MidiNativeEngine.nativePause()
        else MidiNativeEngine.nativePlay()
    }

    fun stop() = MidiNativeEngine.nativeStop()
    fun seek(ticks: Int) = MidiNativeEngine.nativeSeek(ticks)

    fun changeBpm(delta: Int) {
        val newBpm = (_uiState.value.bpm + delta).coerceIn(40, 240)
        MidiNativeEngine.nativeSetBpm(newBpm.toDouble())
    }

    fun setVelocityCurve(curve: MiharVelocityCurve) {
        MidiNativeEngine.nativeSetVelocityCurve(curve.id)
        _uiState.update { it.copy(selectedCurve = curve) }
    }

    fun setVolume(ch: Int, vol: Int) {
        MidiNativeEngine.nativeSetChannelVolume(ch, vol)
        updateTrack(ch) { it.copy(volume = vol) }
    }

    fun setPan(ch: Int, pan: Int) {
        MidiNativeEngine.nativeSetChannelPan(ch, pan)
        updateTrack(ch) { it.copy(pan = pan) }
    }

    fun setChorus(ch: Int, chorus: Int) {
        val clamped = chorus.coerceIn(0, 127)
        MidiNativeEngine.nativeSetChannelChorus(ch, clamped)
        updateTrack(ch) { it.copy(chorus = clamped) }
    }

    fun toggleMute(ch: Int) {
        val next = !_uiState.value.tracks[ch].isMuted
        MidiNativeEngine.nativeSetChannelMute(ch, next)
        updateTrack(ch) { it.copy(isMuted = next) }
    }

    fun toggleSolo(ch: Int) {
        val next = !_uiState.value.tracks[ch].isSolo
        MidiNativeEngine.nativeSetChannelSolo(ch, next)
        updateTrack(ch) { it.copy(isSolo = next) }
    }

    fun setVelScale(ch: Int, scale: Int) {
        MidiNativeEngine.nativeSetChannelVelScale(ch, scale)
        updateTrack(ch) { it.copy(velocityScale = scale) }
    }

    fun resetMixer() {
        MidiNativeEngine.nativeResetMixerLocks()
        _uiState.update { state ->
            state.copy(tracks = state.tracks.map {
                it.copy(
                    volume = 100,
                    pan = 64,
                    chorus = 0,
                    isMuted = false,
                    isSolo = false,
                    velocityScale = 100
                )
            })
        }
    }

    fun exportToMp3(destinationUri: Uri, bitrateKbps: Int = 320) {
        val sf2 = activeSf2File
        val midi = activeMidiFile
        if (sf2 == null || !sf2.exists() || midi == null || !midi.exists()) {
            _uiState.update { it.copy(statusMessage = "Muat SoundFont & file MIDI dulu sebelum convert MP3!") }
            return
        }

        val ctx = getApplication<Application>()
        val tempMp3 = File(ctx.filesDir, "temp_export.mp3")

        viewModelScope.launch {
            MidiNativeEngine.nativePause()
            _uiState.update { it.copy(isExporting = true, exportProgress = 0, statusMessage = "Merender ke MP3...") }

            val progressJob = launch {
                while (true) {
                    _uiState.update { it.copy(exportProgress = MidiNativeEngine.nativeGetExportProgress()) }
                    delay(150L)
                }
            }

            val currentBpm = _uiState.value.bpm.toDouble()
            val success = withContext(Dispatchers.IO) {
                val ok = MidiNativeEngine.nativeExportToMp3(
                    sf2.absolutePath,
                    midi.absolutePath,
                    tempMp3.absolutePath,
                    currentBpm,
                    bitrateKbps
                )
                if (ok && tempMp3.exists()) {
                    ctx.contentResolver.openOutputStream(destinationUri)?.use { out ->
                        tempMp3.inputStream().use { input -> input.copyTo(out) }
                    }
                    tempMp3.delete()
                    true
                } else false
            }

            progressJob.cancel()
            _uiState.update {
                it.copy(
                    isExporting = false,
                    exportProgress = if (success) 100 else 0,
                    statusMessage = if (success) "Sukses export MP3 ($bitrateKbps kbps)!" else "Export MP3 dibatalkan/gagal."
                )
            }
        }
    }

    fun cancelExport() {
        MidiNativeEngine.nativeCancelExport()
    }

    private fun updateTrack(ch: Int, transform: (TrackState) -> TrackState) {
        _uiState.update { state ->
            val list = state.tracks.toMutableList()
            list[ch] = transform(list[ch])
            state.copy(tracks = list)
        }
    }

    private suspend fun copyUriToInternal(
        uri: Uri,
        prefix: String,
        deleteSamePrefix: Boolean = true
    ): Pair<String, File?> = withContext(Dispatchers.IO) {
        val ctx = getApplication<Application>()
        var displayName = "$prefix.bin"
        ctx.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) {
                displayName = cursor.getString(idx)
            }
        }
        if (deleteSamePrefix) {
            ctx.filesDir.listFiles()?.forEach { f ->
                if (f.name.startsWith(prefix)) f.delete()
            }
        }
        val ext = displayName.substringAfterLast('.', "bin")
        val destFile = File(ctx.filesDir, "$prefix.$ext")
        try {
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(destFile).use { output -> input.copyTo(output) }
            }
            displayName to destFile
        } catch (e: Exception) {
            displayName to null
        }
    }
}
