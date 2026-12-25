# Update C++ DSP Engine and EqualizerScreen.kt for Low Shelf and High Shelf Filters

## Problem Statement
The user wants to configure **Band 1** as a **Low Shelf** filter and **Band 5** as a **High Shelf** filter in the C++ DSP engine (`dsp_engine.hpp` / `dsp_engine.cpp`) and `EqualizerScreen.kt`, while keeping bands 2, 3, and 4 as **Peaking** filters. Furthermore, all UI labels and tooltips associated with these bands must be updated in Indonesian.

## Proposed Changes

### C++ DSP Engine
- **[MODIFY] [dsp_engine.hpp](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/cpp/dsp_engine.hpp)**
  - Update `DspEngine` constructor or band parameter defaults/initialization so that band 0 (Band 1) uses `LOW_SHELF` and band 4 (Band 5) uses `HIGH_SHELF`.
- **[MODIFY] [dsp_engine.cpp](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/cpp/dsp_engine.cpp)**
  - Ensure band initialization correctly maps:
    - Band 1 (index 0) -> `LOW_SHELF`
    - Bands 2, 3, 4 (indices 1, 2, 3) -> `PEAK`
    - Band 5 (index 4) -> `HIGH_SHELF`

### UI & EqualizerScreen.kt
- **[MODIFY] [EqualizerScreen.kt](file:///C:/Users/Administrator/AndroidStudioProjects/rafadsp/app/src/main/java/com/rafaaudio/rafadsp/ui/components/EqualizerScreen.kt)**
  - Update band names/labels and tooltips in Indonesian:
    - Band 1: `"Sub / Low Shelf"` (or `"Rak Rendah"` / `"Sub / Low Shelf"`)
    - Bands 2, 3, 4: Peaking filters (`"Low Mid"`, `"Mid"`, `"High Mid"`)
    - Band 5: `"Brilliance / High Shelf"` (or `"Rak Tinggi"` / `"Brilliance / High Shelf"`)
  - Update any tooltips/labels describing filter types to Indonesian.

## Verification Plan
- Build the app using `./gradlew :app:assembleDebug` and verify successful compilation.
