package com.miharmusik.midiplayer.audio

object MidiNativeEngine {
    init {
        System.loadLibrary("fluidsynth")
        System.loadLibrary("miharmidiengine")
    }

    external fun nativeInit(): Boolean
    external fun nativeLoadSoundFont(path: String): Boolean
    external fun nativeLoadMidi(path: String): Boolean
    external fun nativePlay()
    external fun nativePause()
    external fun nativeStop()
    external fun nativeSeek(ticks: Int)
    external fun nativeSetBpm(bpm: Double)
    external fun nativeSetChannelVolume(channel: Int, volume: Int)
    external fun nativeSetChannelPan(channel: Int, pan: Int)
    external fun nativeSetChannelChorus(channel: Int, chorus: Int)
    external fun nativeSetChannelMute(channel: Int, mute: Boolean)
    external fun nativeSetChannelSolo(channel: Int, solo: Boolean)
    external fun nativeSetVelocityCurve(curveId: Int)
    external fun nativeSetChannelVelScale(channel: Int, scalePercent: Int)
    external fun nativeSetTranspose(semitones: Int)
    external fun nativeGetTranspose(): Int
    external fun nativeResetMixerLocks()
    external fun nativeGetSnapshot(): IntArray

    external fun nativeExportToMp3(
        sf2Path: String,
        midiPath: String,
        outMp3Path: String,
        customBpm: Double,
        bitrateKbps: Int
    ): Boolean

    external fun nativeGetExportProgress(): Int
    external fun nativeCancelExport()
}
