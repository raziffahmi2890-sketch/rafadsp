#ifndef DSP_ENGINE_HPP
#define DSP_ENGINE_HPP

#include <array>
#include <atomic>
#include <cmath>
#include <cstdint>
#include <mutex>
#include <string>
#include <thread>
#include <vector>

enum FilterType {
    PEAK = 0,
    LOW_SHELF,
    HIGH_SHELF,
    LOW_PASS,
    HIGH_PASS
};

struct FilterCoefficients {
    float b0 = 1.0f;
    float b1 = 0.0f;
    float b2 = 0.0f;
    float a1 = 0.0f;
    float a2 = 0.0f;
};

class BiquadFilter {
public:
    BiquadFilter();
    void reset();
    static FilterCoefficients compute(FilterType type, float cutoffFreq, float q,
                                      float gainDb, float sampleRate);
    float process(float sample, const FilterCoefficients& coeffs);

private:
    float x1, x2, y1, y2;
};

class Limiter {
public:
    Limiter();
    void reset();
    void process(float* leftChannel, float* rightChannel, int numFrames,
                 float thresholdLinear, float releaseCoeff, float ceilingLinear);

    float getLatestGainReductionDb() const { return latestGainReductionDb.load(std::memory_order_relaxed); }
    float getOutputLevelLeftDb() const { return outputLevelLeftDb.load(std::memory_order_relaxed); }
    float getOutputLevelRightDb() const { return outputLevelRightDb.load(std::memory_order_relaxed); }
    float getOutputLevelLufsDb() const { return outputLevelLufsDb.load(std::memory_order_relaxed); }
    void resetMeters();

private:
    float envelope;
    std::atomic<float> latestGainReductionDb{0.0f};
    std::atomic<float> outputLevelLeftDb{-120.0f};
    std::atomic<float> outputLevelRightDb{-120.0f};
    std::atomic<float> outputLevelLufsDb{-120.0f};
};

struct Preset {
    std::string name;
    float preampDb;
    std::vector<float> bandGains;
};

class DspEngine {
public:
    static constexpr int MAX_BANDS = 10;

    DspEngine();
    void setSampleRate(float sampleRate);
    void setNumBands(int numBands);
    void setBandParameters(int bandIndex, FilterType type, float freq, float q, float gainDb, bool enabled);
    void setPreamp(float gainDb);
    void setLimiterEnabled(bool enabled);
    void setLimiterThreshold(float thresholdDb);
    void setLimiterRelease(float releaseMs);
    void setLimiterCeiling(float ceilingDb);

    float getLimiterGainReductionDb() const;
    float getOutputLevelLeftDb() const;
    float getOutputLevelRightDb() const;
    float getOutputLevelLufsDb() const;

    void setBandFreq(int bandIndex, float freq);
    void setBandGain(int bandIndex, float gainDb);
    void setBandQ(int bandIndex, float q);
    float getBandFreq(int bandIndex) const;
    float getBandGain(int bandIndex) const;
    float getBandQ(int bandIndex) const;

    void loadPreset(const std::string& presetName);
    std::vector<std::string> getAvailablePresets() const;

    // Real-time safe: no allocation, no blocking locks.
    void processBuffer(float* leftChannel, float* rightChannel, int numFrames);

private:
    struct BandParameters {
        FilterType type = PEAK;
        float frequency = 1000.0f;
        float q = 1.414f;
        float gainDb = 0.0f;
        bool enabled = true;
    };

    struct Snapshot {
        int numBands = 0;
        bool limiterEnabled = true;
        float preampMultiplier = 1.0f;
        float limiterThresholdLinear = 1.0f;
        float limiterReleaseCoeff = 0.0f;
        float limiterCeilingLinear = 1.0f;
        std::array<FilterCoefficients, MAX_BANDS> leftCoeffs{};
        std::array<FilterCoefficients, MAX_BANDS> rightCoeffs{};
        std::array<uint8_t, MAX_BANDS> bandActive{};
    };

    static constexpr int SNAPSHOT_SLOTS = 3;

    float sampleRate;
    std::array<BandParameters, MAX_BANDS> bandParams{};
    std::array<BiquadFilter, MAX_BANDS> leftFilters{};
    std::array<BiquadFilter, MAX_BANDS> rightFilters{};
    Limiter limiter;
    std::vector<Preset> presets;

    std::array<Snapshot, SNAPSHOT_SLOTS> snapshots{};
    std::atomic<uint32_t> snapshotIndex{0};
    std::array<std::atomic<uint32_t>, SNAPSHOT_SLOTS> snapshotReaders{};

    std::atomic<bool> limiterEnabled{true};
    std::atomic<float> limiterThresholdDb{-0.5f};
    std::atomic<float> limiterReleaseMs{50.0f};
    std::atomic<float> limiterCeilingDb{-0.1f};
    std::atomic<float> preampMultiplier{1.0f};
    std::atomic<float> preampDbValue{0.0f};

    // Serializes configuration writers only. Never used by the audio thread.
    mutable std::mutex writeMutex;

    Snapshot buildSnapshot() const;
    void publishSnapshot();
    void initPresets();
};

#endif // DSP_ENGINE_HPP
