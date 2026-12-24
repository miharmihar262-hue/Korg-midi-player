#include <jni.h>
#include <fluidsynth.h>
#include "lame.h"
#include <android/log.h>
#include <algorithm>
#include <atomic>
#include <cmath>
#include <cstdio>
#include <mutex>
#include <vector>

#define LOG_TAG "MiharMidiEngine"
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO, LOG_TAG, __VA_ARGS__)
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

enum VelocityCurve {
    CURVE_LINEAR = 0,
    CURVE_MIHAR_SOFT = 1,
    CURVE_MIHAR_MEDIUM = 2,
    CURVE_MIHAR_HARD = 3,
    CURVE_FIXED_110 = 4
};

struct MidiEngine;

struct MidiCallbackCtx {
    MidiEngine* engine = nullptr;
    fluid_synth_t* targetSynth = nullptr;
    bool updateMeter = true;
};

struct MidiEngine {
    fluid_settings_t* settings = nullptr;
    fluid_synth_t* synth = nullptr;
    fluid_audio_driver_t* adriver = nullptr;
    fluid_player_t* player = nullptr;
    int sfontId = FLUID_FAILED;
    int sfontIdPrimary = FLUID_FAILED;
    int sfontIdFallback = FLUID_FAILED;
    bool fallbackFillEnabled = true;
    std::mutex engineMutex;
    MidiCallbackCtx liveCtx;

    std::atomic<int> channelVol[16];
    std::atomic<int> channelPan[16];
    std::atomic<int> channelChorus[16];
    std::atomic<bool> channelMute[16];
    std::atomic<bool> channelSolo[16];
    std::atomic<bool> userVolLock[16];
    std::atomic<bool> userPanLock[16];
    std::atomic<bool> userChorusLock[16];
    std::atomic<int> channelVelScale[16];
    std::atomic<int> channelProgram[16];
    std::atomic<int> channelActivity[16];

    std::atomic<int> globalVelocityCurve{CURVE_MIHAR_MEDIUM};
    std::atomic<int> transposeSemitones{0};

    MidiEngine() {
        resetChannels(true);
    }

    void resetChannels(bool resetAll) {
        for (int i = 0; i < 16; ++i) {
            channelVol[i].store(100);
            channelPan[i].store(64);
            channelChorus[i].store(0);
            userVolLock[i].store(false);
            userPanLock[i].store(false);
            userChorusLock[i].store(false);
            channelProgram[i].store(0);
            channelActivity[i].store(0);
            if (resetAll) {
                channelMute[i].store(false);
                channelSolo[i].store(false);
                channelVelScale[i].store(100);
            }
        }
    }

    bool isChannelEffectivelyMuted(int ch) const {
        if (channelMute[ch].load()) return true;
        bool anySolo = false;
        for (int i = 0; i < 16; ++i) {
            if (channelSolo[i].load()) {
                anySolo = true;
                break;
            }
        }
        return anySolo && !channelSolo[ch].load();
    }

    int mapVelocity(int rawVel, int ch) const {
        if (rawVel <= 0) return 0;

        double norm = rawVel / 127.0;
        double curved = norm;

        switch (globalVelocityCurve.load()) {
            case CURVE_MIHAR_SOFT:
                curved = std::pow(norm, 0.65);
                break;
            case CURVE_MIHAR_MEDIUM: {
                double s = norm * norm * (3.0 - 2.0 * norm);
                curved = 0.45 * norm + 0.55 * s;
                break;
            }
            case CURVE_MIHAR_HARD:
                curved = std::pow(norm, 1.45);
                break;
            case CURVE_FIXED_110:
                return std::clamp((110 * channelVelScale[ch].load()) / 100, 1, 127);
            case CURVE_LINEAR:
            default:
                curved = norm;
                break;
        }

        int baseVel = static_cast<int>(std::round(curved * 127.0));
        int scaled = (baseVel * channelVelScale[ch].load()) / 100;
        return std::clamp(scaled, 1, 127);
    }
};

static MidiEngine* gEngine = nullptr;
static std::atomic<int> gExportProgress{0};
static std::atomic<bool> gCancelExport{false};

int handleMidiEventCtx(void* data, fluid_midi_event_t* event) {
    auto* ctx = static_cast<MidiCallbackCtx*>(data);
    if (!ctx || !ctx->engine || !ctx->targetSynth) return FLUID_FAILED;

    MidiEngine* engine = ctx->engine;
    int type = fluid_midi_event_get_type(event);
    int ch = fluid_midi_event_get_channel(event);

    if (ch >= 0 && ch < 16) {
        bool muted = engine->isChannelEffectivelyMuted(ch);

        if (type == 0x90 || type == 0x80) {
            if (ch != 9) {
                int key = fluid_midi_event_get_key(event);
                int transposedKey = std::clamp(key + engine->transposeSemitones.load(), 0, 127);
                fluid_midi_event_set_key(event, transposedKey);
            }
        }

        if (type == 0x90) {
            int vel = fluid_midi_event_get_velocity(event);
            if (vel > 0) {
                if (muted) return FLUID_OK;
                int mappedVel = engine->mapVelocity(vel, ch);
                fluid_midi_event_set_velocity(event, mappedVel);
                if (ctx->updateMeter) {
                    engine->channelActivity[ch].store(mappedVel);
                }
            }
        } else if (type == 0xB0) {
            int cc = fluid_midi_event_get_control(event);
            int val = fluid_midi_event_get_value(event);

            if (cc == 7) {
                if (!engine->userVolLock[ch].load() && ctx->updateMeter) {
                    engine->channelVol[ch].store(val);
                }
                int outVol = muted ? 0 : (engine->userVolLock[ch].load() ? engine->channelVol[ch].load() : val);
                fluid_midi_event_set_value(event, outVol);
            } else if (cc == 10) {
                if (!engine->userPanLock[ch].load() && ctx->updateMeter) {
                    engine->channelPan[ch].store(val);
                }
                int outPan = engine->userPanLock[ch].load() ? engine->channelPan[ch].load() : val;
                fluid_midi_event_set_value(event, outPan);
            } else if (cc == 93) {
                if (!engine->userChorusLock[ch].load() && ctx->updateMeter) {
                    engine->channelChorus[ch].store(val);
                }
                int outChorus = engine->userChorusLock[ch].load() ? engine->channelChorus[ch].load() : val;
                fluid_midi_event_set_value(event, outChorus);
            }
        } else if (type == 0xC0) {
        int prog = fluid_midi_event_get_program(event);
        if (ctx->updateMeter) {
            engine->channelProgram[ch].store(prog);
        }
        if (ctx->targetSynth && (engine->sfontIdPrimary != FLUID_FAILED || engine->sfontIdFallback != FLUID_FAILED)) {
            int bank = (ch == 9) ? 128 : 0;
            fluid_sfont_t* sf1 = (engine->sfontIdPrimary != FLUID_FAILED)
                ? fluid_synth_get_sfont_by_id(ctx->targetSynth, engine->sfontIdPrimary) : nullptr;
            fluid_sfont_t* sf2 = (engine->fallbackFillEnabled && engine->sfontIdFallback != FLUID_FAILED)
                ? fluid_synth_get_sfont_by_id(ctx->targetSynth, engine->sfontIdFallback) : nullptr;
            if (sf1 && fluid_sfont_get_preset(sf1, bank, prog) != nullptr) {
                fluid_synth_program_select(ctx->targetSynth, ch, engine->sfontIdPrimary, bank, prog);
            } else if (sf2 && fluid_sfont_get_preset(sf2, bank, prog) != nullptr) {
                fluid_synth_program_select(ctx->targetSynth, ch, engine->sfontIdFallback, bank, prog);
            }
        }
    }
    }

    return fluid_synth_handle_midi_event(ctx->targetSynth, event);
}

static void applyEffectiveVolumes(MidiEngine* engine) {
    if (!engine || !engine->synth) return;
    for (int ch = 0; ch < 16; ++ch) {
        int vol = engine->isChannelEffectivelyMuted(ch) ? 0 : engine->channelVol[ch].load();
        fluid_synth_cc(engine->synth, ch, 7, vol);
    }
}

extern "C" {

JNIEXPORT jboolean JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeInit(JNIEnv*, jobject) {
    if (gEngine) return JNI_TRUE;
    gEngine = new MidiEngine();
    std::lock_guard<std::mutex> lock(gEngine->engineMutex);

    gEngine->settings = new_fluid_settings();
    fluid_settings_setstr(gEngine->settings, "audio.driver", "oboe");
    fluid_settings_setstr(gEngine->settings, "audio.oboe.performance-mode", "LowLatency");
    fluid_settings_setnum(gEngine->settings, "synth.sample-rate", 48000.0);
    fluid_settings_setnum(gEngine->settings, "synth.gain", 0.65);
    fluid_settings_setint(gEngine->settings, "synth.polyphony", 128);
    // Wajib untuk SF2 ukuran besar (>200MB - 1GB+): muat sampel hanya saat instrumen dipakai
    fluid_settings_setint(gEngine->settings, "synth.dynamic-sample-loading", 1);
    fluid_settings_setint(gEngine->settings, "synth.lock-memory", 0);

    gEngine->synth = new_fluid_synth(gEngine->settings);
    if (!gEngine->synth) {
        LOGE("Gagal membuat fluid_synth");
        return JNI_FALSE;
    }

    gEngine->liveCtx = {gEngine, gEngine->synth, true};

    gEngine->adriver = new_fluid_audio_driver(gEngine->settings, gEngine->synth);
    if (!gEngine->adriver) {
        LOGI("Oboe gagal, mencoba fallback ke OpenSLES...");
        fluid_settings_setstr(gEngine->settings, "audio.driver", "opensles");
        gEngine->adriver = new_fluid_audio_driver(gEngine->settings, gEngine->synth);
        if (!gEngine->adriver) {
            LOGE("Gagal membuat audio driver Android");
            return JNI_FALSE;
        }
    }
    return JNI_TRUE;
}

JNIEXPORT jboolean JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeLoadSoundFont(JNIEnv* env, jobject, jstring jPath) {
    if (!gEngine || !gEngine->synth) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(gEngine->engineMutex);

    const char* path = env->GetStringUTFChars(jPath, nullptr);
    if (gEngine->sfontId != FLUID_FAILED) {
        fluid_synth_sfunload(gEngine->synth, gEngine->sfontId, 1);
        gEngine->sfontId = FLUID_FAILED;
    }

    gEngine->sfontId = fluid_synth_sfload(gEngine->synth, path, 1);
    env->ReleaseStringUTFChars(jPath, path);

    return (gEngine->sfontId != FLUID_FAILED) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT jboolean JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeLoadMidi(JNIEnv* env, jobject, jstring jPath) {
    if (!gEngine || !gEngine->synth) return JNI_FALSE;
    std::lock_guard<std::mutex> lock(gEngine->engineMutex);

    if (gEngine->player) {
        fluid_player_stop(gEngine->player);
        for (int ch = 0; ch < 16; ++ch) fluid_synth_all_notes_off(gEngine->synth, ch);
        delete_fluid_player(gEngine->player);
        gEngine->player = nullptr;
    }

    fluid_synth_system_reset(gEngine->synth);
    gEngine->resetChannels(false);

    gEngine->player = new_fluid_player(gEngine->synth);
    fluid_player_set_playback_callback(gEngine->player, handleMidiEventCtx, &gEngine->liveCtx);

    const char* path = env->GetStringUTFChars(jPath, nullptr);
    int res = fluid_player_add(gEngine->player, path);
    env->ReleaseStringUTFChars(jPath, path);

    return (res == FLUID_OK) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativePlay(JNIEnv*, jobject) {
    if (!gEngine || !gEngine->player) return;
    fluid_player_play(gEngine->player);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativePause(JNIEnv*, jobject) {
    if (!gEngine || !gEngine->player) return;
    fluid_player_stop(gEngine->player);
    for (int ch = 0; ch < 16; ++ch) fluid_synth_all_notes_off(gEngine->synth, ch);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeStop(JNIEnv*, jobject) {
    if (!gEngine || !gEngine->player) return;
    fluid_player_stop(gEngine->player);
    fluid_player_seek(gEngine->player, 0);
    for (int ch = 0; ch < 16; ++ch) fluid_synth_all_sounds_off(gEngine->synth, ch);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSeek(JNIEnv*, jobject, jint ticks) {
    if (!gEngine || !gEngine->player) return;
    for (int ch = 0; ch < 16; ++ch) fluid_synth_all_notes_off(gEngine->synth, ch);
    fluid_player_seek(gEngine->player, ticks);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetBpm(JNIEnv*, jobject, jdouble bpm) {
    if (!gEngine || !gEngine->player) return;
    if (bpm <= 0.0) {
        fluid_player_set_tempo(gEngine->player, FLUID_PLAYER_TEMPO_INTERNAL, 1.0);
    } else {
        fluid_player_set_tempo(gEngine->player, FLUID_PLAYER_TEMPO_EXTERNAL_BPM, bpm);
    }
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetChannelVolume(JNIEnv*, jobject, jint ch, jint vol) {
    if (!gEngine || !gEngine->synth || ch < 0 || ch >= 16) return;
    gEngine->userVolLock[ch].store(true);
    gEngine->channelVol[ch].store(std::clamp(vol, 0, 127));
    int outVol = gEngine->isChannelEffectivelyMuted(ch) ? 0 : gEngine->channelVol[ch].load();
    fluid_synth_cc(gEngine->synth, ch, 7, outVol);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetChannelPan(JNIEnv*, jobject, jint ch, jint pan) {
    if (!gEngine || !gEngine->synth || ch < 0 || ch >= 16) return;
    gEngine->userPanLock[ch].store(true);
    int clamped = std::clamp(pan, 0, 127);
    gEngine->channelPan[ch].store(clamped);
    fluid_synth_cc(gEngine->synth, ch, 10, clamped);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetChannelChorus(JNIEnv*, jobject, jint ch, jint chorus) {
    if (!gEngine || !gEngine->synth || ch < 0 || ch >= 16) return;
    gEngine->userChorusLock[ch].store(true);
    int clamped = std::clamp(chorus, 0, 127);
    gEngine->channelChorus[ch].store(clamped);
    fluid_synth_cc(gEngine->synth, ch, 93, clamped);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetChannelMute(JNIEnv*, jobject, jint ch, jboolean mute) {
    if (!gEngine || ch < 0 || ch >= 16) return;
    gEngine->channelMute[ch].store(mute);
    applyEffectiveVolumes(gEngine);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetChannelSolo(JNIEnv*, jobject, jint ch, jboolean solo) {
    if (!gEngine || ch < 0 || ch >= 16) return;
    gEngine->channelSolo[ch].store(solo);
    applyEffectiveVolumes(gEngine);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetVelocityCurve(JNIEnv*, jobject, jint curveId) {
    if (!gEngine) return;
    gEngine->globalVelocityCurve.store(curveId);
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetChannelVelScale(JNIEnv*, jobject, jint ch, jint scalePercent) {
    if (!gEngine || ch < 0 || ch >= 16) return;
    gEngine->channelVelScale[ch].store(std::clamp(scalePercent, 50, 150));
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeSetTranspose(JNIEnv*, jobject, jint semitones) {
    if (!gEngine) return;
    int clamped = std::clamp(static_cast<int>(semitones), -24, 24);
    gEngine->transposeSemitones.store(clamped);
    if (gEngine->synth) {
        for (int ch = 0; ch < 16; ++ch) {
            if (ch != 9) {
                fluid_synth_all_notes_off(gEngine->synth, ch);
            }
        }
    }
}

JNIEXPORT jint JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeGetTranspose(JNIEnv*, jobject) {
    if (!gEngine) return 0;
    return gEngine->transposeSemitones.load();
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeResetMixerLocks(JNIEnv*, jobject) {
    if (!gEngine || !gEngine->synth) return;
    gEngine->resetChannels(true);
    gEngine->transposeSemitones.store(0);
    applyEffectiveVolumes(gEngine);
    for (int ch = 0; ch < 16; ++ch) {
        fluid_synth_cc(gEngine->synth, ch, 10, 64);
        fluid_synth_cc(gEngine->synth, ch, 93, 0);
    }
}

JNIEXPORT jintArray JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeGetSnapshot(JNIEnv* env, jobject) {
    jint buf[85] = {0};
    if (gEngine && gEngine->player) {
        buf[0] = (fluid_player_get_status(gEngine->player) == FLUID_PLAYER_PLAYING) ? 1 : 0;
        buf[1] = fluid_player_get_current_tick(gEngine->player);
        buf[2] = fluid_player_get_total_ticks(gEngine->player);
        buf[3] = fluid_player_get_bpm(gEngine->player);
    }
    if (gEngine) {
        for (int i = 0; i < 16; ++i) {
            int offset = 5 + i * 5;
            buf[offset + 0] = gEngine->channelVol[i].load();
            buf[offset + 1] = gEngine->channelPan[i].load();
            buf[offset + 2] = gEngine->channelProgram[i].load();
            buf[offset + 3] = gEngine->channelActivity[i].exchange(0);
            buf[offset + 4] = gEngine->channelVelScale[i].load();
        }
    }
    jintArray out = env->NewIntArray(85);
    env->SetIntArrayRegion(out, 0, 85, buf);
    return out;
}

JNIEXPORT jint JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeGetExportProgress(JNIEnv*, jobject) {
    return gExportProgress.load();
}

JNIEXPORT void JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeCancelExport(JNIEnv*, jobject) {
    gCancelExport.store(true);
}

JNIEXPORT jboolean JNICALL
Java_com_miharmusik_midiplayer_audio_MidiNativeEngine_nativeExportToMp3(
        JNIEnv* env, jobject,
        jstring jSf2Path, jstring jMidiPath, jstring jOutMp3Path,
        jdouble customBpm, jint bitrateKbps) {

    if (!gEngine) return JNI_FALSE;

    const char* sf2Path = env->GetStringUTFChars(jSf2Path, nullptr);
    const char* midiPath = env->GetStringUTFChars(jMidiPath, nullptr);
    const char* outMp3Path = env->GetStringUTFChars(jOutMp3Path, nullptr);

    gExportProgress.store(0);
    gCancelExport.store(false);

    fluid_settings_t* expSettings = new_fluid_settings();
    fluid_settings_setstr(expSettings, "player.timing-source", "sample");
    fluid_settings_setint(expSettings, "synth.lock-memory", 0);
    fluid_settings_setint(expSettings, "synth.dynamic-sample-loading", 1);
    fluid_settings_setnum(expSettings, "synth.sample-rate", 44100.0);
    fluid_settings_setnum(expSettings, "synth.gain", 0.65);
    fluid_settings_setint(expSettings, "synth.polyphony", 128);

    fluid_synth_t* expSynth = new_fluid_synth(expSettings);
    if (!expSynth || fluid_synth_sfload(expSynth, sf2Path, 1) == FLUID_FAILED) {
        if (expSynth) delete_fluid_synth(expSynth);
        delete_fluid_settings(expSettings);
        env->ReleaseStringUTFChars(jSf2Path, sf2Path);
        env->ReleaseStringUTFChars(jMidiPath, midiPath);
        env->ReleaseStringUTFChars(jOutMp3Path, outMp3Path);
        return JNI_FALSE;
    }

    fluid_player_t* expPlayer = new_fluid_player(expSynth);
    MidiCallbackCtx expCtx{gEngine, expSynth, false};
    fluid_player_set_playback_callback(expPlayer, handleMidiEventCtx, &expCtx);

    if (fluid_player_add(expPlayer, midiPath) != FLUID_OK) {
        delete_fluid_player(expPlayer);
        delete_fluid_synth(expSynth);
        delete_fluid_settings(expSettings);
        env->ReleaseStringUTFChars(jSf2Path, sf2Path);
        env->ReleaseStringUTFChars(jMidiPath, midiPath);
        env->ReleaseStringUTFChars(jOutMp3Path, outMp3Path);
        return JNI_FALSE;
    }

    for (int ch = 0; ch < 16; ++ch) {
        int vol = gEngine->isChannelEffectivelyMuted(ch) ? 0 : gEngine->channelVol[ch].load();
        fluid_synth_cc(expSynth, ch, 7, vol);
        fluid_synth_cc(expSynth, ch, 10, gEngine->channelPan[ch].load());
        fluid_synth_cc(expSynth, ch, 93, gEngine->channelChorus[ch].load());
    }

    if (customBpm > 0.0) {
        fluid_player_set_tempo(expPlayer, FLUID_PLAYER_TEMPO_EXTERNAL_BPM, customBpm);
    }

    fluid_player_play(expPlayer);

    FILE* mp3File = fopen(outMp3Path, "wb");
    if (!mp3File) {
        fluid_player_stop(expPlayer);
        delete_fluid_player(expPlayer);
        delete_fluid_synth(expSynth);
        delete_fluid_settings(expSettings);
        env->ReleaseStringUTFChars(jSf2Path, sf2Path);
        env->ReleaseStringUTFChars(jMidiPath, midiPath);
        env->ReleaseStringUTFChars(jOutMp3Path, outMp3Path);
        return JNI_FALSE;
    }

    lame_t lame = lame_init();
    lame_set_in_samplerate(lame, 44100);
    lame_set_num_channels(lame, 2);
    lame_set_out_samplerate(lame, 44100);
    lame_set_brate(lame, bitrateKbps);
    lame_set_quality(lame, 2);
    lame_init_params(lame);

    const int BLOCK_FRAMES = 1024;
    const int MP3_BUF_SIZE = 16384;
    std::vector<short> pcmBuf(BLOCK_FRAMES * 2);
    std::vector<unsigned char> mp3Buf(MP3_BUF_SIZE);

    while (fluid_player_get_status(expPlayer) == FLUID_PLAYER_PLAYING) {
        if (gCancelExport.load()) break;

        fluid_synth_write_s16(expSynth, BLOCK_FRAMES, pcmBuf.data(), 0, 2, pcmBuf.data(), 1, 2);

        int encoded = lame_encode_buffer_interleaved(
            lame, pcmBuf.data(), BLOCK_FRAMES, mp3Buf.data(), MP3_BUF_SIZE
        );
        if (encoded > 0) fwrite(mp3Buf.data(), 1, encoded, mp3File);

        int total = fluid_player_get_total_ticks(expPlayer);
        int curr = fluid_player_get_current_tick(expPlayer);
        if (total > 0) {
            gExportProgress.store(std::clamp((curr * 95) / total, 0, 95));
        }
    }

    if (!gCancelExport.load()) {
        int tailBlocks = (44100 * 3 / 2) / BLOCK_FRAMES;
        for (int i = 0; i < tailBlocks; ++i) {
            fluid_synth_write_s16(expSynth, BLOCK_FRAMES, pcmBuf.data(), 0, 2, pcmBuf.data(), 1, 2);
            int encoded = lame_encode_buffer_interleaved(
                lame, pcmBuf.data(), BLOCK_FRAMES, mp3Buf.data(), MP3_BUF_SIZE
            );
            if (encoded > 0) fwrite(mp3Buf.data(), 1, encoded, mp3File);
        }
        int flushed = lame_encode_flush(lame, mp3Buf.data(), MP3_BUF_SIZE);
        if (flushed > 0) fwrite(mp3Buf.data(), 1, flushed, mp3File);
        gExportProgress.store(100);
    }

    lame_close(lame);
    fclose(mp3File);
    fluid_player_stop(expPlayer);
    fluid_player_join(expPlayer);
    delete_fluid_player(expPlayer);
    delete_fluid_synth(expSynth);
    delete_fluid_settings(expSettings);

    env->ReleaseStringUTFChars(jSf2Path, sf2Path);
    env->ReleaseStringUTFChars(jMidiPath, midiPath);
    env->ReleaseStringUTFChars(jOutMp3Path, outMp3Path);

    return gCancelExport.load() ? JNI_FALSE : JNI_TRUE;
}

} // extern "C"
