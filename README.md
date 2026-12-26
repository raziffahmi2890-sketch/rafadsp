# RQpro / Rafa DSP

Aplikasi Android **RQpro (Rafa DSP)** untuk pemrosesan audio output secara **real-time, low-latency, dan in-place** melalui **AudioFlinger Session 0** (Global Output Mix). Aplikasi ini menghadirkan Equalizer parametrik 5-band, Preamp, Limiter brickwall, preset suara (termasuk Horeg), serta meter VU/LUFS/GR yang diukur langsung dari audio output nyata.

> **Basis rilis terbaru:** `v1.0-build.26`  
> **Package / Application ID:** `com.rafaaudio.rafadsp`  
> **Versi aplikasi:** `1.0`  
> **Minimum Android:** Android 10 (API 29)

---

## Fitur Utama

### 1. Global DSP Out — In-Place Session 0
- Memproses audio output global langsung di **AudioFlinger Session 0** tanpa `AudioRecord`/`AudioTrack` ulang pada jalur utama, sehingga tidak terjadi *doubling* atau echo.
- Menggunakan `DynamicsProcessing` (Android 9+/API 28+, API 29+ pada aplikasi ini), dengan fallback ke `Equalizer` sistem bila diperlukan.
- Mendukung **preamp**, **5-band EQ**, dan **limiter** dari satu sumber kebenaran state (`GlobalAudioEffectManager`).
- Berjalan melalui foreground service (`GlobalAudioService`) bertipe `specialUse` dengan notifikasi status.
- Aman terhadap `Throwable` dan perangkat yang tidak mendukung efek audio tertentu.

### 2. Equalizer Parametrik 5-Band
- 5 band frekuensi: **Low Shelf (60 Hz)**, **Low Mid (250 Hz)**, **Mid (1 kHz)**, **High Mid (4 kHz)**, dan **High Shelf (12 kHz)**.
- Kontrol **Gain**, **Frekuensi (20 Hz–20 kHz)**, dan **Faktor Q (0.5–10)** per band.
- **Preamp** dengan rentang penguatan **-12 dB sampai +12 dB**.
- Kurva respons frekuensi interaktif yang dapat di-drag langsung pada grafis.
- **Visualizer spektrum FFT real-time** dari `Visualizer(0)` Session 0.
- Preset cepat yang dapat dipilih langsung dari layar EQ.

### 3. Limiter Brickwall
- Toggle aktif/nonaktif limiter.
- Kontrol **Threshold**, **Ceiling / Batas Output**, dan **Release**.
- Threshold efektif dihitung sebagai `min(threshold, ceiling)` agar konsisten dengan perilaku limiter.
- Kurva transfer interaktif (input vs output) yang dapat di-drag.
- Meter **Gain Reduction (GR)** real-time berbasis estimasi dari peak output Visualizer Session 0.
- Selalu berjalan aman: limiter stage tetap `inUse = true` sehingga toggle runtime berfungsi.

### 4. Preset Suara & Horeg
Preset 5-band bawaan (frekuensi 60 / 250 / 1k / 4k / 12k Hz):

| Preset | Karakter |
|---|---|
| **Flat** | Respons linear di semua band |
| **Bass Boost** | Penguatan dentuman frekuensi rendah |
| **Electronic / Horeg** | Sub-bass berat dan treble jernih untuk sound battle/Horeg |
| **Rock / Pop** | Mid-range seimbang dan pukulan dinamis |
| **Vocal / Acoustic** | Vokal hangat dengan nada tinggi transparan |
| **Classical** | Respons natural untuk musik klasik |

Preset yang sama juga tersedia pada mesin DSP native C++ (`DspPresets` dan `DspEngine`).

### 5. Meter & Visualisasi Nyata
- **VU meter LED L/R** (skala -60 dB sampai 0 dB, 24 segmen, peak hold).
- **LUFS** dan level output real-time dari `Visualizer(0)` mode `MEASUREMENT_MODE_PEAK_RMS`.
- Fallback aman (`--`) bila meter/izin belum tersedia; tidak menggunakan nilai acak atau simulasi.
- Spektrum FFT real-time pada kartu EQ.

### 6. Perutean & Perangkat Output
- Daftar perangkat output nyata dibaca langsung dari `AudioManager` dan diperbarui melalui `AudioDeviceCallback`.
- Label dan ikon perangkat untuk speaker bawaan, earpiece, headset/headphone kabel, Bluetooth A2DP/SCO/LE, USB, HDMI, line-out, dan aux.
- Toggle **Resonansi Sub-Bass Horeg** (Bass Enhance) dan **Pencitraan Stereo Luas** (Stereo Width melalui `Virtualizer` global opsional).

### 7. Kredit & Perizinan
- Menu kanan atas **Kredit & Perizinan** menampilkan informasi mesin audio, lisensi sumber terbuka, dan komponen aplikasi.

---

## Arsitektur Proyek

```text
app/src/main/
├── AndroidManifest.xml
├── cpp/                          # Mesin DSP native C++23 + JNI
│   ├── CMakeLists.txt
│   ├── dsp_engine.hpp / .cpp     # Biquad filter, limiter, dan preset
│   └── native-lib.cpp            # Binding JNI
├── java/com/rafaaudio/rafadsp/
│   ├── MainActivity.kt           # Entry point, navigasi tab, izin runtime
│   ├── audio/
│   │   ├── GlobalAudioEffectManager.kt  # Sumber kebenaran state DSP + efek Session 0
│   │   ├── AudioEngineManager.kt        # Jembatan UI ↔ global manager + persistensi
│   │   ├── GlobalAudioService.kt        # Foreground service specialUse
│   │   ├── GlobalAudioProcessor.kt      # Jalur capture opsional (MediaProjection)
│   │   ├── DspEngineNative.kt           # Wrapper JNI thread-safe
│   │   └── DspPresets.kt                # Definisi preset 5-band
│   └── ui/
│       ├── components/           # EqualizerScreen, LimiterScreen, PresetsScreen, CreditsDialog
│       └── theme/                # Tema gelap Material 3
└── res/                          # Resource, ikon, dan tema
```

### Alur State & Persistensi
- Seluruh state DSP (preamp, gain/frekuensi/Q per band, limiter, Bass Enhance, Stereo Width, preset) berada di `GlobalAudioEffectManager` sebagai `StateFlow`.
- Setiap perubahan dari UI memperbarui state global, menyinkronkan mesin native bila relevan, menerapkan efek Session 0, dan menyimpan ke `SharedPreferences` (`rafadsp_dsp_state`).
- State tidak disimpan di `remember` Compose sehingga tidak reset saat berpindah tab.

### Mesin DSP Native
- Filter **biquad 32-bit float** (Peak, Low Shelf, High Shelf, Low Pass, High Pass) untuk kanal kiri dan kanan.
- Limiter dengan envelope follower, instant attack, dan release yang dapat dikonfigurasi, serta pelaporan gain reduction.
- Preset 10-band internal dan JNI binding untuk semua parameter.
- Sanitasi nilai (finite check, clamp) untuk mencegah NaN/Inf dan crash pada audio thread.

---

## Persyaratan & Teknologi

| Komponen | Versi / Keterangan |
|---|---|
| Bahasa | Kotlin + C++23 |
| UI | Jetpack Compose + Material 3 (tema gelap) |
| Android SDK | compileSdk/targetSdk 37, minSdk 29 |
| Build | Gradle 9.9.4, Android Gradle Plugin 9.5.3 |
| JDK | Java 25 |
| Kotlin | 2.5.0 |
| CMake | 3.22.1 |
| Native library | `librafaeq_dsp.so` |

Dependensi utama: Jetpack Compose BOM, Material 3, Lifecycle Compose, AndroidX Core KTX, Kotlin Coroutines, dan library Android audio effect bawaan sistem.

---

## Izin Android

| Izin | Kegunaan |
|---|---|
| `RECORD_AUDIO` | Mengakses `Visualizer` Session 0 untuk meter VU/LUFS/FFT nyata dan capture opsional |
| `MODIFY_AUDIO_SETTINGS` | Mengaktifkan efek audio global pada Session 0 |
| `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` | Menjaga pemrosesan DSP global tetap berjalan di latar depan |
| `POST_NOTIFICATIONS` | Menampilkan notifikasi foreground service |
| `INTERNET` | Kebutuhan konfigurasi/dependensi aplikasi |

---

## Build & Menjalankan

### Prasyarat
- JDK 25
- Android SDK dengan platform 37 dan CMake 3.22.1
- Gradle wrapper sudah tersedia di repositori

### Build Debug (Linux/macOS/CI)
```bash
chmod +x gradlew
./gradlew assembleDebug --stacktrace
```

### Build Debug (Windows PowerShell)
```powershell
.\gradlew.bat assembleDebug --stacktrace
```

### Build Release
```bash
./gradlew assembleRelease --stacktrace
```

### Unit Test
```bash
./gradlew testDebugUnitTest --no-daemon
```

### Lint
```bash
./gradlew lintDebug --no-daemon
```

Hasil build debug tersedia di `app/build/outputs/apk/debug/`. APK rilis yang sudah ditandatangani tersedia pada aset GitHub Release dengan format `app-v<version>-build.<run_number>.apk`.

---

## Panduan Penggunaan Singkat

1. Buka aplikasi **RQpro** dan berikan izin `RECORD_AUDIO` serta `POST_NOTIFICATIONS` jika diminta.
2. Pada tab **EQ**, aktifkan toggle **GLOBAL DSP OUT** agar pemrosesan berlaku untuk seluruh audio sistem.
3. Atur **Preamp**, pilih band EQ, lalu geser **Frekuensi**, **Gain**, dan **Q** atau tarik node kurva langsung pada grafik.
4. Pada tab **Dinamika**, atur limiter: **Threshold**, **Ceiling**, dan **Release**.
5. Pada tab **Preset**, pilih preset suara termasuk **Electronic / Horeg**.
6. Gunakan menu kanan atas untuk melihat **Kredit & Perizinan**.

---

## Catatan Kompatibilitas
- `DynamicsProcessing` dibungkus guard versi; perangkat yang tidak mendukung dapat memakai `Equalizer` legacy atau menampilkan status error tanpa crash.
- `Virtualizer` bersifat opsional dan hanya aktif bila didukung perangkat.
- Nilai gain reduction limiter merupakan estimasi dari peak output `Visualizer` Session 0 karena API `DynamicsProcessing` tidak menyediakan nilai GR langsung.
- Frekuensi band EQ disanitasi agar tidak menurun dan memenuhi syarat `DynamicsProcessing.EqBand`.

---

## Status Pengembangan
- Basis rilis terbaru: **v1.0-build.26**
- Verifikasi utama: build `assembleDebug` sukses
- Riwayat perubahan tersedia di [CHANGELOG.md](CHANGELOG.md)

<!-- OPENCODE-LATEST-UPDATE-START -->
## Ringkasan Pembaruan Terbaru

- **Konfigurasi OpenCode:** `opencode.json` kini mengizinkan perintah `git pull`, `git fetch`, `git add`, dan `git commit` secara otomatis dari PC tanpa konfirmasi manual.
- **Basis Rilis:** `v1.0-build.26`
- **Perbaikan terbaru:** Pemilih 5 band EQ (Low Shelf, Low Mid, Mid, High Mid, High Shelf) kini tersusun sejajar penuh dan muat di layar tanpa scroll horizontal; layanan Global DSP dipaksa tetap aktif di latar belakang (`stopWithTask="false"`, `onTaskRemoved` menegaskan ulang foreground notification, `START_STICKY`, notifikasi ongoing `FOREGROUND_SERVICE_IMMEDIATE`) meski aplikasi dihapus dari recents.
- **Dokumentasi:** `README.md` dibuat ulang secara otomatis dengan dokumentasi lengkap fitur, arsitektur, izin, panduan build, dan cara penggunaan; `CHANGELOG.md` ditambahkan untuk mencatat riwayat perubahan.
- **Fitur yang terdokumentasi pada rilis ini:** Global DSP in-place Session 0, Equalizer parametrik 5-band dengan kurva interaktif dan spektrum FFT real-time, Preamp, Limiter brickwall dengan kurva transfer dan estimasi Gain Reduction, preset Horeg/standar, meter VU LED L/R + LUFS nyata, Bass Enhance, Stereo Width opsional, daftar perangkat output nyata, serta dialog Kredit & Perizinan.
<!-- OPENCODE-LATEST-UPDATE-END -->
