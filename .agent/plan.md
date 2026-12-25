# Project Plan

Buatkan aplikasi Android bernama "RafaEQ" untuk mengolah audio output secara real-time dengan latensi rendah.

Batasan Fitur Ketat:
- Fokus HANYA pada 3 fitur utama: Equalizer (EQ), Limiter, preses Horeg
- JANGAN tambahkan fitur audio lain (seperti compressor, reverb, bass boost terpisah, preset cloud, atau pemutar musik bawaan).
- Menu di bagian kanan atas HANYA berisi "Kredit" (yang memuat informasi kredit pembuat dan fitur/bagian lisensi).

Arsitektur Audio 32-Bit & Low Latency:
- Gunakan pemrosesan audio low-latency di Android menggunakan Oboe / AAudio (atau AudioTrack mode low-latency jika diperlukan) dengan ukuran buffer kecil dan stabil untuk meminimalkan latensi serta xrun/glitch.
- Jalankan seluruh pemrosesan DSP Equalizer dan Limiter menggunakan presisi 32-bit (32-bit float) agar headroom terjaga dan distorsi numerik/kuantisasi minimal.
- Tangani konversi format sampel dengan aman apabila perangkat keras/sink output menggunakan format berbeda dari internal 32-bit DSP.
- Pastikan pemrosesan DSP berjalan aman di audio thread tanpa alokasi memori dinamis, lock berat, atau blocking UI.

Struktur Tampilan & Navigasi:
- Desain UI modern, gelap (dark mode), bersih, dan terasa seperti perangkat/aplikasi audio profesional (pro-audio).
- Pisahkan fitur utama ke dalam tab terpisah yang jelas (Tab Equalizer dan Tab Limiter).
- Tab Equalizer: kontrol gain per band frekuensi yang responsif serta visualisasi respons frekuensi/spektrum secara real-time.
- Tab Limiter: kontrol threshold, ceiling/output limit, release (serta indikator gain reduction / level meter real-time).
- Di pojok kanan atas: ikon/menu "Kredit" yang membuka halaman/dialog berisi informasi kredit dan fitur lisensi (misalnya input/status lisensi atau detail lisensi aplikasi).

Kualitas Kode:
- Berikan struktur proyek Android yang terorganisir, jelas, dan mudah dikembangkan/dikompilasi.
## Project Brief

Build an Android application named "RafaEQ" for real-time output audio processing with low latency and 32-bit float precision, designed with a modern, dark pro-audio interface.

Strict Scope Constraints:
- Focus ONLY on 3 core features: Equalizer (EQ), Limiter, and Horeg Presets.
- DO NOT add any other audio or app features (no standalone compressor, reverb, separate bass boost module, cloud presets, built-in music player, or extra DSP effects outside EQ, Limiter, and Horeg Presets).
- The top-right menu MUST contain ONLY "Credits", which houses creator credit information and a license section/feature (such as license status, details, or license activation/input).

32-Bit & Low-Latency Audio Architecture:
- Implement low-latency real-time audio processing on Android using Oboe / AAudio (with low-latency AudioTrack fallback if needed), configured with small, stable buffer sizes to minimize latency and prevent xruns or audio glitches.
- Perform all DSP computations (Equalizer filters, Horeg Preset parameter application, and Limiter gain/peak limiting) in 32-bit floating-point (`float`) to preserve headroom and minimize quantization/numerical distortion.
- Safely handle sample format conversion between the internal 32-bit DSP pipeline and the Android output sink/hardware format.
- Keep the audio callback thread real-time safe: NO dynamic memory allocation (`new`/`malloc`), heavy locks/blocking mutexes, or UI calls inside the audio thread. Use lock-free / atomic parameter passing from UI to DSP.

UI Structure & Navigation:
- Modern, clean dark mode UI inspired by professional audio hardware/software.
- Organize the core features into clear primary tabs consistent with the 3-feature scope: Equalizer Tab, Limiter Tab, and Horeg Presets Tab.
- Equalizer Tab: responsive per-band gain controls and real-time frequency response / spectrum visualization.
- Limiter Tab: controls for threshold, ceiling/output limit, and release, plus real-time gain reduction indicator and output level meter.
- Horeg Presets Tab: quick-select Horeg audio presets that apply well-defined EQ and Limiter configurations without introducing prohibited DSP modules.
- Top-right corner: "Credits" icon/menu opening a screen or dialog displaying creator credits and license management/status.

Code Quality & Project Structure:
- Provide a clean, modular, well-organized Android project structure (separating UI/Kotlin, JNI bridge, and C++ Oboe DSP modules) that compiles cleanly and is easy to maintain and extend in Android Studio.


