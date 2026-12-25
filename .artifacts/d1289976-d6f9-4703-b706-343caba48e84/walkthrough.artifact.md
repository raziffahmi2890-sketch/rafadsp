# Walkthrough - Updating C++ DSP Engine and EqualizerScreen.kt

## Changes Made

### 1. C++ DSP Engine (`dsp_engine.cpp`)
- Updated `DspEngine::setNumBands()` so that:
  - **Band 1** (index 0) is configured as a `LOW_SHELF` filter.
  - **Bands 2, 3, 4** (indices 1, 2, 3) remain `PEAK` (peaking) filters.
  - **Band 5** (index `numBands - 1`) is configured as a `HIGH_SHELF` filter.

### 2. UI & EqualizerScreen.kt (`EqualizerScreen.kt`)
- Updated the band labels:
  - Band 1: `"Low Shelf"`
  - Bands 2, 3, 4: `"Low Mid"`, `"Mid"`, `"High Mid"`
  - Band 5: `"High Shelf"`
- Added Indonesian tooltips and filter type descriptions in the fine-tuning panel:
  - Band 1: `Rak Rendah (Low Shelf)`
  - Band 5: `Rak Tinggi (High Shelf)`
  - Bands 2, 3, 4: `Puncak (Peaking)`

## Verification Results
- Executed `./gradlew :app:assembleDebug` successfully.
- Build result: **BUILD SUCCESSFUL**.
