#include <jni.h>
#include <algorithm>
#include <string>
#include <vector>
#include "dsp_engine.hpp"

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeCreateEngine(JNIEnv *env, jobject thiz) {
    auto* engine = new DspEngine();
    return reinterpret_cast<jlong>(engine);
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeDestroyEngine(JNIEnv *env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        delete engine;
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetSampleRate(JNIEnv *env, jobject thiz, jlong handle, jfloat sampleRate) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setSampleRate(sampleRate);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetNumBands(JNIEnv *env, jobject thiz, jlong handle, jint numBands) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setNumBands(numBands);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetBandParameters(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex, jint type, jfloat freq, jfloat q, jfloat gainDb, jboolean enabled) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setBandParameters(bandIndex, static_cast<FilterType>(type), freq, q, gainDb, enabled);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetBandFreq(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex, jfloat freq) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setBandFreq(bandIndex, freq);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetBandGain(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex, jfloat gainDb) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setBandGain(bandIndex, gainDb);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetBandQ(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex, jfloat q) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setBandQ(bandIndex, q);
    }
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetBandFreq(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        return engine->getBandFreq(bandIndex);
    }
    return 1000.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetBandGain(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        return engine->getBandGain(bandIndex);
    }
    return 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetBandQ(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        return engine->getBandQ(bandIndex);
    }
    return 1.414f;
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetPreamp(JNIEnv *env, jobject thiz, jlong handle, jfloat gainDb) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setPreamp(gainDb);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetLimiterEnabled(JNIEnv *env, jobject thiz, jlong handle, jboolean enabled) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setLimiterEnabled(enabled == JNI_TRUE);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetLimiterThreshold(JNIEnv *env, jobject thiz, jlong handle, jfloat thresholdDb) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setLimiterThreshold(thresholdDb);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetLimiterRelease(JNIEnv *env, jobject thiz, jlong handle, jfloat releaseMs) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setLimiterRelease(releaseMs);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetLimiterCeiling(JNIEnv *env, jobject thiz, jlong handle, jfloat ceilingDb) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        engine->setLimiterCeiling(ceilingDb);
    }
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetLimiterGainReductionDb(JNIEnv *env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        return engine->getLimiterGainReductionDb();
    }
    return 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetOutputLevelLeftDb(JNIEnv *env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        return engine->getOutputLevelLeftDb();
    }
    return -120.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetOutputLevelRightDb(JNIEnv *env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        return engine->getOutputLevelRightDb();
    }
    return -120.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetOutputLevelLufsDb(JNIEnv *env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        return engine->getOutputLevelLufsDb();
    }
    return -120.0f;
}

JNIEXPORT jobjectArray JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetAvailablePresets(JNIEnv *env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine) return nullptr;

    const std::vector<std::string> presets = engine->getAvailablePresets();
    jclass stringClass = env->FindClass("java/lang/String");
    if (!stringClass) return nullptr;
    jstring empty = env->NewStringUTF("");
    jobjectArray result = env->NewObjectArray(static_cast<jsize>(presets.size()), stringClass, empty);
    env->DeleteLocalRef(empty);
    if (!result) return nullptr;

    for (size_t i = 0; i < presets.size(); ++i) {
        jstring str = env->NewStringUTF(presets[i].c_str());
        env->SetObjectArrayElement(result, static_cast<jsize>(i), str);
        env->DeleteLocalRef(str);
    }
    return result;
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeLoadPreset(JNIEnv *env, jobject thiz, jlong handle, jstring presetName) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine || !presetName) return;

    const char* nameChars = env->GetStringUTFChars(presetName, nullptr);
    if (nameChars) {
        engine->loadPreset(std::string(nameChars));
        env->ReleaseStringUTFChars(presetName, nameChars);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeProcessBuffer(JNIEnv *env, jobject thiz, jlong handle, jfloatArray left, jfloatArray right, jint numFrames) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine || !left || !right || numFrames <= 0) return;

    const jsize leftLength = env->GetArrayLength(left);
    const jsize rightLength = env->GetArrayLength(right);
    const jint frames = std::min(numFrames, std::min(leftLength, rightLength));
    if (frames <= 0) return;

    jfloat* lPtr = env->GetFloatArrayElements(left, nullptr);
    jfloat* rPtr = env->GetFloatArrayElements(right, nullptr);

    if (lPtr && rPtr) {
        engine->processBuffer(lPtr, rPtr, frames);
    }
    if (lPtr) {
        env->ReleaseFloatArrayElements(left, lPtr, 0);
    }
    if (rPtr) {
        env->ReleaseFloatArrayElements(right, rPtr, 0);
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeProcessDirect(JNIEnv *env, jobject thiz,
                                                                       jlong handle, jobject left,
                                                                       jobject right, jint numFrames) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine || !left || !right || numFrames <= 0) return;

    // Direct buffers are allocated once on the Kotlin side so the audio thread
    // performs zero JNI array copies/allocations per callback.
    const jlong leftCapacity = env->GetDirectBufferCapacity(left);
    const jlong rightCapacity = env->GetDirectBufferCapacity(right);
    if (leftCapacity < 0 || rightCapacity < 0) return;

    auto* leftPtr = static_cast<float*>(env->GetDirectBufferAddress(left));
    auto* rightPtr = static_cast<float*>(env->GetDirectBufferAddress(right));
    if (!leftPtr || !rightPtr) return;

    const jlong maxFrames = std::min(leftCapacity / static_cast<jlong>(sizeof(float)),
                                     rightCapacity / static_cast<jlong>(sizeof(float)));
    const jint frames = static_cast<jint>(std::min<jlong>(numFrames, maxFrames));
    if (frames <= 0) return;

    engine->processBuffer(leftPtr, rightPtr, frames);
}

}
