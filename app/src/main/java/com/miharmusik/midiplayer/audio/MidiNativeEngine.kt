package com.miharmusik.midiplayer.audio

object MidiNativeEngine {
    init {
        System.loadLibrary("miharmidiengine")
    }

    external fun nativeInit(): Boolean
    external fun nativeLoadSoundFont(sf2Path: String): Boolean
    external fun nativeLoadMidi(midiPath: String): Boolean
    external fun nativePlay()
    external fun nativePause()
    external fun nativeStop()
    external fun nativeSeek(positionMs: Long)
    external fun nativeSetBpm(bpm: Double)
    external fun nativeSetChannelVolume(ch: Int, volume: Int)
    external fun nativeSetChannelPan(ch: Int, pan: Int)
    external fun nativeSetChannelChorus(ch: Int, chorus: Int)
    external fun nativeSetChannelMute(ch: Int, mute: Boolean)
    external fun nativeSetChannelSolo(ch: Int, solo: Boolean)
    external fun nativeSetVelocityCurve(curveId: Int)
    external fun nativeSetChannelVelScale(ch: Int, scalePercent: Int)
    external fun nativeSetTranspose(semitones: Int)
    external fun nativeGetTranspose(): Int
    external fun nativeResetMixerLocks()
    external fun nativeGetSnapshot(): IntArray
    external fun nativeGetExportProgress(): Int
    external fun nativeCancelExport()
    external fun nativeExportToMp3(
        sf2Path: String,
        midiPath: String,
        outMp3Path: String,
        customBpm: Double,
        bitrateKbps: Int
    ): Boolean
}
