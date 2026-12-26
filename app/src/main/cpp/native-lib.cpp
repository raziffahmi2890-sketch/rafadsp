#include <jni.h>
#include <algorithm>
#include <new>
#include <string>
#include <vector>
#include "dsp_engine.hpp"

namespace {

DspEngine* engineFrom(jlong handle) {
    if (handle == 0) return nullptr;
    return reinterpret_cast<DspEngine*>(handle);
}

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeCreateEngine(JNIEnv *env, jobject thiz) {
    try {
        auto* engine = new (std::nothrow) DspEngine();
        return reinterpret_cast<jlong>(engine);
    } catch (...) {
        return 0;
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeDestroyEngine(JNIEnv *env, jobject thiz, jlong handle) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            delete engine;
        }
    } catch (...) {
        // Jangan biarkan exception C++ melintasi batas JNI.
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetSampleRate(JNIEnv *env, jobject thiz, jlong handle, jfloat sampleRate) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setSampleRate(sampleRate);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetNumBands(JNIEnv *env, jobject thiz, jlong handle, jint numBands) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setNumBands(numBands);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetBandParameters(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex, jint type, jfloat freq, jfloat q, jfloat gainDb, jboolean enabled) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setBandParameters(bandIndex, static_cast<FilterType>(type), freq, q, gainDb, enabled);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetBandFreq(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex, jfloat freq) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setBandFreq(bandIndex, freq);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetBandGain(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex, jfloat gainDb) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setBandGain(bandIndex, gainDb);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetBandQ(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex, jfloat q) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setBandQ(bandIndex, q);
        }
    } catch (...) {
    }
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetBandFreq(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            return engine->getBandFreq(bandIndex);
        }
    } catch (...) {
    }
    return 1000.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetBandGain(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            return engine->getBandGain(bandIndex);
        }
    } catch (...) {
    }
    return 0.0f;
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetBandQ(JNIEnv *env, jobject thiz, jlong handle, jint bandIndex) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            return engine->getBandQ(bandIndex);
        }
    } catch (...) {
    }
    return 1.414f;
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetPreamp(JNIEnv *env, jobject thiz, jlong handle, jfloat gainDb) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setPreamp(gainDb);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetLimiterEnabled(JNIEnv *env, jobject thiz, jlong handle, jboolean enabled) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setLimiterEnabled(enabled);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetLimiterThreshold(JNIEnv *env, jobject thiz, jlong handle, jfloat thresholdDb) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setLimiterThreshold(thresholdDb);
        }
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeSetLimiterRelease(JNIEnv *env, jobject thiz, jlong handle, jfloat releaseMs) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            engine->setLimiterRelease(releaseMs);
        }
    } catch (...) {
    }
}

JNIEXPORT jfloat JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetLimiterGainReductionDb(JNIEnv *env, jobject thiz, jlong handle) {
    try {
        auto* engine = engineFrom(handle);
        if (engine) {
            return engine->getLimiterGainReductionDb();
        }
    } catch (...) {
    }
    return 0.0f;
}

JNIEXPORT jobjectArray JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeGetAvailablePresets(JNIEnv *env, jobject thiz, jlong handle) {
    try {
        auto* engine = engineFrom(handle);
        if (!engine) return nullptr;

        std::vector<std::string> presets = engine->getAvailablePresets();
        jclass stringClass = env->FindClass("java/lang/String");
        if (!stringClass) return nullptr;

        jstring empty = env->NewStringUTF("");
        if (!empty) {
            env->DeleteLocalRef(stringClass);
            return nullptr;
        }
        jobjectArray result = env->NewObjectArray(static_cast<jsize>(presets.size()), stringClass, empty);
        env->DeleteLocalRef(empty);
        env->DeleteLocalRef(stringClass);
        if (!result) return nullptr;

        for (size_t i = 0; i < presets.size(); ++i) {
            jstring str = env->NewStringUTF(presets[i].c_str());
            if (!str) return result;
            env->SetObjectArrayElement(result, static_cast<jsize>(i), str);
            env->DeleteLocalRef(str);
        }
        return result;
    } catch (...) {
        return nullptr;
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeLoadPreset(JNIEnv *env, jobject thiz, jlong handle, jstring presetName) {
    try {
        auto* engine = engineFrom(handle);
        if (!engine || !presetName) return;

        const char* nameChars = env->GetStringUTFChars(presetName, nullptr);
        if (!nameChars) return;
        try {
            engine->loadPreset(std::string(nameChars));
        } catch (...) {
        }
        env->ReleaseStringUTFChars(presetName, nameChars);
    } catch (...) {
    }
}

JNIEXPORT void JNICALL
Java_com_rafaaudio_rafadsp_audio_DspEngineNative_nativeProcessBuffer(JNIEnv *env, jobject thiz, jlong handle, jfloatArray left, jfloatArray right, jint numFrames) {
    try {
        auto* engine = engineFrom(handle);
        if (!engine || !left || !right || numFrames <= 0) return;

        const jsize leftLength = env->GetArrayLength(left);
        const jsize rightLength = env->GetArrayLength(right);
        const jint frames = std::min({numFrames, leftLength, rightLength});
        if (frames <= 0) return;

        jfloat* lPtr = env->GetFloatArrayElements(left, nullptr);
        if (!lPtr) return;
        jfloat* rPtr = env->GetFloatArrayElements(right, nullptr);
        if (!rPtr) {
            env->ReleaseFloatArrayElements(left, lPtr, JNI_ABORT);
            return;
        }

        try {
            engine->processBuffer(lPtr, rPtr, frames);
        } catch (...) {
        }

        env->ReleaseFloatArrayElements(left, lPtr, 0);
        env->ReleaseFloatArrayElements(right, rPtr, 0);
    } catch (...) {
    }
}

}
