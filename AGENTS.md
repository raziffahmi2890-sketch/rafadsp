# AGENTS.md — RQpro / Rafa DSP

## Ringkasan Proyek
Aplikasi Android **RQpro / Rafa DSP** (Kotlin + Jetpack Compose + native C++ JNI via CMake).
Fitur utama: DSP Global Out in-place pada AudioFlinger Session 0 (tanpa re-recording/doubling),
Equalizer 5-band, Preamp, Limiter, Preset, Bass Enhance, Stereo Width, VU/LUFS/GR meter, dan daftar output audio nyata.

## Struktur Penting
- `app/src/main/java/com/rafaaudio/rafadsp/MainActivity.kt` — entry point, navigasi tab, izin runtime.
- `app/src/main/java/com/rafaaudio/rafadsp/audio/GlobalAudioEffectManager.kt` — **sumber kebenaran tunggal** state DSP + efek Session 0 (`DynamicsProcessing`, `Visualizer(0)`, `Virtualizer` opsional).
- `app/src/main/java/com/rafaaudio/rafadsp/audio/AudioEngineManager.kt` — jembatan UI ↔ global manager, persistensi `SharedPreferences` (`rafadsp_dsp_state`), serta mesin native.
- `app/src/main/java/com/rafaaudio/rafadsp/audio/DspPresets.kt` — definisi preset 5-band global.
- `app/src/main/java/com/rafaaudio/rafadsp/audio/GlobalAudioService.kt` — foreground service (`specialUse`).
- `app/src/main/java/com/rafaaudio/rafadsp/audio/GlobalAudioProcessor.kt` — jalur capture opsional (bukan jalur utama DSP global).
- `app/src/main/java/com/rafaaudio/rafadsp/ui/components/` — layar Compose: `EqualizerScreen` (termasuk perutean output & penguatan DSP), `LimiterScreen`, `PresetsScreen`, dll.
- `app/src/main/cpp/` — mesin DSP native (`dsp_engine.cpp/.hpp`, `native-lib.cpp`, `CMakeLists.txt`).
- `app/src/main/AndroidManifest.xml` — izin, deklarasi service, `foregroundServiceType="specialUse"`.
- `.github/workflows/` — CI build/release dan `opencode-assistant.yml`.

## Aturan Coding & DSP
- State DSP (preamp, 5 band freq/gain/Q, limiter enabled/threshold/ceiling/release, bass enhance, stereo width, preset) **wajib** berada di `GlobalAudioEffectManager` sebagai `StateFlow`; jangan simpan state DSP di `remember` Compose agar tidak reset saat pindah tab.
- Semua setter dari UI harus memperbarui state global (meski efek belum berjalan), menyinkronkan mesin native bila relevan, dan memanggil persistensi.
- DSP global harus **in-place** di Session 0. Jangan menambahkan `AudioRecord`/`AudioTrack` atau rekaman ulang pada jalur global.
- Jangan memakai nilai acak/simulasi untuk meter VU/LUFS/GR atau fitur audio. Gunakan pengukuran nyata (`Visualizer(0)` mode `MEASUREMENT_MODE_PEAK_RMS`) dan fallback aman (`--`) bila tidak tersedia.
- `DynamicsProcessing.EqBand` mensyaratkan cutoff frequency tidak menurun per band; pertahankan sanitasi frekuensi monoton.
- Preamp memakai `setInputGainAllChannelsTo`; limiter stage selalu `inUse = true` agar toggle runtime berfungsi; threshold efektif = `min(threshold, ceiling)`.
- Jaga kompatibilitas `minSdk 29` (Android 10): bungkus API baru dengan guard versi (`Build.VERSION.SDK_INT >= Build.VERSION_CODES.P` untuk `DynamicsProcessing`).
- Semua pemanggilan efek audio harus aman terhadap `Throwable` (jangan crash bila perangkat tidak mendukung).
- Pertahankan gaya kode dan pola yang sudah ada; jangan menambah dependensi baru tanpa alasan kuat.
- Jangan commit file hasil build (`build/`, `.gradle/`, `.kotlin/`, APK).

## Perintah Build & Verifikasi
Windows (PowerShell):
```powershell
.\gradlew.bat assembleDebug --no-daemon
```
Linux/macOS/CI:
```bash
chmod +x gradlew
./gradlew assembleDebug --no-daemon
```
Verifikasi tambahan bila relevan:
```powershell
.\gradlew.bat testDebugUnitTest --no-daemon
.\gradlew.bat lintDebug --no-daemon
```
Catatan:
- Belum ada test suite unit yang lengkap; verifikasi utama adalah build `assembleDebug` yang sukses.
- Build penuh bisa memakan 1–3 menit (Kotlin + CMake 4 ABI: `armeabi-v7a`, `arm64-v8a`, `x86`, `x86_64`).
- Di Windows, hindari pipe PowerShell yang mengganggu output AAPT2; jika perlu log, gunakan:
  `cmd /c ".\gradlew.bat assembleDebug --no-daemon > build_log.txt 2>&1"`
- Jangan menjalankan build berulang kali tanpa perubahan kode.

## Cara Kerja Efisien (Satu Kali Eksekusi)
- Baca hanya file yang relevan dengan tugas; gunakan `grep`/`glob` untuk mempersempit pencarian.
- Batch beberapa pembacaan/pencarian independen dalam satu langkah bila memungkinkan.
- Buat rencana singkat, terapkan semua perubahan yang diperlukan, lalu build **sekali** dan perbaiki error sampai sukses.
- Jangan mengulang analisis atau tool call yang sudah dilakukan; jangan menjalankan perintah yang tidak perlu.
- Jangan menjalankan `git push`, membuat PR, atau mengirim komentar GitHub dari dalam agen; workflow `opencode-assistant.yml` yang menangani branch, commit, push, PR, dan komentar.
- Ringkas hasil akhir dalam bahasa Indonesia: file yang diubah, ringkasan perubahan, status build, dan keterbatasan bila ada.
