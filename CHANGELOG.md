# Changelog

Semua perubahan penting pada proyek **RQpro / Rafa DSP** dicatat di file ini.

## [Unreleased] - 2026-12-26

### Perubahan
- Menambahkan izin otomatis (`allow`) di `opencode.json` untuk perintah `git pull`, `git fetch`, `git add`, dan `git commit` dari PC tanpa konfirmasi manual.
- Mempertahankan larangan perintah pembuatan PR/komentar GitHub agar alur publikasi tetap ditangani workflow.

## [v1.0-build.26] - 2026-12-26

### Perbaikan
- Menyusun ulang pemilih band EQ menjadi 5 tombol sejajar dengan lebar sama (Low Shelf, Low Mid, Mid, High Mid, High Shelf) dengan label dua baris agar seluruh band muat di layar tanpa scroll horizontal.
- Memperkuat persistensi layanan latar depan Global DSP: `android:stopWithTask="false"`, penegasan ulang foreground notification di `onTaskRemoved`, `START_STICKY`, serta notifikasi ongoing tanpa suara/getar dengan prioritas tampil segera (`FOREGROUND_SERVICE_IMMEDIATE`).

### Dokumentasi
- Membuat ulang `README.md` secara otomatis berisi deskripsi proyek, fitur utama, arsitektur, izin Android, teknologi, panduan build, dan cara penggunaan.
- Menambahkan `CHANGELOG.md` untuk mencatat riwayat pembaruan.
- Menambahkan ringkasan pembaruan terbaru di `README.md`.

### Fitur pada Basis Rilis Ini
- Global DSP in-place pada AudioFlinger Session 0 menggunakan `DynamicsProcessing` dengan fallback `Equalizer` legacy, berjalan melalui foreground service `specialUse`.
- Equalizer parametrik 5-band (Low Shelf 60 Hz, Low Mid 250 Hz, Mid 1 kHz, High Mid 4 kHz, High Shelf 12 kHz) dengan kontrol Frekuensi, Gain, Q, kurva respons interaktif, dan visualizer spektrum FFT real-time.
- Preamp -12 dB sampai +12 dB.
- Limiter brickwall dengan Threshold, Ceiling, Release, kurva transfer interaktif, dan meter estimasi Gain Reduction.
- Preset suara Flat, Bass Boost, Electronic / Horeg, Rock / Pop, Vocal / Acoustic, dan Classical pada UI dan mesin DSP native C++.
- Meter VU LED L/R, peak hold, LUFS, dan level output nyata dari `Visualizer(0)` mode `MEASUREMENT_MODE_PEAK_RMS` dengan fallback aman (`--`).
- Toggle Bass Enhance (Resonansi Sub-Bass Horeg) dan Stereo Width (Virtualizer global opsional).
- Daftar perangkat output audio nyata dari `AudioManager` dengan pemantauan `AudioDeviceCallback`.
- Persistensi state DSP ke `SharedPreferences` (`rafadsp_dsp_state`) dan sinkronisasi ke mesin native JNI.
- Dialog Kredit & Perizinan pada menu kanan atas.
- Hardening kestabilan: sanitasi nilai DSP, guard `Throwable`, serialisasi panggilan JNI, dan penanganan lifecycle service.
