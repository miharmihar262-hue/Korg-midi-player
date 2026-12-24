package com.miharmusik.midiplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.miharmusik.midiplayer.R
import kotlin.math.roundToInt

@Composable
fun MidiMixerScreen(viewModel: MidiPlayerViewModel) {
    val state by viewModel.uiState.collectAsState()
    var showAboutDialog by remember { mutableStateOf(false) }

    val sf2Picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.loadSoundFont(it) }
    }
    val addSf2Picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.addSoundFonts(uris)
        }
    }
    val midiPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let { viewModel.loadMidiFile(it) }
    }
    val mp3Saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/mpeg")) { uri ->
        uri?.let { viewModel.exportToMp3(it, bitrateKbps = 320) }
    }

    if (state.isExporting) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Mengonversi MIDI ke MP3") },
            text = {
                Column {
                    Text("Merender SoundFont + Mixer 16-Track (${state.exportProgress}%)")
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { state.exportProgress / 100f },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { viewModel.cancelExport() }) {
                    Text("Batal", color = Color(0xFFEF5350))
                }
            }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text(stringResource(R.string.app_name)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Developer: ${stringResource(R.string.app_author)}")
                    Text("Studio: ${stringResource(R.string.app_studio)}")
                    Text("Package: com.miharmusik.midiplayer")
                    Text(stringResource(R.string.app_copyright), fontSize = 12.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { showAboutDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121417))
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = { sf2Picker.launch(arrayOf("*/*")) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E88E5))
            ) {
                Icon(Icons.Default.LibraryMusic, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(state.sf2Name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
            }

            FilledTonalButton(
                onClick = { addSf2Picker.launch(arrayOf("*/*")) },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = Color(0xFF263238),
                    contentColor = Color(0xFF81D4FA)
                )
            ) {
                Icon(Icons.Default.Add, contentDescription = "Tambah SF2", modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text("SF2", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = { midiPicker.launch(arrayOf("audio/midi", "audio/x-midi", "*/*")) },
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF43A047))
            ) {
                Icon(Icons.Default.AudioFile, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(state.midiName, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
            }

            Button(
                onClick = {
                    val base = state.midiName.substringBeforeLast(".").ifBlank { "output" }
                    mp3Saver.launch("${base}_mihar.mp3")
                },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF8E24AA))
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("MP3", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }

            IconButton(
                onClick = { showAboutDialog = true },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Info,
                    contentDescription = "Tentang Aplikasi",
                    tint = Color(0xFF80CBC4)
                )
            }
        }

        if (state.loadedSoundFonts.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(state.loadedSoundFonts, key = { it }) { sf2Item ->
                    InputChip(
                        selected = true,
                        onClick = {},
                        label = {
                            Text(
                                sf2Item.substringAfterLast("/"),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 10.sp
                            )
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = { viewModel.removeSoundFont(sf2Item) },
                                modifier = Modifier.size(18.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Hapus SF2", modifier = Modifier.size(12.dp))
                            }
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = Color(0xFF1E2228)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { viewModel.togglePlayPause() }) {
                            Icon(
                                if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                contentDescription = "Play/Pause",
                                tint = Color(0xFF64B5F6),
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        IconButton(onClick = { viewModel.stop() }) {
                            Icon(Icons.Default.Stop, contentDescription = "Stop", tint = Color(0xFFE57373))
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { viewModel.changeBpm(-5) }) { Text("-5", color = Color.White) }
                        Text("${state.bpm} BPM", color = Color(0xFFFFCA28), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        TextButton(onClick = { viewModel.changeBpm(5) }) { Text("+5", color = Color.White) }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { viewModel.changeTranspose(-1) }) { Text("-1", color = Color.White) }
                        val keyLabel = if (state.transpose > 0) "+${state.transpose}" else "${state.transpose}"
                        Text("Key $keyLabel", color = Color(0xFF80CBC4), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        TextButton(onClick = { viewModel.changeTranspose(1) }) { Text("+1", color = Color.White) }
                    }

                    TextButton(onClick = { viewModel.resetMixer() }) {
                        Text("Reset Mix", color = Color(0xFFB0BEC5), fontSize = 11.sp)
                    }
                }

                if (state.totalTicks > 0) {
                    Slider(
                        value = state.currentTick.toFloat().coerceIn(0f, state.totalTicks.toFloat()),
                        onValueChange = { viewModel.seek(it.roundToInt()) },
                        valueRange = 0f..state.totalTicks.toFloat(),
                        modifier = Modifier.height(26.dp)
                    )
                }

                Spacer(Modifier.height(4.dp))
                Text("Mihar Velocity Curve:", color = Color(0xFFB0BEC5), fontSize = 11.sp)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MiharVelocityCurve.entries) { curve ->
                        FilterChip(
                            selected = state.selectedCurve == curve,
                            onClick = { viewModel.setVelocityCurve(curve) },
                            label = { Text(curve.label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(state.tracks, key = { it.channel }) { track ->
                TrackMixerStrip(
                    track = track,
                    onVolumeChange = { viewModel.setVolume(track.channel, it) },
                    onPanChange = { viewModel.setPan(track.channel, it) },
                    onChorusChange = { viewModel.setChorus(track.channel, it) },
                    onToggleMute = { viewModel.toggleMute(track.channel) },
                    onToggleSolo = { viewModel.toggleSolo(track.channel) },
                    onVelScaleChange = { viewModel.setVelScale(track.channel, it) }
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = state.statusMessage,
                color = Color(0xFF90A4AE),
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.app_studio),
                color = Color.White.copy(alpha = 0.45f),
                fontSize = 10.sp
            )
        }
    }
}

@Composable
fun TrackMixerStrip(
    track: TrackState,
    onVolumeChange: (Int) -> Unit,
    onPanChange: (Int) -> Unit,
    onChorusChange: (Int) -> Unit,
    onToggleMute: () -> Unit,
    onToggleSolo: () -> Unit,
    onVelScaleChange: (Int) -> Unit
) {
    val isDrum = track.channel == 9
    val panLabel = when {
        track.pan < 60 -> "L${64 - track.pan}"
        track.pan > 68 -> "R${track.pan - 64}"
        else -> "C"
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(92.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1B1F24))
            .border(1.dp, Color(0xFF2C323B), RoundedCornerShape(10.dp))
            .padding(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (isDrum) "CH10 DR" else "CH ${track.channel + 1}",
                color = if (isDrum) Color(0xFFFFB74D) else Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp
            )
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(if (track.velocityLevel > 0) Color(0xFF00E676) else Color(0xFF37474F))
            )
        }

        Text("Prg: ${track.program}", color = Color(0xFF90
