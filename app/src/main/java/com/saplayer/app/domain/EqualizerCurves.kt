package com.saplayer.app.domain

import com.saplayer.app.domain.model.EqualizerPreset
import java.util.Locale
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Pure equalizer curve math. Presets are stored as gains (millibels) at five anchor frequencies and
 * interpolated in log-frequency space so any device band layout (usually 5 bands) can map them.
 */
object EqualizerCurves {

    val anchorFrequenciesHz: List<Int> = listOf(60, 230, 910, 3600, 14000)

    const val DEFAULT_MIN_MB: Int = -1500
    const val DEFAULT_MAX_MB: Int = 1500
    const val MAX_SAVED_LEVELS: Int = 32

    private val presetAnchorsMb: Map<EqualizerPreset, List<Int>> = mapOf(
        EqualizerPreset.NORMAL to listOf(0, 0, 0, 0, 0),
        EqualizerPreset.POP to listOf(-100, 200, 450, 250, -150),
        EqualizerPreset.ROCK to listOf(400, 250, -100, 250, 400),
        EqualizerPreset.JAZZ to listOf(300, 150, -100, 150, 300),
        EqualizerPreset.CLASSICAL to listOf(350, 100, -100, 150, 350),
        EqualizerPreset.BASS_BOOSTER to listOf(750, 450, 100, 0, 0),
        EqualizerPreset.VOCAL to listOf(-250, -100, 300, 500, 150),
    )

    /** Anchor gains for built-in presets, or null for [EqualizerPreset.CUSTOM]. */
    fun anchorLevelsMb(preset: EqualizerPreset): List<Int>? = presetAnchorsMb[preset]

    /**
     * Computes one clamped band gain (mB) per device band center frequency.
     * Custom levels are taken in band order, padded with 0 and clamped.
     */
    fun levelsFor(
        preset: EqualizerPreset,
        bandFrequenciesHz: List<Int>,
        minMb: Int = DEFAULT_MIN_MB,
        maxMb: Int = DEFAULT_MAX_MB,
        customLevelsMb: List<Int> = emptyList(),
    ): List<Int> {
        if (bandFrequenciesHz.isEmpty()) return emptyList()
        val low = min(minMb, maxMb)
        val high = max(minMb, maxMb)
        val rawLevels = when (preset) {
            EqualizerPreset.CUSTOM -> bandFrequenciesHz.indices.map { index ->
                customLevelsMb.getOrElse(index) { 0 }
            }
            else -> {
                val anchors = presetAnchorsMb.getValue(preset)
                bandFrequenciesHz.map { frequencyHz ->
                    interpolateGainMb(frequencyHz, anchorFrequenciesHz, anchors).roundToInt()
                }
            }
        }
        return rawLevels.map { it.coerceIn(low, high) }
    }

    /** Log-frequency linear interpolation between anchor points, clamped to the endpoints. */
    fun interpolateGainMb(
        frequencyHz: Int,
        anchorFrequenciesHz: List<Int>,
        anchorLevelsMb: List<Int>,
    ): Float {
        if (anchorFrequenciesHz.isEmpty() || anchorFrequenciesHz.size != anchorLevelsMb.size) {
            return 0f
        }
        val frequency = frequencyHz.coerceAtLeast(1).toDouble()
        if (frequency <= anchorFrequenciesHz.first().toDouble()) {
            return anchorLevelsMb.first().toFloat()
        }
        if (frequency >= anchorFrequenciesHz.last().toDouble()) {
            return anchorLevelsMb.last().toFloat()
        }
        for (index in 0 until anchorFrequenciesHz.lastIndex) {
            val lowerHz = anchorFrequenciesHz[index].toDouble()
            val upperHz = anchorFrequenciesHz[index + 1].toDouble()
            if (frequency <= upperHz && upperHz > lowerHz) {
                val fraction = (ln(frequency) - ln(lowerHz)) / (ln(upperHz) - ln(lowerHz))
                val start = anchorLevelsMb[index].toDouble()
                val end = anchorLevelsMb[index + 1].toDouble()
                return (start + (end - start) * fraction).toFloat()
            }
        }
        return anchorLevelsMb.last().toFloat()
    }

    fun encodeLevels(levels: List<Int>): String =
        levels.take(MAX_SAVED_LEVELS).joinToString(",") { level ->
            level.coerceIn(DEFAULT_MIN_MB, DEFAULT_MAX_MB).toString()
        }

    fun decodeLevels(raw: String?): List<Int> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split(',')
            .take(MAX_SAVED_LEVELS)
            .map { part ->
                (part.trim().toIntOrNull() ?: 0).coerceIn(DEFAULT_MIN_MB, DEFAULT_MAX_MB)
            }
    }

    /** Compact band label: "60Hz", "230Hz", "3.6k", "14k". */
    fun formatBandFrequency(centerHz: Int): String {
        if (centerHz >= 1000) {
            val text = String.format(Locale.US, "%.1f", centerHz / 1000.0)
                .trimEnd('0')
                .trimEnd('.')
            return "${text}k"
        }
        return "${centerHz}Hz"
    }

    /** Signed decibel label with one decimal, e.g. "+3.0 dB", "0.0 dB", "-1.5 dB". */
    fun formatGainDb(levelMb: Int): String {
        val db = levelMb / 100f
        return if (levelMb == 0) {
            String.format(Locale.US, "%.1f dB", db)
        } else {
            String.format(Locale.US, "%+.1f dB", db)
        }
    }
}
