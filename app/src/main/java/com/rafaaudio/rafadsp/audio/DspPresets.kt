package com.rafaaudio.rafadsp.audio

/**
 * Definisi preset 5-band untuk jalur DSP global (60 / 250 / 1k / 4k / 12k Hz).
 * Nama preset sama dengan preset native 10-band agar UI dan mesin tetap konsisten.
 */
object DspPresets {
    val names: List<String> = listOf(
        "Flat",
        "Bass Boost",
        "Electronic / Horeg",
        "Rock / Pop",
        "Vocal / Acoustic",
        "Classical"
    )

    fun gainsFor(presetName: String): List<Float> = when (presetName) {
        "Bass Boost" -> listOf(6f, 4f, 1f, 0f, 0f)
        "Electronic / Horeg" -> listOf(8f, 5.5f, 2f, 4.5f, 7f)
        "Rock / Pop" -> listOf(5f, 2.5f, 0f, 3.5f, 6f)
        "Vocal / Acoustic" -> listOf(-1f, 2f, 5f, 3.5f, 1f)
        "Classical" -> listOf(3f, 1.5f, 0f, 2f, 3.5f)
        else -> List(GlobalAudioEffectManager.BAND_COUNT) { 0f }
    }
}
