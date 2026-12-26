#include "dsp_engine.hpp"
#include <algorithm>
#include <cmath>

namespace {

float clampFinite(float value, float minValue, float maxValue, float fallback) {
    if (!std::isfinite(value)) return fallback;
    return std::clamp(value, minValue, maxValue);
}

} // namespace

BiquadFilter::BiquadFilter() : b0(1.0f), b1(0.0f), b2(0.0f), a1(0.0f), a2(0.0f),
                               x1(0.0f), x2(0.0f), y1(0.0f), y2(0.0f) {}

void BiquadFilter::reset() {
    x1 = x2 = y1 = y2 = 0.0f;
}

void BiquadFilter::setParameters(FilterType type, float cutoffFreq, float q, float gainDb, float sampleRate) {
    auto setIdentity = [this]() {
        b0 = 1.0f;
        b1 = b2 = a1 = a2 = 0.0f;
    };

    if (!std::isfinite(sampleRate) || sampleRate <= 0.0f) sampleRate = 44100.0f;
    const float maxCutoff = std::max(20.0f, sampleRate * 0.45f);
    cutoffFreq = clampFinite(cutoffFreq, 20.0f, maxCutoff, 1000.0f);
    q = clampFinite(q, 0.1f, 30.0f, 1.0f);
    gainDb = clampFinite(gainDb, -24.0f, 24.0f, 0.0f);

    float w0 = 2.0f * M_PI * cutoffFreq / sampleRate;
    float alpha = sinf(w0) / (2.0f * q);
    float A = powf(10.0f, gainDb / 40.0f);
    float cosW0 = cosf(w0);

    float a0 = 1.0f;

    switch (type) {
        case PEAK: {
            b0 = 1.0f + alpha * A;
            b1 = -2.0f * cosW0;
            b2 = 1.0f - alpha * A;
            a0 = 1.0f + alpha / A;
            a1 = -2.0f * cosW0;
            a2 = 1.0f - alpha / A;
            break;
        }
        case LOW_SHELF: {
            float sqrtA = sqrtf(A);
            b0 = A * ((A + 1.0f) - (A - 1.0f) * cosW0 + 2.0f * sqrtA * alpha);
            b1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosW0);
            b2 = A * ((A + 1.0f) - (A - 1.0f) * cosW0 - 2.0f * sqrtA * alpha);
            a0 = (A + 1.0f) + (A - 1.0f) * cosW0 + 2.0f * sqrtA * alpha;
            a1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cosW0);
            a2 = (A + 1.0f) + (A - 1.0f) * cosW0 - 2.0f * sqrtA * alpha;
            break;
        }
        case HIGH_SHELF: {
            float sqrtA = sqrtf(A);
            b0 = A * ((A + 1.0f) + (A - 1.0f) * cosW0 + 2.0f * sqrtA * alpha);
            b1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosW0);
            b2 = A * ((A + 1.0f) + (A - 1.0f) * cosW0 - 2.0f * sqrtA * alpha);
            a0 = (A + 1.0f) - (A - 1.0f) * cosW0 + 2.0f * sqrtA * alpha;
            a1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cosW0);
            a2 = (A + 1.0f) - (A - 1.0f) * cosW0 - 2.0f * sqrtA * alpha;
            break;
        }
        case LOW_PASS: {
            b0 = (1.0f - cosW0) / 2.0f;
            b1 = 1.0f - cosW0;
            b2 = (1.0f - cosW0) / 2.0f;
            a0 = 1.0f + alpha;
            a1 = -2.0f * cosW0;
            a2 = 1.0f - alpha;
            break;
        }
        case HIGH_PASS: {
            b0 = (1.0f + cosW0) / 2.0f;
            b1 = -(1.0f + cosW0);
            b2 = (1.0f + cosW0) / 2.0f;
            a0 = 1.0f + alpha;
            a1 = -2.0f * cosW0;
            a2 = 1.0f - alpha;
            break;
        }
        default: {
            setIdentity();
            return;
        }
    }

    if (!std::isfinite(a0) || std::fabs(a0) < 1e-12f) {
        setIdentity();
        return;
    }

    b0 /= a0;
    b1 /= a0;
    b2 /= a0;
    a1 /= a0;
    a2 /= a0;

    if (!std::isfinite(b0) || !std::isfinite(b1) || !std::isfinite(b2) ||
        !std::isfinite(a1) || !std::isfinite(a2)) {
        setIdentity();
    }
}

float BiquadFilter::process(float sample) {
    if (!std::isfinite(sample)) sample = 0.0f;
    float result = b0 * sample + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
    if (!std::isfinite(result)) {
        x1 = x2 = y1 = y2 = 0.0f;
        return 0.0f;
    }
    x2 = x1;
    x1 = sample;
    y2 = y1;
    y1 = result;
    return result;
}

// Limiter implementation
Limiter::Limiter() : thresholdDb(-0.5f), thresholdLinear(powf(10.0f, -0.5f / 20.0f)),
                     releaseCoeff(expf(-1.0f / (44100.0f * 0.05f))), envelope(0.0f), latestGainReductionDb(0.0f) {}

void Limiter::setParameters(float tDb, float releaseMs, float sampleRate) {
    thresholdDb = clampFinite(tDb, -60.0f, 0.0f, -0.5f);
    thresholdLinear = powf(10.0f, thresholdDb / 20.0f);
    if (!std::isfinite(thresholdLinear) || thresholdLinear < 0.0f) {
        thresholdLinear = 0.001f;
    }

    if (!std::isfinite(sampleRate) || sampleRate <= 0.0f) sampleRate = 44100.0f;
    releaseMs = clampFinite(releaseMs, 1.0f, 5000.0f, 50.0f);
    float releaseSec = releaseMs / 1000.0f;
    releaseCoeff = expf(-1.0f / (sampleRate * releaseSec));
    releaseCoeff = clampFinite(releaseCoeff, 0.0f, 0.999999f, 0.0f);
}

void Limiter::reset() {
    envelope = 0.0f;
    latestGainReductionDb.store(0.0f);
}

void Limiter::process(float* leftChannel, float* rightChannel, int numFrames) {
    if (!leftChannel || !rightChannel || numFrames <= 0) return;

    float maxGrLinear = 1.0f;
    for (int i = 0; i < numFrames; ++i) {
        float l = leftChannel[i];
        float r = rightChannel[i];
        if (!std::isfinite(l)) l = 0.0f;
        if (!std::isfinite(r)) r = 0.0f;

        float peak = fmaxf(fabsf(l), fabsf(r));

        if (!std::isfinite(envelope)) envelope = 0.0f;
        if (peak > envelope) {
            envelope = peak; // instant attack
        } else {
            envelope = peak + releaseCoeff * (envelope - peak);
        }
        if (!std::isfinite(envelope)) envelope = 0.0f;

        float targetGain = 1.0f;
        if (envelope > thresholdLinear && envelope > 0.0f) {
            targetGain = thresholdLinear / envelope;
            if (!std::isfinite(targetGain)) targetGain = 1.0f;
        }

        if (targetGain < maxGrLinear) {
            maxGrLinear = targetGain;
        }

        float outL = l * targetGain;
        float outR = r * targetGain;
        leftChannel[i] = std::isfinite(outL) ? outL : 0.0f;
        rightChannel[i] = std::isfinite(outR) ? outR : 0.0f;
    }

    if (maxGrLinear < 1.0f && maxGrLinear > 0.0f) {
        float grDb = 20.0f * log10f(maxGrLinear);
        latestGainReductionDb.store(std::isfinite(grDb) ? grDb : 0.0f);
    } else {
        latestGainReductionDb.store(0.0f);
    }
}

// DspEngine implementation
DspEngine::DspEngine() : sampleRate(44100.0f), preampMultiplier(1.0f), limiterEnabled(true),
                         limiterThresholdDb(-0.5f), limiterReleaseMs(50.0f) {
    setNumBands(10);
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
    initPresets();
}

void DspEngine::setSampleRate(float sr) {
    std::lock_guard<std::mutex> lock(mutex);
    sampleRate = clampFinite(sr, 8000.0f, 384000.0f, 44100.0f);
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
    updateFilters();
}

void DspEngine::setNumBands(int numBands) {
    std::lock_guard<std::mutex> lock(mutex);
    const int count = std::clamp(numBands, 1, 32);

    // Bangun vektor baru lebih dulu agar jika alokasi gagal, engine lama tetap utuh.
    std::vector<FilterParameters> newParams(static_cast<size_t>(count));
    std::vector<BiquadFilter> newLeft(static_cast<size_t>(count));
    std::vector<BiquadFilter> newRight(static_cast<size_t>(count));

    const float defaultFreqs[10] = {31.5f, 63.0f, 125.0f, 250.0f, 500.0f, 1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f};
    for (int i = 0; i < count; ++i) {
        FilterType fType = PEAK;
        if (i == 0) {
            fType = LOW_SHELF;
        } else if (i == count - 1) {
            fType = HIGH_SHELF;
        }
        newParams[i] = {fType, i < 10 ? defaultFreqs[i] : 1000.0f * (i + 1), 1.414f, 0.0f, true};
    }

    bandParams.swap(newParams);
    leftFilters.swap(newLeft);
    rightFilters.swap(newRight);
    updateFilters();
}

void DspEngine::setBandParameters(int bandIndex, FilterType type, float freq, float q, float gainDb, bool enabled) {
    std::lock_guard<std::mutex> lock(mutex);
    const int typeValue = static_cast<int>(type);
    if (typeValue < PEAK || typeValue > HIGH_PASS) return;
    if (bandIndex < 0 ||
        static_cast<size_t>(bandIndex) >= bandParams.size() ||
        static_cast<size_t>(bandIndex) >= leftFilters.size() ||
        static_cast<size_t>(bandIndex) >= rightFilters.size()) {
        return;
    }

    float safeFreq = clampFinite(freq, 20.0f, 20000.0f, 1000.0f);
    float safeQ = clampFinite(q, 0.1f, 30.0f, 1.414f);
    float safeGain = clampFinite(gainDb, -24.0f, 24.0f, 0.0f);

    bandParams[bandIndex] = {type, safeFreq, safeQ, safeGain, enabled};
    leftFilters[bandIndex].setParameters(type, safeFreq, safeQ, enabled ? safeGain : 0.0f, sampleRate);
    rightFilters[bandIndex].setParameters(type, safeFreq, safeQ, enabled ? safeGain : 0.0f, sampleRate);
}

void DspEngine::setBandFreq(int bandIndex, float freq) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex < 0 ||
        static_cast<size_t>(bandIndex) >= bandParams.size() ||
        static_cast<size_t>(bandIndex) >= leftFilters.size() ||
        static_cast<size_t>(bandIndex) >= rightFilters.size()) {
        return;
    }
    auto& p = bandParams[bandIndex];
    p.frequency = clampFinite(freq, 20.0f, 20000.0f, p.frequency);
    leftFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
    rightFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
}

void DspEngine::setBandGain(int bandIndex, float gainDb) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex < 0 ||
        static_cast<size_t>(bandIndex) >= bandParams.size() ||
        static_cast<size_t>(bandIndex) >= leftFilters.size() ||
        static_cast<size_t>(bandIndex) >= rightFilters.size()) {
        return;
    }
    auto& p = bandParams[bandIndex];
    p.gainDb = clampFinite(gainDb, -24.0f, 24.0f, p.gainDb);
    leftFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
    rightFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
}

void DspEngine::setBandQ(int bandIndex, float q) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex < 0 ||
        static_cast<size_t>(bandIndex) >= bandParams.size() ||
        static_cast<size_t>(bandIndex) >= leftFilters.size() ||
        static_cast<size_t>(bandIndex) >= rightFilters.size()) {
        return;
    }
    auto& p = bandParams[bandIndex];
    p.q = clampFinite(q, 0.1f, 30.0f, p.q);
    leftFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
    rightFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
}

float DspEngine::getBandFreq(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && static_cast<size_t>(bandIndex) < bandParams.size()) {
        return bandParams[bandIndex].frequency;
    }
    return 1000.0f;
}

float DspEngine::getBandGain(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && static_cast<size_t>(bandIndex) < bandParams.size()) {
        return bandParams[bandIndex].gainDb;
    }
    return 0.0f;
}

float DspEngine::getBandQ(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && static_cast<size_t>(bandIndex) < bandParams.size()) {
        return bandParams[bandIndex].q;
    }
    return 1.414f;
}

void DspEngine::setPreamp(float gainDb) {
    std::lock_guard<std::mutex> lock(mutex);
    gainDb = clampFinite(gainDb, -60.0f, 60.0f, 0.0f);
    float multiplier = powf(10.0f, gainDb / 20.0f);
    preampMultiplier = std::isfinite(multiplier) ? multiplier : 1.0f;
}

void DspEngine::setLimiterEnabled(bool enabled) {
    std::lock_guard<std::mutex> lock(mutex);
    limiterEnabled = enabled;
    if (!enabled) {
        limiter.reset();
    }
}

void DspEngine::setLimiterThreshold(float thresholdDb) {
    std::lock_guard<std::mutex> lock(mutex);
    limiterThresholdDb = clampFinite(thresholdDb, -60.0f, 0.0f, -0.5f);
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
}

void DspEngine::setLimiterRelease(float releaseMs) {
    std::lock_guard<std::mutex> lock(mutex);
    limiterReleaseMs = clampFinite(releaseMs, 1.0f, 5000.0f, 50.0f);
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
}

float DspEngine::getLimiterGainReductionDb() const {
    return limiter.getLatestGainReductionDb();
}

void DspEngine::updateFilters() {
    const size_t count = std::min({bandParams.size(), leftFilters.size(), rightFilters.size()});
    for (size_t i = 0; i < count; ++i) {
        auto& p = bandParams[i];
        leftFilters[i].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
        rightFilters[i].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
    }
}

void DspEngine::initPresets() {
    presets = {
        {"Flat", 0.0f, {0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {"Bass Boost", 0.0f, {5.5f, 4.5f, 2.5f, 0.0f, -1.0f, 0.0f, 0.0f, 1.0f, 2.0f, 3.0f}},
        {"Electronic / Horeg", 2.0f, {8.5f, 7.0f, 4.5f, 1.0f, -2.0f, 1.5f, 3.0f, 5.0f, 6.5f, 7.5f}},
        {"Rock / Pop", 1.0f, {4.0f, 3.0f, 1.5f, -1.0f, -2.0f, 1.0f, 2.5f, 4.0f, 4.5f, 5.0f}},
        {"Vocal / Acoustic", 0.0f, {-2.0f, -1.0f, 1.0f, 3.5f, 4.5f, 4.0f, 2.0f, 0.5f, -1.0f, -2.0f}},
        {"Classical", 0.0f, {3.0f, 2.0f, 1.0f, 0.0f, 0.0f, 0.0f, -1.0f, 1.0f, 2.0f, 3.0f}}
    };
}

std::vector<std::string> DspEngine::getAvailablePresets() const {
    std::vector<std::string> names;
    names.reserve(presets.size());
    for (const auto& p : presets) {
        names.push_back(p.name);
    }
    return names;
}

void DspEngine::loadPreset(const std::string& presetName) {
    std::lock_guard<std::mutex> lock(mutex);
    for (const auto& p : presets) {
        if (p.name == presetName) {
            float multiplier = powf(10.0f, p.preampDb / 20.0f);
            preampMultiplier = std::isfinite(multiplier) ? multiplier : 1.0f;
            const size_t count = std::min(p.bandGains.size(), bandParams.size());
            for (size_t i = 0; i < count; ++i) {
                bandParams[i].gainDb = clampFinite(p.bandGains[i], -24.0f, 24.0f, 0.0f);
                bandParams[i].enabled = true;
            }
            updateFilters();
            break;
        }
    }
}

void DspEngine::processBuffer(float* leftChannel, float* rightChannel, int numFrames) {
    if (!leftChannel || !rightChannel || numFrames <= 0) return;

    std::lock_guard<std::mutex> lock(mutex);
    const size_t bandCount = std::min({bandParams.size(), leftFilters.size(), rightFilters.size()});
    const float preamp = std::isfinite(preampMultiplier) ? preampMultiplier : 1.0f;

    for (int i = 0; i < numFrames; ++i) {
        float l = leftChannel[i];
        float r = rightChannel[i];
        if (!std::isfinite(l)) l = 0.0f;
        if (!std::isfinite(r)) r = 0.0f;

        l *= preamp;
        r *= preamp;
        if (!std::isfinite(l)) l = 0.0f;
        if (!std::isfinite(r)) r = 0.0f;

        for (size_t b = 0; b < bandCount; ++b) {
            if (bandParams[b].enabled) {
                l = leftFilters[b].process(l);
                r = rightFilters[b].process(r);
            }
        }

        leftChannel[i] = l;
        rightChannel[i] = r;
    }

    if (limiterEnabled) {
        limiter.process(leftChannel, rightChannel, numFrames);
    } else {
        limiter.reset();
    }
}
