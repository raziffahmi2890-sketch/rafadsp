#include "dsp_engine.hpp"

#include <algorithm>
#include <cmath>

namespace {
constexpr float kPi = 3.14159265358979323846f;

inline float clampFloat(float value, float low, float high) {
    return std::max(low, std::min(high, value));
}

inline float linearToDb(float value) {
    if (value <= 1.0e-6f) {
        return -120.0f;
    }
    return 20.0f * std::log10(value);
}
} // namespace

BiquadFilter::BiquadFilter() : x1(0.0f), x2(0.0f), y1(0.0f), y2(0.0f) {}

void BiquadFilter::reset() {
    x1 = x2 = y1 = y2 = 0.0f;
}

FilterCoefficients BiquadFilter::compute(FilterType type, float cutoffFreq, float q,
                                         float gainDb, float sampleRate) {
    FilterCoefficients c;
    if (sampleRate <= 0.0f) {
        sampleRate = 48000.0f;
    }

    const float freq = clampFloat(cutoffFreq, 10.0f, sampleRate * 0.49f);
    const float safeQ = clampFloat(q, 0.1f, 30.0f);
    const float safeGainDb = clampFloat(gainDb, -24.0f, 24.0f);

    const float w0 = 2.0f * kPi * freq / sampleRate;
    const float cosW0 = std::cos(w0);
    const float sinW0 = std::sin(w0);
    const float alpha = sinW0 / (2.0f * safeQ);
    const float A = std::pow(10.0f, safeGainDb / 40.0f);

    float b0 = 1.0f;
    float b1 = 0.0f;
    float b2 = 0.0f;
    float a0 = 1.0f;
    float a1 = 0.0f;
    float a2 = 0.0f;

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
            const float sqrtA = std::sqrt(A);
            b0 = A * ((A + 1.0f) - (A - 1.0f) * cosW0 + 2.0f * sqrtA * alpha);
            b1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cosW0);
            b2 = A * ((A + 1.0f) - (A - 1.0f) * cosW0 - 2.0f * sqrtA * alpha);
            a0 = (A + 1.0f) + (A - 1.0f) * cosW0 + 2.0f * sqrtA * alpha;
            a1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cosW0);
            a2 = (A + 1.0f) + (A - 1.0f) * cosW0 - 2.0f * sqrtA * alpha;
            break;
        }
        case HIGH_SHELF: {
            const float sqrtA = std::sqrt(A);
            b0 = A * ((A + 1.0f) + (A - 1.0f) * cosW0 + 2.0f * sqrtA * alpha);
            b1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cosW0);
            b2 = A * ((A + 1.0f) + (A - 1.0f) * cosW0 - 2.0f * sqrtA * alpha);
            a0 = (A + 1.0f) - (A - 1.0f) * cosW0 + 2.0f * sqrtA * alpha;
            a1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cosW0);
            a2 = (A + 1.0f) - (A - 1.0f) * cosW0 - 2.0f * sqrtA * alpha;
            break;
        }
        case LOW_PASS: {
            b0 = (1.0f - cosW0) * 0.5f;
            b1 = 1.0f - cosW0;
            b2 = (1.0f - cosW0) * 0.5f;
            a0 = 1.0f + alpha;
            a1 = -2.0f * cosW0;
            a2 = 1.0f - alpha;
            break;
        }
        case HIGH_PASS: {
            b0 = (1.0f + cosW0) * 0.5f;
            b1 = -(1.0f + cosW0);
            b2 = (1.0f + cosW0) * 0.5f;
            a0 = 1.0f + alpha;
            a1 = -2.0f * cosW0;
            a2 = 1.0f - alpha;
            break;
        }
    }

    if (std::fabs(a0) < 1.0e-12f) {
        return c;
    }

    c.b0 = b0 / a0;
    c.b1 = b1 / a0;
    c.b2 = b2 / a0;
    c.a1 = a1 / a0;
    c.a2 = a2 / a0;

    if (!std::isfinite(c.b0) || !std::isfinite(c.b1) || !std::isfinite(c.b2) ||
        !std::isfinite(c.a1) || !std::isfinite(c.a2)) {
        return FilterCoefficients{};
    }
    return c;
}

float BiquadFilter::process(float sample, const FilterCoefficients& c) {
    const float result = c.b0 * sample + c.b1 * x1 + c.b2 * x2 - c.a1 * y1 - c.a2 * y2;
    x2 = x1;
    x1 = sample;
    y2 = y1;
    y1 = std::isfinite(result) ? result : 0.0f;
    return y1;
}

Limiter::Limiter() : envelope(0.0f) {}

void Limiter::reset() {
    envelope = 0.0f;
    resetMeters();
}

void Limiter::resetMeters() {
    latestGainReductionDb.store(0.0f, std::memory_order_relaxed);
    outputLevelLeftDb.store(-120.0f, std::memory_order_relaxed);
    outputLevelRightDb.store(-120.0f, std::memory_order_relaxed);
    outputLevelLufsDb.store(-120.0f, std::memory_order_relaxed);
}

void Limiter::process(float* leftChannel, float* rightChannel, int numFrames,
                      float thresholdLinear, float releaseCoeff, float ceilingLinear) {
    if (!leftChannel || !rightChannel || numFrames <= 0) {
        return;
    }

    const float effectiveThreshold = std::max(1.0e-5f, std::min(thresholdLinear, ceilingLinear));
    const float effectiveCeiling = std::max(1.0e-5f, ceilingLinear);
    float maxGrLinear = 1.0f;
    float sumSqLeft = 0.0f;
    float sumSqRight = 0.0f;

    for (int i = 0; i < numFrames; ++i) {
        const float l = leftChannel[i];
        const float r = rightChannel[i];
        const float peak = std::max(std::fabs(l), std::fabs(r));

        if (peak > envelope) {
            envelope = peak; // Instant attack prevents overshoot.
        } else {
            envelope = peak + releaseCoeff * (envelope - peak);
        }

        float targetGain = 1.0f;
        if (envelope > effectiveThreshold && envelope > 1.0e-7f) {
            targetGain = effectiveThreshold / envelope;
        }
        targetGain = clampFloat(targetGain, 0.0f, 1.0f);

        float outL = l * targetGain;
        float outR = r * targetGain;

        // Brickwall safety clamp at the configured output ceiling.
        outL = clampFloat(outL, -effectiveCeiling, effectiveCeiling);
        outR = clampFloat(outR, -effectiveCeiling, effectiveCeiling);

        const float outputPeak = std::max(std::fabs(outL), std::fabs(outR));
        const float appliedGain = peak > 1.0e-7f ? (outputPeak / peak) : 1.0f;
        if (appliedGain < maxGrLinear) {
            maxGrLinear = appliedGain;
        }

        leftChannel[i] = outL;
        rightChannel[i] = outR;
        sumSqLeft += outL * outL;
        sumSqRight += outR * outR;
    }

    const float grDb = maxGrLinear < 0.999999f ? linearToDb(maxGrLinear) : 0.0f;
    latestGainReductionDb.store(grDb, std::memory_order_relaxed);

    const float invFrames = 1.0f / static_cast<float>(numFrames);
    const float rmsLeft = std::sqrt(std::max(0.0f, sumSqLeft * invFrames));
    const float rmsRight = std::sqrt(std::max(0.0f, sumSqRight * invFrames));
    const float rmsCombined = std::sqrt(std::max(0.0f, (sumSqLeft + sumSqRight) * 0.5f * invFrames));

    outputLevelLeftDb.store(linearToDb(rmsLeft), std::memory_order_relaxed);
    outputLevelRightDb.store(linearToDb(rmsRight), std::memory_order_relaxed);
    outputLevelLufsDb.store(linearToDb(rmsCombined) - 0.691f, std::memory_order_relaxed);
}

DspEngine::DspEngine() : sampleRate(48000.0f) {
    for (auto& reader : snapshotReaders) {
        reader.store(0, std::memory_order_relaxed);
    }
    initPresets();
    setNumBands(5);
}

void DspEngine::publishSnapshot() {
    Snapshot next = buildSnapshot();
    uint32_t target = 0;

    // Never overwrite the live snapshot or a slot an audio callback is copying.
    // The audio thread never waits: it only retries if the live index changes
    // between loading the index and entering the slot.
    for (;;) {
        const uint32_t current = snapshotIndex.load(std::memory_order_acquire);
        bool found = false;
        for (uint32_t delta = 1; delta < SNAPSHOT_SLOTS; ++delta) {
            const uint32_t candidate = (current + delta) % SNAPSHOT_SLOTS;
            if (snapshotReaders[candidate].load(std::memory_order_acquire) == 0) {
                target = candidate;
                found = true;
                break;
            }
        }
        if (found) {
            break;
        }
        std::this_thread::yield();
    }

    snapshots[target] = next;
    snapshotIndex.store(target, std::memory_order_release);
}

DspEngine::Snapshot DspEngine::buildSnapshot() const {
    Snapshot s;
    s.numBands = 0;
    for (int i = 0; i < MAX_BANDS; ++i) {
        s.bandActive[i] = 0;
    }

    // Determine active band count from published filter arrays.
    // bandParams entries beyond the configured count are marked inactive by setNumBands.
    for (int i = 0; i < MAX_BANDS; ++i) {
        const BandParameters& p = bandParams[i];
        if (p.frequency <= 0.0f) {
            continue;
        }
        const bool enabled = p.enabled;
        s.bandActive[i] = enabled ? 1 : 0;
        s.leftCoeffs[i] = BiquadFilter::compute(p.type, p.frequency, p.q,
                                               enabled ? p.gainDb : 0.0f, sampleRate);
        s.rightCoeffs[i] = s.leftCoeffs[i];
        if (i + 1 > s.numBands) {
            s.numBands = i + 1;
        }
    }

    const float preampDb = preampDbValue.load(std::memory_order_relaxed);
    s.preampMultiplier = std::pow(10.0f, preampDb / 20.0f);
    s.limiterEnabled = limiterEnabled.load(std::memory_order_relaxed);
    s.limiterThresholdLinear = std::pow(10.0f, limiterThresholdDb.load(std::memory_order_relaxed) / 20.0f);
    s.limiterCeilingLinear = std::pow(10.0f, limiterCeilingDb.load(std::memory_order_relaxed) / 20.0f);
    const float releaseSec = std::max(0.001f, limiterReleaseMs.load(std::memory_order_relaxed) / 1000.0f);
    s.limiterReleaseCoeff = std::exp(-1.0f / std::max(1.0f, sampleRate * releaseSec));
    return s;
}

void DspEngine::setSampleRate(float sr) {
    std::lock_guard<std::mutex> lock(writeMutex);
    sampleRate = clampFloat(sr, 8000.0f, 192000.0f);
    // Filter states were computed for the previous sample rate; reset them to
    // avoid a transient when the output stream sample rate changes.
    for (int i = 0; i < MAX_BANDS; ++i) {
        leftFilters[i].reset();
        rightFilters[i].reset();
    }
    limiter.reset();
    publishSnapshot();
}

void DspEngine::setNumBands(int numBands) {
    std::lock_guard<std::mutex> lock(writeMutex);
    const int count = std::max(1, std::min(MAX_BANDS, numBands));
    const float defaultFreqs[MAX_BANDS] = {
        31.5f, 63.0f, 125.0f, 250.0f, 500.0f, 1000.0f, 2000.0f, 4000.0f, 8000.0f, 16000.0f
    };

    for (int i = 0; i < MAX_BANDS; ++i) {
        leftFilters[i].reset();
        rightFilters[i].reset();
        if (i < count) {
            FilterType type = PEAK;
            if (i == 0) {
                type = LOW_SHELF;
            } else if (i == count - 1) {
                type = HIGH_SHELF;
            }
            bandParams[i] = {type, defaultFreqs[i], 1.414f, 0.0f, true};
        } else {
            // Inactive slot marker (frequency <= 0 is skipped in buildSnapshot).
            bandParams[i] = {PEAK, 0.0f, 1.414f, 0.0f, false};
        }
    }
    publishSnapshot();
}

void DspEngine::setBandParameters(int bandIndex, FilterType type, float freq, float q,
                                  float gainDb, bool enabled) {
    std::lock_guard<std::mutex> lock(writeMutex);
    if (bandIndex >= 0 && bandIndex < MAX_BANDS && bandParams[bandIndex].frequency > 0.0f) {
        bandParams[bandIndex] = {
            type,
            clampFloat(freq, 10.0f, sampleRate * 0.49f),
            clampFloat(q, 0.1f, 30.0f),
            clampFloat(gainDb, -24.0f, 24.0f),
            enabled
        };
        publishSnapshot();
    }
}

void DspEngine::setBandFreq(int bandIndex, float freq) {
    std::lock_guard<std::mutex> lock(writeMutex);
    if (bandIndex >= 0 && bandIndex < MAX_BANDS && bandParams[bandIndex].frequency > 0.0f) {
        bandParams[bandIndex].frequency = clampFloat(freq, 10.0f, sampleRate * 0.49f);
        publishSnapshot();
    }
}

void DspEngine::setBandGain(int bandIndex, float gainDb) {
    std::lock_guard<std::mutex> lock(writeMutex);
    if (bandIndex >= 0 && bandIndex < MAX_BANDS && bandParams[bandIndex].frequency > 0.0f) {
        bandParams[bandIndex].gainDb = clampFloat(gainDb, -24.0f, 24.0f);
        publishSnapshot();
    }
}

void DspEngine::setBandQ(int bandIndex, float q) {
    std::lock_guard<std::mutex> lock(writeMutex);
    if (bandIndex >= 0 && bandIndex < MAX_BANDS && bandParams[bandIndex].frequency > 0.0f) {
        bandParams[bandIndex].q = clampFloat(q, 0.1f, 30.0f);
        publishSnapshot();
    }
}

float DspEngine::getBandFreq(int bandIndex) const {
    std::lock_guard<std::mutex> lock(writeMutex);
    if (bandIndex >= 0 && bandIndex < MAX_BANDS && bandParams[bandIndex].frequency > 0.0f) {
        return bandParams[bandIndex].frequency;
    }
    return 1000.0f;
}

float DspEngine::getBandGain(int bandIndex) const {
    std::lock_guard<std::mutex> lock(writeMutex);
    if (bandIndex >= 0 && bandIndex < MAX_BANDS && bandParams[bandIndex].frequency > 0.0f) {
        return bandParams[bandIndex].gainDb;
    }
    return 0.0f;
}

float DspEngine::getBandQ(int bandIndex) const {
    std::lock_guard<std::mutex> lock(writeMutex);
    if (bandIndex >= 0 && bandIndex < MAX_BANDS && bandParams[bandIndex].frequency > 0.0f) {
        return bandParams[bandIndex].q;
    }
    return 1.414f;
}

void DspEngine::setPreamp(float gainDb) {
    std::lock_guard<std::mutex> lock(writeMutex);
    preampDbValue.store(clampFloat(gainDb, -24.0f, 24.0f), std::memory_order_relaxed);
    publishSnapshot();
}

void DspEngine::setLimiterEnabled(bool enabled) {
    limiterEnabled.store(enabled, std::memory_order_relaxed);
    std::lock_guard<std::mutex> lock(writeMutex);
    publishSnapshot();
}

void DspEngine::setLimiterThreshold(float thresholdDb) {
    limiterThresholdDb.store(clampFloat(thresholdDb, -48.0f, 6.0f), std::memory_order_relaxed);
    std::lock_guard<std::mutex> lock(writeMutex);
    publishSnapshot();
}

void DspEngine::setLimiterRelease(float releaseMs) {
    limiterReleaseMs.store(clampFloat(releaseMs, 1.0f, 5000.0f), std::memory_order_relaxed);
    std::lock_guard<std::mutex> lock(writeMutex);
    publishSnapshot();
}

void DspEngine::setLimiterCeiling(float ceilingDb) {
    limiterCeilingDb.store(clampFloat(ceilingDb, -48.0f, 0.0f), std::memory_order_relaxed);
    std::lock_guard<std::mutex> lock(writeMutex);
    publishSnapshot();
}

float DspEngine::getLimiterGainReductionDb() const {
    return limiter.getLatestGainReductionDb();
}

float DspEngine::getOutputLevelLeftDb() const {
    return limiter.getOutputLevelLeftDb();
}

float DspEngine::getOutputLevelRightDb() const {
    return limiter.getOutputLevelRightDb();
}

float DspEngine::getOutputLevelLufsDb() const {
    return limiter.getOutputLevelLufsDb();
}

void DspEngine::initPresets() {
    presets = {
        {"Flat", 0.0f, {0.0f, 0.0f, 0.0f, 0.0f, 0.0f}},
        {"Bass Boost", 0.0f, {6.0f, 4.0f, 1.0f, 0.0f, 0.0f}},
        {"Electronic / Horeg", 2.0f, {8.0f, 5.5f, 2.0f, 4.5f, 7.0f}},
        {"Rock / Pop", 1.0f, {5.0f, 2.5f, 0.0f, 3.5f, 6.0f}},
        {"Vocal / Acoustic", 0.0f, {-1.0f, 2.0f, 5.0f, 3.5f, 1.0f}},
        {"Classical", 0.0f, {3.0f, 1.5f, 0.0f, 2.0f, 3.5f}}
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
    std::lock_guard<std::mutex> lock(writeMutex);
    for (const auto& p : presets) {
        if (p.name == presetName) {
            preampDbValue.store(p.preampDb, std::memory_order_relaxed);
            for (size_t i = 0; i < p.bandGains.size() && i < MAX_BANDS; ++i) {
                if (bandParams[i].frequency > 0.0f) {
                    bandParams[i].gainDb = p.bandGains[i];
                    bandParams[i].enabled = true;
                }
            }
            publishSnapshot();
            break;
        }
    }
}

void DspEngine::processBuffer(float* leftChannel, float* rightChannel, int numFrames) {
    if (!leftChannel || !rightChannel || numFrames <= 0) {
        return;
    }

    Snapshot cfg;
    for (;;) {
        const uint32_t index = snapshotIndex.load(std::memory_order_acquire);
        snapshotReaders[index].fetch_add(1, std::memory_order_acq_rel);
        if (snapshotIndex.load(std::memory_order_acquire) == index) {
            cfg = snapshots[index];
            snapshotReaders[index].fetch_sub(1, std::memory_order_release);
            break;
        }
        snapshotReaders[index].fetch_sub(1, std::memory_order_release);
    }

    for (int i = 0; i < numFrames; ++i) {
        float l = leftChannel[i];
        float r = rightChannel[i];
        if (!std::isfinite(l)) {
            l = 0.0f;
        }
        if (!std::isfinite(r)) {
            r = 0.0f;
        }
        l *= cfg.preampMultiplier;
        r *= cfg.preampMultiplier;

        for (int b = 0; b < cfg.numBands && b < MAX_BANDS; ++b) {
            if (cfg.bandActive[b]) {
                l = leftFilters[b].process(l, cfg.leftCoeffs[b]);
                r = rightFilters[b].process(r, cfg.rightCoeffs[b]);
            }
        }

        leftChannel[i] = std::isfinite(l) ? l : 0.0f;
        rightChannel[i] = std::isfinite(r) ? r : 0.0f;
    }

    if (cfg.limiterEnabled) {
        limiter.process(leftChannel, rightChannel, numFrames,
                        cfg.limiterThresholdLinear, cfg.limiterReleaseCoeff, cfg.limiterCeilingLinear);
    } else {
        // Bypass limiter but still update output meters.
        limiter.process(leftChannel, rightChannel, numFrames,
                        1.0e9f, cfg.limiterReleaseCoeff, 1.0e9f);
    }
}
