package com.phoneuse.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt

/**
 * Lightweight on-device speaker verification ("Voice Lock").
 * Extracts an L2-normalized 24-dimensional spectral/prosodic voiceprint vector from 16 kHz PCM audio
 * and gates voice triggers with a cosine-similarity threshold. Zero cloud calls or external models required.
 */
object VoiceLock {
    const val SAMPLE_RATE = 16_000
    const val EMBEDDING_DIM = 24
    const val DEFAULT_THRESHOLD = 0.78f
    private const val FRAME_SIZE = 512
    private const val FRAME_HOP = 256
    private const val BANDS = 16

    /**
     * Extracts a normalized [EMBEDDING_DIM]-element voiceprint embedding from mono PCM [samples].
     * Returns null if audio is too short or effectively silent.
     */
    fun extractEmbedding(samples: ShortArray): FloatArray? {
        if (samples.size < FRAME_SIZE) return null
        val norm = FloatArray(samples.size) { samples[it] / 32768f }

        // Check overall energy so pure silence cannot enroll or match.
        var totalEnergy = 0.0
        for (x in norm) totalEnergy += x * x
        val rms = sqrt(totalEnergy / norm.size)
        if (rms < 0.004) return null

        val bandMeans = DoubleArray(BANDS)
        val bandVars = DoubleArray(4) // coarse energy variance across quartiles
        var zcrSum = 0.0
        var centroidSum = 0.0
        var rolloffSum = 0.0
        var peakSum = 0.0
        var frames = 0

        val frameBands = DoubleArray(BANDS)
        val bandEdges = logBandEdges(BANDS, FRAME_SIZE / 2)

        var start = 0
        while (start + FRAME_SIZE <= norm.size) {
            // Windowed frame + zero-crossing rate + peak
            var frameEnergy = 0.0
            var zcr = 0
            var peak = 0.0
            for (i in 0 until FRAME_SIZE) {
                val s = norm[start + i]
                frameEnergy += s * s
                val a = abs(s).toDouble()
                if (a > peak) peak = a
                if (i > 0 && ((norm[start + i - 1] >= 0f) != (s >= 0f))) zcr++
            }
            if (frameEnergy / FRAME_SIZE > 0.00008) {
                frames++
                zcrSum += zcr.toDouble() / FRAME_SIZE
                peakSum += peak

                // Compute coarse DFT band energies using Goertzel-like sampled bins
                var magSum = 0.0
                var weightedSum = 0.0
                for (b in 0 until BANDS) {
                    val kLow = bandEdges[b]
                    val kHigh = bandEdges[b + 1].coerceAtLeast(kLow + 1)
                    val kMid = (kLow + kHigh) / 2
                    val omega = 2.0 * PI * kMid / FRAME_SIZE
                    var re = 0.0
                    var im = 0.0
                    // Sub-sampled Hann-windowed correlation for fast on-device extraction
                    var i = 0
                    while (i < FRAME_SIZE) {
                        val w = 0.5 * (1.0 - cos(2.0 * PI * i / (FRAME_SIZE - 1)))
                        val x = norm[start + i] * w
                        re += x * cos(omega * i)
                        im -= x * kotlin.math.sin(omega * i)
                        i += 2
                    }
                    val e = ln(1.0 + sqrt(re * re + im * im))
                    frameBands[b] = e
                    bandMeans[b] += e
                    magSum += e
                    weightedSum += e * (b + 1)
                }
                if (magSum > 1e-6) {
                    centroidSum += weightedSum / (magSum * BANDS)
                    var cum = 0.0
                    var rollIdx = BANDS
                    for (b in 0 until BANDS) {
                        cum += frameBands[b]
                        if (cum >= 0.85 * magSum) {
                            rollIdx = b + 1
                            break
                        }
                    }
                    rolloffSum += rollIdx.toDouble() / BANDS
                }
                for (q in 0 until 4) {
                    var qSum = 0.0
                    for (b in (q * 4) until (q * 4 + 4)) qSum += frameBands[b]
                    bandVars[q] += (qSum / 4.0) * (qSum / 4.0)
                }
            }
            start += FRAME_HOP
        }

        if (frames < 3) return null

        val out = FloatArray(EMBEDDING_DIM)
        for (b in 0 until BANDS) {
            out[b] = (bandMeans[b] / frames).toFloat()
        }
        for (q in 0 until 4) {
            var qMean = 0.0
            for (b in (q * 4) until (q * 4 + 4)) qMean += bandMeans[b] / frames
            qMean /= 4.0
            val variance = (bandVars[q] / frames - qMean * qMean).coerceAtLeast(0.0)
            out[16 + q] = sqrt(variance).toFloat()
        }
        out[20] = (zcrSum / frames).toFloat()
        out[21] = (centroidSum / frames).toFloat()
        out[22] = (rolloffSum / frames).toFloat()
        out[23] = (peakSum / frames).toFloat()
        return l2Normalize(out)
    }

    /** Averages multiple enrollment embeddings into a single L2-normalized owner voiceprint. */
    fun enroll(embeddings: List<FloatArray>): FloatArray? {
        if (embeddings.isEmpty()) return null
        val dim = embeddings.first().size
        if (dim == 0 || embeddings.any { it.size != dim }) return null
        val avg = FloatArray(dim)
        for (emb in embeddings) {
            for (i in 0 until dim) avg[i] += emb[i]
        }
        val count = embeddings.size.toFloat()
        for (i in 0 until dim) avg[i] /= count
        return l2Normalize(avg)
    }

    /** Cosine similarity in [-1f, 1f] between two vectors. */
    fun cosineSimilarity(a: FloatArray, b: FloatArray): Float {
        if (a.isEmpty() || a.size != b.size) return 0f
        var dot = 0.0
        var normA = 0.0
        var normB = 0.0
        for (i in a.indices) {
            dot += a[i] * b[i]
            normA += a[i] * a[i]
            normB += b[i] * b[i]
        }
        val denom = sqrt(normA) * sqrt(normB)
        return if (denom <= 1e-8) 0f else (dot / denom).toFloat().coerceIn(-1f, 1f)
    }

    /** Returns true when [candidate] matches [enrolled] at or above [threshold]. */
    fun isMatch(
        candidate: FloatArray,
        enrolled: FloatArray,
        threshold: Float = DEFAULT_THRESHOLD,
    ): Boolean = cosineSimilarity(candidate, enrolled) >= threshold

    fun l2Normalize(v: FloatArray): FloatArray {
        var sum = 0.0
        for (x in v) sum += x * x
        val norm = sqrt(sum).toFloat()
        if (norm <= 1e-8f) return v.copyOf()
        return FloatArray(v.size) { v[it] / norm }
    }

    fun serializeEmbedding(v: FloatArray): String = v.joinToString(",") { "%.6f".format(it) }

    fun deserializeEmbedding(raw: String?): FloatArray? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split(',').mapNotNull { it.trim().toFloatOrNull() }
        if (parts.size != EMBEDDING_DIM) return null
        return parts.toFloatArray()
    }

    private fun logBandEdges(bands: Int, maxBin: Int): IntArray {
        val edges = IntArray(bands + 1)
        val minHz = 80.0
        val maxHz = (SAMPLE_RATE / 2.0).coerceAtLeast(minHz + 100.0)
        val logMin = ln(minHz)
        val logMax = ln(maxHz)
        for (i in 0..bands) {
            val hz = kotlin.math.exp(logMin + (logMax - logMin) * i / bands)
            edges[i] = (hz / maxHz * maxBin).toInt().coerceIn(1, maxBin)
        }
        return edges
    }

    /** Records a short mono 16 kHz PCM clip on-device. Caller must hold RECORD_AUDIO permission. */
    @SuppressLint("MissingPermission")
    suspend fun recordSample(durationMs: Long = 2200L): ShortArray? = withContext(Dispatchers.IO) {
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuf <= 0) return@withContext null
        val totalSamples = ((SAMPLE_RATE * durationMs) / 1000L).toInt().coerceAtLeast(FRAME_SIZE * 4)
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.MIC,
                SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, FRAME_SIZE * 4),
            )
        }.getOrNull() ?: return@withContext null

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return@withContext null
        }

        val out = ShortArray(totalSamples)
        var offset = 0
        try {
            recorder.startRecording()
            while (offset < totalSamples) {
                val read = recorder.read(out, offset, (totalSamples - offset).coerceAtMost(1024))
                if (read <= 0) break
                offset += read
            }
        } catch (_: Exception) {
            return@withContext null
        } finally {
            runCatching { recorder.stop() }
            runCatching { recorder.release() }
        }
        if (offset < FRAME_SIZE * 2) null else out.copyOf(offset)
    }
}
