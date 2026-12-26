#include "dsp_engine.hpp"
#include <algorithm>

namespace {
constexpr float kDefaultSampleRate = 44100.0f;
constexpr int kMaxBands = 64;

float sanitizeFloat(float value, float fallback, float minValue, float maxValue) {
    if (!std::isfinite(value)) value = fallback;
    if (value < minValue) value = minValue;
    if (value > maxValue) value = maxValue;
    return value;
}

float sanitizeSampleRate(float sampleRate) {
    if (!std::isfinite(sampleRate) || sampleRate <= 0.0f) return kDefaultSampleRate;
    return sampleRate;
}

float sanitizeFrequency(float frequency, float sampleRate) {
    const float maxFrequency = sampleRate * 0.495f;
    return sanitizeFloat(frequency, 1000.0f, 1.0f, maxFrequency);
}

float sanitizeQ(float q) {
    return sanitizeFloat(q, 1.414f, 0.05f, 100.0f);
}

float sanitizeGain(float gainDb) {
    return sanitizeFloat(gainDb, 0.0f, -60.0f, 60.0f);
}

FilterType sanitizeFilterType(FilterType type) {
    const int value = static_cast<int>(type);
    if (value < static_cast<int>(PEAK) || value > static_cast<int>(HIGH_PASS)) {
        return PEAK;
    }
    return type;
}
} // namespace

BiquadFilter::BiquadFilter() : b0(1.0f), b1(0.0f), b2(0.0f), a1(0.0f), a2(0.0f),
                               x1(0.0f), x2(0.0f), y1(0.0f), y2(0.0f) {}

void BiquadFilter::reset() {
    x1 = x2 = y1 = y2 = 0.0f;
}

void BiquadFilter::setParameters(FilterType type, float cutoffFreq, float q, float gainDb, float sampleRate) {
    sampleRate = sanitizeSampleRate(sampleRate);
    cutoffFreq = sanitizeFrequency(cutoffFreq, sampleRate);
    q = sanitizeQ(q);
    gainDb = sanitizeGain(gainDb);
    type = sanitizeFilterType(type);

    float w0 = 2.0f * static_cast<float>(M_PI) * cutoffFreq / sampleRate;
    float alpha = sinf(w0) / (2.0f * q);
    float A = powf(10.0f, gainDb / 40.0f);

    float a0 = 1.0f;

    switch (type) {
        case PEAK: {
            b0 = 1.0f + alpha * A;
            b1 = -2.0f * cosf(w0);
            b2 = 1.0f - alpha * A;
            a0 = 1.0f + alpha / A;
            a1 = -2.0f * cosf(w0);
            a2 = 1.0f - alpha / A;
            break;
        }
        case LOW_SHELF: {
            float sqrtA = sqrtf(A);
            b0 = A * ((A + 1.0f) - (A - 1.0f) * cosf(w0) + 2.0f * sqrtA * alpha);
            b1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosf(w0));
            b2 = A * ((A + 1.0f) - (A - 1.0f) * cosf(w0) - 2.0f * sqrtA * alpha);
            a0 = (A + 1.0f) + (A - 1.0f) * cosf(w0) + 2.0f * sqrtA * alpha;
            a1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cosf(w0));
            a2 = (A + 1.0f) + (A - 1.0f) * cosf(w0) - 2.0f * sqrtA * alpha;
            break;
        }
        case HIGH_SHELF: {
            float sqrtA = sqrtf(A);
            b0 = A * ((A + 1.0f) + (A - 1.0f) * cosf(w0) + 2.0f * sqrtA * alpha);
            b1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosf(w0));
            b2 = A * ((A + 1.0f) + (A - 1.0f) * cosf(w0) - 2.0f * sqrtA * alpha);
            a0 = (A + 1.0f) - (A - 1.0f) * cosf(w0) + 2.0f * sqrtA * alpha;
            a1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cosf(w0));
            a2 = (A + 1.0f) - (A - 1.0f) * cosf(w0) - 2.0f * sqrtA * alpha;
            break;
        }
        case LOW_PASS: {
            b0 = (1.0f - cosf(w0)) / 2.0f;
            b1 = 1.0f - cosf(w0);
            b2 = (1.0f - cosf(w0)) / 2.0f;
            a0 = 1.0f + alpha;
            a1 = -2.0f * cosf(w0);
            a2 = 1.0f - alpha;
            break;
        }
        case HIGH_PASS: {
            b0 = (1.0f + cosf(w0)) / 2.0f;
            b1 = -(1.0f + cosf(w0));
            b2 = (1.0f + cosf(w0)) / 2.0f;
            a0 = 1.0f + alpha;
            a1 = -2.0f * cosf(w0);
            a2 = 1.0f - alpha;
            break;
        }
    }

    if (!std::isfinite(a0) || fabsf(a0) < 1e-6f) {
        b0 = 1.0f;
        b1 = b2 = a1 = a2 = 0.0f;
        return;
    }

    b0 /= a0;
    b1 /= a0;
    b2 /= a0;
    a1 /= a0;
    a2 /= a0;

    // Fall back to pass-through if numerical issues produced invalid coefficients.
    if (!std::isfinite(b0) || !std::isfinite(b1) || !std::isfinite(b2) ||
        !std::isfinite(a1) || !std::isfinite(a2)) {
        b0 = 1.0f;
        b1 = b2 = a1 = a2 = 0.0f;
    }
}

float BiquadFilter::process(float sample) {
    float result = b0 * sample + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2;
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
    sampleRate = sanitizeSampleRate(sampleRate);
    thresholdDb = sanitizeFloat(tDb, -0.5f, -60.0f, 0.0f);
    thresholdLinear = powf(10.0f, thresholdDb / 20.0f);
    releaseMs = sanitizeFloat(releaseMs, 50.0f, 0.1f, 5000.0f);
    float releaseSec = releaseMs / 1000.0f;
    releaseCoeff = expf(-1.0f / (sampleRate * releaseSec));
    if (!std::isfinite(releaseCoeff)) {
        releaseCoeff = 0.0f;
    }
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

        if (peak > envelope) {
            envelope = peak; // instant attack
        } else {
            envelope = peak + releaseCoeff * (envelope - peak);
        }

        float targetGain = 1.0f;
        if (envelope > thresholdLinear && envelope > 0.0f) {
            targetGain = thresholdLinear / envelope;
        }
        if (!std::isfinite(targetGain)) targetGain = 1.0f;

        if (targetGain < maxGrLinear) {
            maxGrLinear = targetGain;
        }

        leftChannel[i] = l * targetGain;
        rightChannel[i] = r * targetGain;
    }

    if (maxGrLinear < 1.0f) {
        float grDb = 20.0f * log10f(maxGrLinear);
        latestGainReductionDb.store(std::isfinite(grDb) ? grDb : 0.0f);
    } else {
        latestGainReductionDb.store(0.0f);
    }
}

// DspEngine implementation
DspEngine::DspEngine() : sampleRate(kDefaultSampleRate), preampMultiplier(1.0f), limiterEnabled(true),
                         limiterThresholdDb(-0.5f), limiterReleaseMs(50.0f) {
    setNumBands(10);
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
    initPresets();
}

void DspEngine::setSampleRate(float sr) {
    std::lock_guard<std::mutex> lock(mutex);
    sampleRate = sanitizeSampleRate(sr);
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
    updateFilters();
}

void DspEngine::setNumBands(int numBands) {
    std::lock_guard<std::mutex> lock(mutex);
    if (numBands <= 0) return;
    if (numBands > kMaxBands) numBands = kMaxBands;
    bandParams.resize(numBands);
    leftFilters.resize(numBands);
    rightFilters.resize(numBands);

    float defaultFreqs[10] = {31.5f, 63.0f, 125.0f, 250.0f, 500.0f, 1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f};
    for (int i = 0; i < numBands; ++i) {
        FilterType fType = PEAK;
        if (i == 0) {
            fType = LOW_SHELF;
        } else if (i == numBands - 1) {
            fType = HIGH_SHELF;
        }
        float freq = i < 10 ? defaultFreqs[i] : 1000.0f * (i + 1);
        bandParams[i] = {fType, sanitizeFrequency(freq, sampleRate), 1.414f, 0.0f, true};
    }
    updateFilters();
}

void DspEngine::setBandParameters(int bandIndex, FilterType type, float freq, float q, float gainDb, bool enabled) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex >= 0 && bandIndex < static_cast<int>(bandParams.size()) &&
        static_cast<size_t>(bandIndex) < leftFilters.size() &&
        static_cast<size_t>(bandIndex) < rightFilters.size()) {
        const FilterType safeType = sanitizeFilterType(type);
        const float safeFreq = sanitizeFrequency(freq, sampleRate);
        const float safeQ = sanitizeQ(q);
        const float safeGain = sanitizeGain(gainDb);
        bandParams[bandIndex] = {safeType, safeFreq, safeQ, safeGain, enabled};
        const float appliedGain = enabled ? safeGain : 0.0f;
        leftFilters[bandIndex].setParameters(safeType, safeFreq, safeQ, appliedGain, sampleRate);
        rightFilters[bandIndex].setParameters(safeType, safeFreq, safeQ, appliedGain, sampleRate);
    }
}

void DspEngine::setBandFreq(int bandIndex, float freq) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex >= 0 && bandIndex < static_cast<int>(bandParams.size()) &&
        static_cast<size_t>(bandIndex) < leftFilters.size() &&
        static_cast<size_t>(bandIndex) < rightFilters.size()) {
        float safeFreq = sanitizeFrequency(freq, sampleRate);
        bandParams[bandIndex].frequency = safeFreq;
        auto& p = bandParams[bandIndex];
        const float appliedGain = p.enabled ? p.gainDb : 0.0f;
        leftFilters[bandIndex].setParameters(p.type, safeFreq, p.q, appliedGain, sampleRate);
        rightFilters[bandIndex].setParameters(p.type, safeFreq, p.q, appliedGain, sampleRate);
    }
}

void DspEngine::setBandGain(int bandIndex, float gainDb) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex >= 0 && bandIndex < static_cast<int>(bandParams.size()) &&
        static_cast<size_t>(bandIndex) < leftFilters.size() &&
        static_cast<size_t>(bandIndex) < rightFilters.size()) {
        float safeGain = sanitizeGain(gainDb);
        bandParams[bandIndex].gainDb = safeGain;
        auto& p = bandParams[bandIndex];
        const float appliedGain = p.enabled ? safeGain : 0.0f;
        leftFilters[bandIndex].setParameters(p.type, p.frequency, p.q, appliedGain, sampleRate);
        rightFilters[bandIndex].setParameters(p.type, p.frequency, p.q, appliedGain, sampleRate);
    }
}

void DspEngine::setBandQ(int bandIndex, float q) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex >= 0 && bandIndex < static_cast<int>(bandParams.size()) &&
        static_cast<size_t>(bandIndex) < leftFilters.size() &&
        static_cast<size_t>(bandIndex) < rightFilters.size()) {
        float safeQ = sanitizeQ(q);
        bandParams[bandIndex].q = safeQ;
        auto& p = bandParams[bandIndex];
        const float appliedGain = p.enabled ? p.gainDb : 0.0f;
        leftFilters[bandIndex].setParameters(p.type, p.frequency, safeQ, appliedGain, sampleRate);
        rightFilters[bandIndex].setParameters(p.type, p.frequency, safeQ, appliedGain, sampleRate);
    }
}

float DspEngine::getBandFreq(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && bandIndex < static_cast<int>(bandParams.size())) {
        return bandParams[bandIndex].frequency;
    }
    return 1000.0f;
}

float DspEngine::getBandGain(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && bandIndex < static_cast<int>(bandParams.size())) {
        return bandParams[bandIndex].gainDb;
    }
    return 0.0f;
}

float DspEngine::getBandQ(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && bandIndex < static_cast<int>(bandParams.size())) {
        return bandParams[bandIndex].q;
    }
    return 1.414f;
}

void DspEngine::setPreamp(float gainDb) {
    std::lock_guard<std::mutex> lock(mutex);
    gainDb = sanitizeGain(gainDb);
    preampMultiplier = powf(10.0f, gainDb / 20.0f);
    if (!std::isfinite(preampMultiplier)) preampMultiplier = 1.0f;
}

void DspEngine::setLimiterEnabled(bool enabled) {
    limiterEnabled.store(enabled);
}

void DspEngine::setLimiterThreshold(float thresholdDb) {
    std::lock_guard<std::mutex> lock(mutex);
    limiterThresholdDb = sanitizeFloat(thresholdDb, -0.5f, -60.0f, 0.0f);
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
}

void DspEngine::setLimiterRelease(float releaseMs) {
    std::lock_guard<std::mutex> lock(mutex);
    limiterReleaseMs = sanitizeFloat(releaseMs, 50.0f, 0.1f, 5000.0f);
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
}

float DspEngine::getLimiterGainReductionDb() const {
    float value = limiter.getLatestGainReductionDb();
    return std::isfinite(value) ? value : 0.0f;
}

void DspEngine::updateFilters() {
    const size_t count = std::min({bandParams.size(), leftFilters.size(), rightFilters.size()});
    for (size_t i = 0; i < count; ++i) {
        auto& p = bandParams[i];
        const float appliedGain = p.enabled ? p.gainDb : 0.0f;
        leftFilters[i].setParameters(p.type, p.frequency, p.q, appliedGain, sampleRate);
        rightFilters[i].setParameters(p.type, p.frequency, p.q, appliedGain, sampleRate);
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
    for (const auto& p : presets) {
        names.push_back(p.name);
    }
    return names;
}

void DspEngine::loadPreset(const std::string& presetName) {
    std::lock_guard<std::mutex> lock(mutex);
    for (const auto& p : presets) {
        if (p.name == presetName) {
            preampMultiplier = powf(10.0f, sanitizeGain(p.preampDb) / 20.0f);
            if (!std::isfinite(preampMultiplier)) preampMultiplier = 1.0f;
            const size_t count = std::min({p.bandGains.size(), bandParams.size(), leftFilters.size(), rightFilters.size()});
            for (size_t i = 0; i < count; ++i) {
                bandParams[i].gainDb = sanitizeGain(p.bandGains[i]);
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
    for (int i = 0; i < numFrames; ++i) {
        float l = leftChannel[i];
        float r = rightChannel[i];
        if (!std::isfinite(l)) l = 0.0f;
        if (!std::isfinite(r)) r = 0.0f;
        l *= preampMultiplier;
        r *= preampMultiplier;

        const size_t count = std::min({leftFilters.size(), rightFilters.size(), bandParams.size()});
        for (size_t b = 0; b < count; ++b) {
            if (bandParams[b].enabled) {
                l = leftFilters[b].process(l);
                r = rightFilters[b].process(r);
            }
        }

        leftChannel[i] = std::isfinite(l) ? l : 0.0f;
        rightChannel[i] = std::isfinite(r) ? r : 0.0f;
    }

    if (limiterEnabled.load()) {
        limiter.process(leftChannel, rightChannel, numFrames);
    }
}
