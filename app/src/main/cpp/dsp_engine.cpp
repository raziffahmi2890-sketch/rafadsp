#include "dsp_engine.hpp"
#include <algorithm>

BiquadFilter::BiquadFilter() : b0(1.0f), b1(0.0f), b2(0.0f), a1(0.0f), a2(0.0f),
                               x1(0.0f), x2(0.0f), y1(0.0f), y2(0.0f) {}

void BiquadFilter::reset() {
    x1 = x2 = y1 = y2 = 0.0f;
}

void BiquadFilter::setParameters(FilterType type, float cutoffFreq, float q, float gainDb, float sampleRate) {
    if (sampleRate <= 0.0f) sampleRate = 44100.0f;
    float w0 = 2.0f * M_PI * cutoffFreq / sampleRate;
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

    b0 /= a0;
    b1 /= a0;
    b2 /= a0;
    a1 /= a0;
    a2 /= a0;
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
    thresholdDb = tDb;
    thresholdLinear = powf(10.0f, thresholdDb / 20.0f);
    if (sampleRate <= 0.0f) sampleRate = 44100.0f;
    float releaseSec = releaseMs / 1000.0f;
    releaseCoeff = expf(-1.0f / (sampleRate * releaseSec));
}

void Limiter::reset() {
    envelope = 0.0f;
    latestGainReductionDb.store(0.0f);
}

void Limiter::process(float* leftChannel, float* rightChannel, int numFrames) {
    float maxGrLinear = 1.0f;
    for (int i = 0; i < numFrames; ++i) {
        float l = leftChannel[i];
        float r = rightChannel[i];
        float peak = fmaxf(fabsf(l), fabsf(r));

        if (peak > envelope) {
            envelope = peak; // instant attack
        } else {
            envelope = peak + releaseCoeff * (envelope - peak);
        }

        float targetGain = 1.0f;
        if (envelope > thresholdLinear) {
            targetGain = thresholdLinear / envelope;
        }

        if (targetGain < maxGrLinear) {
            maxGrLinear = targetGain;
        }

        leftChannel[i] = l * targetGain;
        rightChannel[i] = r * targetGain;
    }

    if (maxGrLinear < 1.0f) {
        float grDb = 20.0f * log10f(maxGrLinear);
        latestGainReductionDb.store(grDb);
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
    sampleRate = sr;
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
    updateFilters();
}

void DspEngine::setNumBands(int numBands) {
    std::lock_guard<std::mutex> lock(mutex);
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
        bandParams[i] = {fType, i < 10 ? defaultFreqs[i] : 1000.0f * (i + 1), 1.414f, 0.0f, true};
    }
    updateFilters();
}

void DspEngine::setBandParameters(int bandIndex, FilterType type, float freq, float q, float gainDb, bool enabled) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex >= 0 && bandIndex < bandParams.size()) {
        bandParams[bandIndex] = {type, freq, q, gainDb, enabled};
        leftFilters[bandIndex].setParameters(type, freq, q, enabled ? gainDb : 0.0f, sampleRate);
        rightFilters[bandIndex].setParameters(type, freq, q, enabled ? gainDb : 0.0f, sampleRate);
    }
}

void DspEngine::setBandFreq(int bandIndex, float freq) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex >= 0 && bandIndex < bandParams.size()) {
        bandParams[bandIndex].frequency = freq;
        auto& p = bandParams[bandIndex];
        leftFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
        rightFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
    }
}

void DspEngine::setBandGain(int bandIndex, float gainDb) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex >= 0 && bandIndex < bandParams.size()) {
        bandParams[bandIndex].gainDb = gainDb;
        auto& p = bandParams[bandIndex];
        leftFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
        rightFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
    }
}

void DspEngine::setBandQ(int bandIndex, float q) {
    std::lock_guard<std::mutex> lock(mutex);
    if (bandIndex >= 0 && bandIndex < bandParams.size()) {
        bandParams[bandIndex].q = q;
        auto& p = bandParams[bandIndex];
        leftFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
        rightFilters[bandIndex].setParameters(p.type, p.frequency, p.q, p.enabled ? p.gainDb : 0.0f, sampleRate);
    }
}

float DspEngine::getBandFreq(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && bandIndex < bandParams.size()) {
        return bandParams[bandIndex].frequency;
    }
    return 1000.0f;
}

float DspEngine::getBandGain(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && bandIndex < bandParams.size()) {
        return bandParams[bandIndex].gainDb;
    }
    return 0.0f;
}

float DspEngine::getBandQ(int bandIndex) const {
    std::lock_guard<std::mutex> const_lock(const_cast<std::mutex&>(mutex));
    if (bandIndex >= 0 && bandIndex < bandParams.size()) {
        return bandParams[bandIndex].q;
    }
    return 1.414f;
}

void DspEngine::setPreamp(float gainDb) {
    std::lock_guard<std::mutex> lock(mutex);
    preampMultiplier = powf(10.0f, gainDb / 20.0f);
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
    limiterThresholdDb = thresholdDb;
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
}

void DspEngine::setLimiterRelease(float releaseMs) {
    std::lock_guard<std::mutex> lock(mutex);
    limiterReleaseMs = releaseMs;
    limiter.setParameters(limiterThresholdDb, limiterReleaseMs, sampleRate);
}

float DspEngine::getLimiterGainReductionDb() const {
    return limiter.getLatestGainReductionDb();
}

void DspEngine::updateFilters() {
    for (size_t i = 0; i < bandParams.size(); ++i) {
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
    for (const auto& p : presets) {
        names.push_back(p.name);
    }
    return names;
}

void DspEngine::loadPreset(const std::string& presetName) {
    std::lock_guard<std::mutex> lock(mutex);
    for (const auto& p : presets) {
        if (p.name == presetName) {
            preampMultiplier = powf(10.0f, p.preampDb / 20.0f);
            for (size_t i = 0; i < p.bandGains.size() && i < bandParams.size(); ++i) {
                bandParams[i].gainDb = p.bandGains[i];
                bandParams[i].enabled = true;
            }
            updateFilters();
            break;
        }
    }
}

void DspEngine::processBuffer(float* leftChannel, float* rightChannel, int numFrames) {
    std::lock_guard<std::mutex> lock(mutex);
    for (int i = 0; i < numFrames; ++i) {
        float l = leftChannel[i] * preampMultiplier;
        float r = rightChannel[i] * preampMultiplier;

        for (size_t b = 0; b < leftFilters.size(); ++b) {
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
