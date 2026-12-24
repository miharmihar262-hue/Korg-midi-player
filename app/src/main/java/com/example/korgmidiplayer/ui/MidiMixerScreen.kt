package com.miharmusik.midiplayer.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@Composable
fun MidiMixerScreen(viewModel: MidiPlayerViewModel) {
    val state by viewModel.uiState.collectAsState()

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
                    items(KorgVelocityCurve.entries) { curve ->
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

        Text(
            text = state.statusMessage,
            color = Color(0xFF90A4AE),
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 6.dp)
        )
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

        Text("Prg: ${track.program}", color = Color(0xFF90A4AE), fontSize = 10.sp)

        Spacer(Modifier.height(6.dp))
        Text("Pan: $panLabel", color = Color(0xFFCFD8DC), fontSize = 10.sp)
        Slider(
            value = track.pan.toFloat(),
            onValueChange = { onPanChange(it.roundToInt()) },
            valueRange = 0f..127f,
            modifier = Modifier.height(24.dp)
        )

        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallToggleButton("M", track.isMuted, Color(0xFFE53935), onToggleMute)
            SmallToggleButton("S", track.isSolo, Color(0xFFFFB300), onToggleSolo)
        }

        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            VerticalVolumeFader(value = track.volume, onValueChange = onVolumeChange)
        }

        Text("Vol: ${track.volume}", color = Color(0xFF81D4FA), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)

        // Chorus CC #93 (ringkas di bawah Vol, tanpa merombak layout utama)
        Text("Chr: ${track.chorus}", color = Color(0xFFCE93D8), fontSize = 10.sp)
        Slider(
            value = track.chorus.toFloat(),
            onValueChange = { onChorusChange(it.roundToInt()) },
            valueRange = 0f..127f,
            modifier = Modifier.height(22.dp)
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { onVelScaleChange(track.velocityScale - 10) },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(22.dp)
            ) { Text("-", color = Color.White, fontSize = 12.sp) }
            Text("V:${track.velocityScale}%", color = Color(0xFFA5D6A7), fontSize = 9.sp)
            TextButton(
                onClick = { onVelScaleChange(track.velocityScale + 10) },
                contentPadding = PaddingValues(0.dp),
                modifier = Modifier.size(22.dp)
            ) { Text("+", color = Color.White, fontSize = 12.sp) }
        }
    }
}

@Composable
fun SmallToggleButton(label: String, active: Boolean, activeColor: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (active) activeColor else Color(0xFF2D333B)
        ),
        modifier = Modifier.size(width = 34.dp, height = 24.dp),
        shape = RoundedCornerShape(4.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
fun VerticalVolumeFader(value: Int, onValueChange: (Int) -> Unit) {
    val currentValue by rememberUpdatedState(value)
    Canvas(
        modifier = Modifier
            .width(42.dp)
            .fillMaxHeight()
            .pointerInput(Unit) {
                detectVerticalDragGestures { change, dragAmount ->
                    change.consume()
                    val delta = (-dragAmount / size.height) * 127f
                    val next = (currentValue + delta).roundToInt().coerceIn(0, 127)
                    onValueChange(next)
                }
            }
    ) {
        val centerX = size.width / 2f
        val pad = 16f
        val trackHeight = size.height - pad * 2
        val fraction = currentValue / 127f
        val thumbY = pad + trackHeight * (1f - fraction)

        drawLine(
            color = Color(0xFF37474F),
            start = Offset(centerX, pad),
            end = Offset(centerX, size.height - pad),
            strokeWidth = 10f
        )
        drawLine(
            color = Color(0xFF29B6F6),
            start = Offset(centerX, size.height - pad),
            end = Offset(centerX, thumbY),
            strokeWidth = 10f
        )
        drawRoundRect(
            color = Color(0xFFECEFF1),
            topLeft = Offset(centerX - 18f, thumbY - 10f),
            size = Size(36f, 20f),
            cornerRadius = CornerRadius(4f, 4f)
        )
    }
}
