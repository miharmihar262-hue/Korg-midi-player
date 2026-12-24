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
        } else if (type == 0xC0 && ctx->updateMeter) {
            engine->channelProgram[ch].store(fluid_midi_event_get_program(event));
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
    
