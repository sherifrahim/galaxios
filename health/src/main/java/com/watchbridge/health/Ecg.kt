package com.watchbridge.health

import android.util.Base64
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * On-watch single-lead ECG rhythm screening category (open-source signal analysis for fitness
 * and wellness reference only — not a medical device or clinical diagnosis).
 */
enum class EcgRhythm(val code: Int) {
    INCONCLUSIVE(0),
    SINUS(1),
    LOW_HR(2),
    HIGH_HR(3),
    IRREGULAR(4),
    BORDERLINE(5);

    companion object {
        fun fromCode(code: Int?): EcgRhythm = entries.firstOrNull { it.code == code } ?: INCONCLUSIVE
    }
}

/** Summary produced by [Ecg.analyze] from a single-lead recording. */
data class EcgAnalysis(
    val hr: Int?,
    val minHr: Int?,
    val maxHr: Int?,
    val rhythm: EcgRhythm,
    val regularity: Int,
    val beats: Int
)

/**
 * A 30-second single-lead recording, like the watch's own ECG app makes: the finger on the
 * top key closes the circuit across the heart. Samples come about 500 a second.
 */
class Ecg {
    private val samples = ArrayList<Float>(20_000)
    private var firstAt = 0L
    private var lastAt = 0L
    private var settling = 0
    private var offSince = 0L

    val started get() = samples.isNotEmpty()
    val count get() = samples.size
    val seconds get() = if (samples.isEmpty()) 0f else (lastAt - firstAt) / 1000f
    val progress get() = (seconds / LENGTH).coerceIn(0f, 0.99f)
    val isDone get() = seconds >= LENGTH

    fun add(at: Long, mv: Float) {
        offSince = 0
        // The first two seconds after the finger lands are the circuit settling
        if (settling < SETTLE) {
            settling++
            return
        }
        if (samples.isEmpty()) firstAt = at
        lastAt = at
        samples += mv
    }

    /** A short lift is fine; a long one starts the recording again. */
    fun touchLost() {
        val now = System.currentTimeMillis()
        if (offSince == 0L) offSince = now
        if (now - offSince > 2000) {
            samples.clear()
            settling = 0
        }
    }

    /** The values, and the trace for the iPhone's PDF: microvolts at about 250 a second. */
    fun result(): Pair<Map<String, Number>, JSONObject>? {
        if (samples.size < 1000) return null
        val hz = samples.size / seconds
        val step = if (hz > 400) 2 else 1
        val trace = samples.chunked(step) { it.average().toFloat() }
        val rate = hz / step
        val clean = prepareForPdf(trace, rate)
        val analysis = analyzeClean(clean, rate)
        val bytes = ByteBuffer.allocate(clean.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        clean.forEach { bytes.putShort((it * 1000).roundToInt().coerceIn(-32767, 32767).toShort()) }
        val values = buildMap<String, Number> {
            put("seconds", seconds.roundToInt())
            analysis.hr?.let { put("hr", it) }
            put("rhythm", analysis.rhythm.code)
            put("regularity", analysis.regularity)
            put("beats", analysis.beats)
        }
        val extra = JSONObject()
            .put("hz", (rate * 10).roundToInt() / 10f)
            .put("trace", Base64.encodeToString(bytes.array(), Base64.NO_WRAP))
        return values to extra
    }

    companion object {
        const val LENGTH = 30f
        private const val SETTLE = 1000

        /** The trace minus its slow drift: each value less the average of the window around it. */
        fun withoutDrift(trace: List<Float>, hz: Float, windowSec: Float = 0.6f): List<Float> {
            val half = (hz * windowSec * 0.5f).toInt().coerceAtLeast(1)
            val sums = DoubleArray(trace.size + 1)
            trace.forEachIndexed { i, v -> sums[i + 1] = sums[i] + v }
            return trace.indices.map { i ->
                val from = maxOf(0, i - half)
                val to = minOf(trace.size, i + half + 1)
                (trace[i] - (sums[to] - sums[from]) / (to - from)).toFloat()
            }
        }

        /**
         * Zero-phase (forward-backward) biquad notch filter at [freqHz] to remove AC mains hum
         * (50 Hz or 60 Hz) without distorting QRS phase or peak amplitude.
         */
        fun notchZeroPhase(trace: List<Float>, hz: Float, freqHz: Float, q: Float = 10f): List<Float> {
            if (trace.size < 16 || hz <= freqHz * 2.1f) return trace
            val w0 = 2.0 * PI * freqHz / hz
            val cosW0 = cos(w0)
            val alpha = sin(w0) / (2.0 * q)
            val a0 = 1.0 + alpha
            val b0 = 1.0 / a0
            val b1 = (-2.0 * cosW0) / a0
            val b2 = 1.0 / a0
            val a1 = (-2.0 * cosW0) / a0
            val a2 = (1.0 - alpha) / a0

            fun pass(input: DoubleArray): DoubleArray {
                val out = DoubleArray(input.size)
                var x1 = input[0]
                var x2 = input[0]
                var y1 = input[0]
                var y2 = input[0]
                for (i in input.indices) {
                    val x0 = input[i]
                    val y0 = b0 * x0 + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
                    out[i] = y0
                    x2 = x1; x1 = x0
                    y2 = y1; y1 = y0
                }
                return out
            }

            val fwd = pass(DoubleArray(trace.size) { trace[it].toDouble() })
            fwd.reverse()
            val bwd = pass(fwd)
            bwd.reverse()
            return bwd.map { it.toFloat() }
        }

        /** Removes both 50 Hz and 60 Hz AC mains interference cleanly. */
        fun notchMains(trace: List<Float>, hz: Float): List<Float> =
            notchZeroPhase(notchZeroPhase(trace, hz, 50f), hz, 60f)

        /**
         * Prepares the trace for the iPhone's 10 mm/mV PDF and rhythm screening:
         * 1. Removes the Watch6 DC offset (>32.7 mV would otherwise saturate Int16 to a flat line)
         *    and slow baseline drift using a 0.8 s moving average that preserves P/QRS/T waves.
         * 2. Auto-flips inverted polarity (other wrist) using 1st/99th percentiles.
         * 3. Removes 50/60 Hz AC mains hum via zero-phase notch filtering.
         * 4. Applies a light 3-point binomial filter to remove ADC fuzz while keeping R-peaks sharp.
         */
        fun prepareForPdf(trace: List<Float>, hz: Float): List<Float> {
            if (trace.size < 10) return trace
            val detrended = withoutDrift(trace, hz, windowSec = 0.8f)
            val sorted = detrended.sorted()
            val up = sorted[(sorted.size * 0.99).toInt()]
            val down = -sorted[(sorted.size * 0.01).toInt()]
            val oriented = if (down > up * 1.3f) detrended.map { -it } else detrended
            val notched = notchMains(oriented, hz)
            return notched.indices.map { i ->
                val prev = notched[maxOf(0, i - 1)]
                val curr = notched[i]
                val next = notched[minOf(notched.size - 1, i + 1)]
                0.25f * prev + 0.5f * curr + 0.25f * next
            }
        }

        /**
         * Pan-Tompkins-style QRS R-peak detector on an already detrended, upright trace:
         * 1. 70 ms moving-average high-pass removes low-frequency T-waves and motion drift.
         * 2. Five-point derivative emphasizes steep QRS slopes over broad rounded T-waves.
         * 3. Squaring + 100 ms moving-window integration builds the QRS energy envelope.
         * 4. Thresholded against the robust 97th percentile (immune to single landing spikes),
         *    then snapped to the local R-peak maximum within ±60 ms.
         */
        internal fun detectRPeaks(signal: List<Float>, hz: Float): List<Int> {
            val n = signal.size
            if (n < (hz * 5).toInt()) return emptyList()

            // 1. Short high-pass (~70 ms window) to suppress T-waves and residual drift
            val halfHp = (hz * 0.035f).toInt().coerceAtLeast(1)
            val sums = DoubleArray(n + 1)
            for (i in 0 until n) sums[i + 1] = sums[i] + signal[i]
            val hp = FloatArray(n) { i ->
                val from = maxOf(0, i - halfHp)
                val to = minOf(n, i + halfHp + 1)
                (signal[i] - (sums[to] - sums[from]) / (to - from)).toFloat()
            }

            // 2. Five-point derivative + squaring
            val sq = DoubleArray(n)
            val scale = hz / 8.0
            for (i in 2 until n - 2) {
                val d = (-hp[i - 2] - 2.0 * hp[i - 1] + 2.0 * hp[i + 1] + hp[i + 2]) * scale
                sq[i] = d * d
            }

            // 3. Moving-window integration (~100 ms)
            val halfWin = (hz * 0.05f).toInt().coerceAtLeast(1)
            val sqSums = DoubleArray(n + 1)
            for (i in 0 until n) sqSums[i + 1] = sqSums[i] + sq[i]
            val mwi = DoubleArray(n) { i ->
                val from = maxOf(0, i - halfWin)
                val to = minOf(n, i + halfWin + 1)
                (sqSums[to] - sqSums[from]) / (to - from)
            }

            // 4. Robust 97th-percentile threshold
            val sortedMwi = mwi.sortedArray()
            val ref = sortedMwi[(n * 0.97).toInt().coerceIn(0, n - 1)]
            if (ref <= 1.0) return emptyList()
            val threshold = ref * 0.22
            val gap = (hz * 0.32f).toInt().coerceAtLeast(1)
            val snapHalf = (hz * 0.06f).toInt().coerceAtLeast(1)

            val peaks = mutableListOf<Int>()
            var i = 1
            while (i < n - 1) {
                if (mwi[i] > threshold && mwi[i] >= mwi[i - 1] && mwi[i] >= mwi[i + 1]) {
                    val end = minOf(n, i + gap)
                    var top = i
                    for (j in i + 1 until end) if (mwi[j] > mwi[top]) top = j
                    // Snap to exact R-peak in the original cleaned signal within ±60 ms
                    val rStart = maxOf(0, top - snapHalf)
                    val rEnd = minOf(n, top + snapHalf + 1)
                    var rIdx = rStart
                    for (j in rStart + 1 until rEnd) if (signal[j] > signal[rIdx]) rIdx = j
                    if (peaks.isEmpty() || rIdx - peaks.last() >= gap) peaks += rIdx
                    i = top + gap
                } else {
                    i++
                }
            }
            return peaks
        }

        /** Full rhythm screening on a raw trace (handles DC offset, drift, polarity, and mains hum). */
        fun analyze(trace: List<Float>, hz: Float): EcgAnalysis {
            if (trace.size < hz * 5) {
                return EcgAnalysis(null, null, null, EcgRhythm.INCONCLUSIVE, 0, 0)
            }
            return analyzeClean(prepareForPdf(trace, hz), hz)
        }

        /** Rhythm screening on a trace already prepared by [prepareForPdf]. */
        internal fun analyzeClean(clean: List<Float>, hz: Float): EcgAnalysis {
            if (clean.size < hz * 5) {
                return EcgAnalysis(null, null, null, EcgRhythm.INCONCLUSIVE, 0, 0)
            }

            val peaks = detectRPeaks(clean, hz)
            if (peaks.size < 6) {
                return EcgAnalysis(null, null, null, EcgRhythm.INCONCLUSIVE, 0, peaks.size)
            }

            // Physiological RR intervals in seconds (300 ms .. 2000 ms -> 30..200 bpm)
            val allRr = peaks.zipWithNext { a, b -> (b - a) / hz }
            val validRr = allRr.filter { it in 0.30f..2.00f }
            if (validRr.size < 6 || validRr.size < allRr.size * 0.65f) {
                return EcgAnalysis(null, null, null, EcgRhythm.INCONCLUSIVE, 0, peaks.size)
            }

            val sortedRr = validRr.sorted()
            val medianRr = sortedRr[sortedRr.size / 2]
            val hr = (60f / medianRr).roundToInt()
            if (hr !in 30..220) {
                return EcgAnalysis(null, null, null, EcgRhythm.INCONCLUSIVE, 0, peaks.size)
            }

            // Drop isolated missed-beat gaps (>1.65x median, i.e. 1 dropped QRS during a brief finger wobble)
            // when evaluating steady-state rhythm, while still counting them if too many beats were lost.
            val steadyRr = validRr.filter { it <= medianRr * 1.65f }
            if (steadyRr.size < 8 || steadyRr.size < validRr.size * 0.75f) {
                return EcgAnalysis(hr, null, null, EcgRhythm.INCONCLUSIVE, 0, peaks.size)
            }

            val sortedSteady = steadyRr.sorted()
            val p10Rr = sortedSteady[(sortedSteady.size * 0.10).toInt()]
            val p90Rr = sortedSteady[((sortedSteady.size - 1) * 0.90).toInt()]
            val minHr = (60f / p90Rr).roundToInt().coerceIn(30, 220)
            val maxHr = (60f / p10Rr).roundToInt().coerceIn(30, 220)

            fun windowMetrics(rr: List<Float>): Triple<Float, Float, Float> {
                val mean = rr.average()
                val med = rr.sorted()[rr.size / 2]
                val sdnn = sqrt(rr.sumOf { (it - mean) * (it - mean) } / (rr.size - 1))
                val cv = (sdnn / mean).toFloat()
                val rmssd = sqrt(rr.zipWithNext { a, b -> ((b - a) * (b - a)).toDouble() }.average())
                val nRmssd = (rmssd / mean).toFloat()
                val jumps = rr.zipWithNext { a, b -> abs(b - a) / med }
                val irreg = jumps.count { it > 0.16f }.toFloat() / jumps.size.coerceAtLeast(1)
                return Triple(cv, nRmssd, irreg)
            }

            // Evaluate the cleanest consecutive 12-beat window (if available) so a brief contact
            // wobble in one strip never falsely flags a regular sinus rhythm as AFib, while true
            // persistent AFib stays irregular across every window.
            val winSize = minOf(12, steadyRr.size)
            var best = windowMetrics(steadyRr)
            if (steadyRr.size > winSize) {
                for (start in 0..(steadyRr.size - winSize)) {
                    val m = windowMetrics(steadyRr.subList(start, start + winSize))
                    if (m.first < best.first) best = m
                }
            }
            val (cv, nRmssd, irregularRatio) = best
            val regularity = (100 - (cv * 260f).roundToInt()).coerceIn(0, 100)

            val rhythm = when {
                (cv >= 0.15f && irregularRatio >= 0.35f) ||
                    (nRmssd >= 0.18f && irregularRatio >= 0.35f) -> EcgRhythm.IRREGULAR
                cv >= 0.12f && irregularRatio >= 0.20f -> EcgRhythm.BORDERLINE
                hr < 50 -> EcgRhythm.LOW_HR
                hr > 100 -> EcgRhythm.HIGH_HR
                else -> EcgRhythm.SINUS
            }

            return EcgAnalysis(
                hr = hr,
                minHr = minHr,
                maxHr = maxHr,
                rhythm = rhythm,
                regularity = regularity,
                beats = peaks.size
            )
        }

        /** From the R peaks: the tall spikes, at least 0.3 s apart. */
        fun heartRate(trace: List<Float>, hz: Float): Int? = analyze(trace, hz).hr
    }
}
