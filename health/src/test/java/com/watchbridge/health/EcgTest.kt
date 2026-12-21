package com.watchbridge.health

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

class EcgTest {

    private val hz = 250f

    /** Synthesizes a 30-second single-lead ECG with sharp Gaussian QRS spikes at given RR intervals. */
    private fun synthTrace(
        rrSec: List<Float>,
        dcOffsetMv: Float = 0f,
        driftMv: Float = 0f,
        hum50HzMv: Float = 0f,
        inverted: Boolean = false,
        noisyFirstSeconds: Float = 0f
    ): List<Float> {
        val totalSec = rrSec.sum()
        val n = (totalSec * hz).toInt()
        val beatTimes = mutableListOf<Float>()
        var t = 0.4f
        for (rr in rrSec) {
            if (t < totalSec - 0.2f) beatTimes += t
            t += rr
        }
        val sign = if (inverted) -1f else 1f
        return List(n) { i ->
            val sec = i / hz
            var v = dcOffsetMv + driftMv * (sec / totalSec)
            if (hum50HzMv > 0f) v += hum50HzMv * sin(2.0 * PI * 50.0 * sec).toFloat()
            if (noisyFirstSeconds > 0f && sec < noisyFirstSeconds) {
                v += 4.5f * sin(2.0 * PI * 1.3 * sec).toFloat()
            }
            for (bt in beatTimes) {
                val dt = sec - bt
                if (abs(dt) < 0.25f) {
                    // Sharp R peak (+1.2 mV) + S dip (-0.3 mV) + gentle T wave (+0.25 mV)
                    v += sign * (1.2f * exp(-(dt * dt) / (2f * 0.012f * 0.012f)) -
                        0.3f * exp(-((dt - 0.028f) * (dt - 0.028f)) / (2f * 0.010f * 0.010f)) +
                        0.25f * exp(-((dt - 0.20f) * (dt - 0.20f)) / (2f * 0.035f * 0.035f)))
                }
            }
            v
        }
    }

    @Test
    fun removesWatch6LargeDcOffsetAndDriftForPdf() {
        // Watch6 raw ECG can have >40 mV DC offset + 7 mV drift, which previously clipped Int16 to a flat line
        val rr = List(35) { 60f / 70f }
        val raw = synthTrace(rr, dcOffsetMv = 48.0f, driftMv = 7.0f, hum50HzMv = 0.12f)
        val clean = Ecg.prepareForPdf(raw, hz)

        val maxAbs = clean.maxOf { abs(it) }
        assertTrue("Clean trace should fit comfortably in ±5 mV, was $maxAbs", maxAbs in 0.5f..5.0f)

        val analysis = Ecg.analyze(raw, hz)
        assertNotNull(analysis.hr)
        assertTrue("Expected ~70 bpm, got ${analysis.hr}", analysis.hr!! in 68..72)
        assertEquals(EcgRhythm.SINUS, analysis.rhythm)
        assertTrue("Expected high regularity, got ${analysis.regularity}", analysis.regularity >= 90)
    }

    @Test
    fun notchMainsSuppresses50HzHum() {
        val pureHum = List((hz * 5).toInt()) { i -> 0.5f * sin(2.0 * PI * 50.0 * (i / hz)).toFloat() }
        val filtered = Ecg.notchMains(pureHum, hz)
        // Check middle section away from boundary transients
        val mid = filtered.subList(250, filtered.size - 250)
        val peakRemaining = mid.maxOf { abs(it) }
        assertTrue("50 Hz hum should drop below 0.05 mV, was $peakRemaining", peakRemaining < 0.05f)
    }

    @Test
    fun detectsInvertedWristPolarity() {
        val rr = List(35) { 60f / 72f }
        val inverted = synthTrace(rr, dcOffsetMv = 25f, inverted = true)
        val clean = Ecg.prepareForPdf(inverted, hz)
        val sorted = clean.sorted()
        val up = sorted[(sorted.size * 0.99).toInt()]
        val down = -sorted[(sorted.size * 0.01).toInt()]
        assertTrue("Inverted trace should be flipped upright (up=$up, down=$down)", up > down)
        assertEquals(EcgRhythm.SINUS, Ecg.analyze(inverted, hz).rhythm)
    }

    @Test
    fun classifiesLowAndHighHeartRates() {
        val lowTrace = synthTrace(List(22) { 60f / 44f })
        val low = Ecg.analyze(lowTrace, hz)
        assertEquals(EcgRhythm.LOW_HR, low.rhythm)
        assertTrue(low.hr!! in 42..46)

        val highTrace = synthTrace(List(58) { 60f / 118f })
        val high = Ecg.analyze(highTrace, hz)
        assertEquals(EcgRhythm.HIGH_HR, high.rhythm)
        assertTrue(high.hr!! in 115..121)
    }

    @Test
    fun flagsIrregularAfibLikeRhythm() {
        val pattern = listOf(0.58f, 0.96f, 0.64f, 1.12f, 0.55f, 0.89f, 0.62f, 1.05f, 0.71f, 0.52f)
        val rr = List(36) { pattern[it % pattern.size] }
        val irregular = synthTrace(rr, dcOffsetMv = 30f, driftMv = 5f)
        val analysis = Ecg.analyze(irregular, hz)
        assertEquals(EcgRhythm.IRREGULAR, analysis.rhythm)
    }

    @Test
    fun ignoresOpeningFingerLandingWobble() {
        val rr = List(35) { 60f / 70f }
        val trace = synthTrace(rr, dcOffsetMv = 40f, driftMv = 6f, noisyFirstSeconds = 4f)
        val analysis = Ecg.analyze(trace, hz)
        assertEquals(EcgRhythm.SINUS, analysis.rhythm)
        assertTrue("Expected ~70 bpm, got ${analysis.hr}", analysis.hr!! in 68..72)
    }

    @Test
    fun doesNotDoubleTriggerTallTWavesAsAfib() {
        // Resting ~60 bpm sinus rhythm with gentle respiratory sinus arrhythmia and tall broad T-waves
        val rr = List(30) { i -> 1.0f + 0.06f * sin(2.0 * PI * i / 6.0).toFloat() }
        val base = synthTrace(rr, dcOffsetMv = 35f, driftMv = 4f)
        // Add extra-tall broad T-waves (0.55 mV, 50 ms width) that fooled raw amplitude thresholds
        val beatTimes = mutableListOf<Float>()
        var t = 0.4f
        for (r in rr) { beatTimes += t; t += r }
        val withTallT = base.mapIndexed { i, v ->
            val sec = i / hz
            var extra = 0f
            for (bt in beatTimes) {
                val dt = sec - (bt + 0.26f)
                if (abs(dt) < 0.16f) extra += 0.45f * exp(-(dt * dt) / (2f * 0.045f * 0.045f))
            }
            v + extra
        }
        val analysis = Ecg.analyze(withTallT, hz)
        assertEquals(EcgRhythm.SINUS, analysis.rhythm)
        assertTrue("Expected ~60 bpm, got ${analysis.hr}", analysis.hr!! in 57..63)
        assertTrue("Expected regularity >= 80, got ${analysis.regularity}", analysis.regularity >= 80)
    }
}
