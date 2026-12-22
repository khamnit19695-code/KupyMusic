package com.kupymusic.eq

import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * ISO 31-band 1/3-octave graphic equalizer definitions (20 Hz – 20 kHz).
 */
object EqPresets {
    val FREQUENCIES: FloatArray = floatArrayOf(
        20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f, 125f, 160f,
        200f, 250f, 315f, 400f, 500f, 630f, 800f, 1000f, 1250f, 1600f,
        2000f, 2500f, 3150f, 4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
    )

    val LABELS: List<String> = listOf(
        "20", "25", "31.5", "40", "50", "63", "80", "100", "125", "160",
        "200", "250", "315", "400", "500", "630", "800", "1k", "1.25k", "1.6k",
        "2k", "2.5k", "3.15k", "4k", "5k", "6.3k", "8k", "10k", "12.5k", "16k", "20k"
    )

    /**
     * DynamicsProcessing expects each band's *upper cutoff* frequency (not center frequency).
     * For 1/3-octave spacing, upper cutoff ≈ centerFreq * 2^(1/6).
     */
    val CUTOFF_FREQUENCIES: FloatArray = FloatArray(FREQUENCIES.size) { index ->
        if (index == FREQUENCIES.lastIndex) {
            20000f
        } else {
            (FREQUENCIES[index] * 2.0.pow(1.0 / 6.0)).toFloat().coerceAtMost(20000f)
        }
    }

    private val ANCHOR_FREQS = floatArrayOf(31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)

    fun expandTo31(tenBand: FloatArray): FloatArray {
        val logAnchors = FloatArray(ANCHOR_FREQS.size) { log2(ANCHOR_FREQS[it]) }
        return FloatArray(FREQUENCIES.size) { idx ->
            val lf = log2(FREQUENCIES[idx])
            val raw = when {
                lf <= logAnchors.first() -> tenBand.first()
                lf >= logAnchors.last() -> tenBand.last()
                else -> {
                    var result = 0f
                    for (i in 0 until logAnchors.lastIndex) {
                        if (lf in logAnchors[i]..logAnchors[i + 1]) {
                            val t = (lf - logAnchors[i]) / (logAnchors[i + 1] - logAnchors[i])
                            result = tenBand[i] * (1f - t) + tenBand[i + 1] * t
                            break
                        }
                    }
                    result
                }
            }
            // Snap to 0.5 dB steps
            (raw * 2f).roundToInt() / 2f
        }
    }

    val BUILT_IN: LinkedHashMap<String, FloatArray> = linkedMapOf(
        "Flat" to expandTo31(floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f)),
        "Bass Boost" to expandTo31(floatArrayOf(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 1f, 2f)),
        "Pop" to expandTo31(floatArrayOf(-1f, 1f, 3f, 4f, 3f, 1f, 0f, 1f, 2f, 2f)),
        "Rock" to expandTo31(floatArrayOf(4f, 3f, 2f, 0f, -1f, 0f, 2f, 3f, 4f, 4f)),
        "Jazz" to expandTo31(floatArrayOf(3f, 2f, 1f, 2f, -1f, -1f, 0f, 2f, 3f, 3f)),
        "Vocal" to expandTo31(floatArrayOf(-2f, -1f, -1f, 1f, 3f, 4f, 4f, 2f, 1f, 0f)),
        "Electronic" to expandTo31(floatArrayOf(5f, 4f, 2f, 0f, -1f, 1f, 2f, 4f, 5f, 5f)),
        "Acoustic" to expandTo31(floatArrayOf(3f, 2f, 1f, 1f, 2f, 2f, 3f, 3f, 2f, 1f)),
        "Classical" to expandTo31(floatArrayOf(3f, 2f, 1f, 0f, 0f, 0f, 1f, 2f, 3f, 4f))
    )
}
