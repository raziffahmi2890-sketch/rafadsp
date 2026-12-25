#include <jni.h>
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
        engine->setLimiterEnabled(enabled);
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

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetLimiterGainReductionDb(JNIEnv *env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (engine) {
        return engine->getLimiterGainReductionDb();
    }
    return 0.0f;
}

JNIEXPORT jobjectArray JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetAvailablePresets(JNIEnv *env, jobject thiz, jlong handle) {
    auto* engine = reinterpret_cast<DspEngine*>(handle);
    if (!engine) return nullptr;

    std::vector<std::string> presets = engine->getAvailablePresets();
    jclass stringClass = env->FindClass("java/lang/String");
    jobjectArray result = env->NewObjectArray(presets.size(), stringClass, env->NewStringUTF(""));

    for (size_t i = 0; i < presets.size(); ++i) {
        jstring str = env->NewStringUTF(presets[i].c_str());
        env->SetObjectArrayElement(result, i, str);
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
    if (!engine) return;

    jfloat* lPtr = env->GetFloatArrayElements(left, nullptr);
    jfloat* rPtr = env->GetFloatArrayElements(right, nullptr);

    if (lPtr && rPtr) {
        engine->processBuffer(lPtr, rPtr, numFrames);
        env->ReleaseFloatArrayElements(left, lPtr, 0);
        env->ReleaseFloatArrayElements(right, rPtr, 0);
    }
}

}
