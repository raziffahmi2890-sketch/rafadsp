#ifndef DSP_ENGINE_HPP
#define DSP_ENGINE_HPP

#include <vector>
#include <cmath>
#include <mutex>
#include <atomic>
#include <string>

enum FilterType {
    PEAK = 0,
    LOW_SHELF,
    HIGH_SHELF,
    LOW_PASS,
    HIGH_PASS
};

struct FilterParameters {
    FilterType type;
    float frequency;
    float q;
    float gainDb;
    bool enabled;
};

class BiquadFilter {
public:
    BiquadFilter();
    void setParameters(FilterType type, float cutoffFreq, float q, float gainDb, float sampleRate);
    float process(float sample);
    void reset();

private:
    float b0, b1, b2, a1, a2;
    float x1, x2, y1, y2;
};

class Limiter {
public:
    Limiter();
    void setParameters(float thresholdDb, float releaseMs, float sampleRate);
    void process(float* leftChannel, float* rightChannel, int numFrames);
    float getLatestGainReductionDb() const { return latestGainReductionDb.load(); }
    void reset();

private:
    float thresholdDb;
    float thresholdLinear;
    float releaseCoeff;
    float envelope;
    std::atomic<float> latestGainReductionDb;
};

struct Preset {
    std::string name;
    float preampDb;
    std::vector<float> bandGains; // Gains for 10 ISO bands
};

class DspEngine {
public:
    DspEngine();
    void setSampleRate(float sampleRate);
    void setNumBands(int numBands);
    void setBandParameters(int bandIndex, FilterType type, float freq, float q, float gainDb, bool enabled);
    void setPreamp(float gainDb);
    void setLimiterEnabled(bool enabled);
    void setLimiterThreshold(float thresholdDb);
    void setLimiterRelease(float releaseMs);
    float getLimiterGainReductionDb() const;

    // 5-Band specific controls for Freq, Gain, Q
    void setBandFreq(int bandIndex, float freq);
    void setBandGain(int bandIndex, float gainDb);
    void setBandQ(int bandIndex, float q);
    float getBandFreq(int bandIndex) const;
    float getBandGain(int bandIndex) const;
    float getBandQ(int bandIndex) const;

    // Preset management
    void loadPreset(const std::string& presetName);
    std::vector<std::string> getAvailablePresets() const;

    void processBuffer(float* leftChannel, float* rightChannel, int numFrames);

private:
    float sampleRate;
    float preampMultiplier;
    std::atomic<bool> limiterEnabled;
    float limiterThresholdDb;
    float limiterReleaseMs;
    std::vector<BiquadFilter> leftFilters;
    std::vector<BiquadFilter> rightFilters;
    std::vector<FilterParameters> bandParams;
    Limiter limiter;
    std::vector<Preset> presets;
    std::mutex mutex;
    void updateFilters();
    void initPresets();
};

#endif // DSP_ENGINE_HPP
