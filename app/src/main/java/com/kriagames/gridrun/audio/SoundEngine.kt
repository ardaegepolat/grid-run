package com.kriagames.gridrun.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/**
 * Native procedural PCM audio engine using AudioTrack.
 * Zero external audio assets, low latency, and automatic background pause/resume.
 */
class SoundEngine(
    @Volatile var musicLevel: Int = 8,
    @Volatile var sfxLevel: Int = 8
) {
    private val sampleRate = 22050
    private val sfxExecutor = Executors.newSingleThreadExecutor()

    @Volatile private var isPaused = false
    @Volatile private var musicRunning = false
    private var musicThread: Thread? = null
    private var musicTrack: AudioTrack? = null

    // Pre-synthesized SFX PCM buffers (generated once for zero latency)
    private val softPopPcm: ShortArray by lazy { generateSoftPop() }
    private val scoreAbsorbPcm: ShortArray by lazy { generateScoreAbsorb() }
    private val gameOverPcm: ShortArray by lazy { generateGameOver() }

    private val lofiChords = arrayOf(
        doubleArrayOf(174.61, 220.00, 261.63, 329.63), // Fmaj7
        doubleArrayOf(164.81, 196.00, 246.94, 293.66), // Em7
        doubleArrayOf(146.83, 174.61, 220.00, 261.63), // Dm7
        doubleArrayOf(130.81, 164.81, 196.00, 246.94)  // Cmaj7
    )

    private val audioAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private val audioFormat: AudioFormat = AudioFormat.Builder()
        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
        .setSampleRate(sampleRate)
        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
        .build()

    fun setMusicVolume(level: Int) {
        musicLevel = level.coerceIn(0, 10)
        if (musicLevel > 0 && !musicRunning && !isPaused) {
            startMusic()
        }
    }

    fun setSfxVolume(level: Int) {
        sfxLevel = level.coerceIn(0, 10)
    }

    fun playSoftPop() {
        val vol = (sfxLevel / 10f) * 0.65f
        if (vol <= 0f || isPaused) return
        playOneShot(softPopPcm, vol)
    }

    fun playScoreAbsorb() {
        val vol = (sfxLevel / 10f) * 0.50f
        if (vol <= 0f || isPaused) return
        playOneShot(scoreAbsorbPcm, vol)
    }

    fun playGameOverCrumble() {
        val vol = (sfxLevel / 10f) * 0.60f
        if (vol <= 0f || isPaused) return
        playOneShot(gameOverPcm, vol)
    }

    fun playLineClearExplosion(linesCleared: Int, comboCount: Int) {
        val vol = (sfxLevel / 10f) * 0.72f
        if (vol <= 0f || isPaused) return
        sfxExecutor.execute {
            if (isPaused) return@execute
            val pcm = generateLineClear(linesCleared, comboCount)
            writeStaticTrack(pcm, vol)
        }
    }

    private fun playOneShot(basePcm: ShortArray, volume: Float) {
        sfxExecutor.execute {
            if (isPaused) return@execute
            writeStaticTrack(basePcm, volume)
        }
    }

    private fun writeStaticTrack(pcm: ShortArray, volume: Float) {
        if (pcm.isEmpty()) return
        try {
            val bytes = pcm.size * 2
            val track = AudioTrack.Builder()
                .setAudioAttributes(audioAttrs)
                .setAudioFormat(audioFormat)
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()

            track.write(pcm, 0, pcm.size)
            track.setVolume(volume.coerceIn(0f, 1f))
            track.play()

            val durationMs = (pcm.size * 1000L) / sampleRate + 60L
            Thread.sleep(durationMs)
            track.stop()
            track.release()
        } catch (_: Exception) {
            // Device audio hardware may be temporarily unavailable
        }
    }

    fun startMusic() {
        if (musicRunning || isPaused || musicLevel <= 0) return
        musicRunning = true
        musicThread = Thread({
            var step = 0
            val chordSamples = (sampleRate * 2.5).toInt()
            val buffer = ShortArray(chordSamples)

            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            ).coerceAtLeast(sampleRate)

            val track = try {
                AudioTrack.Builder()
                    .setAudioAttributes(audioAttrs)
                    .setAudioFormat(audioFormat)
                    .setBufferSizeInBytes(minBuf)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            } catch (_: Exception) {
                musicRunning = false
                return@Thread
            }

            musicTrack = track
            try {
                track.play()
                val chunkSize = 2048
                while (musicRunning && !isPaused) {
                    val lvl = musicLevel
                    if (lvl <= 0) {
                        Thread.sleep(150)
                        continue
                    }

                    val chord = lofiChords[step % lofiChords.size]
                    step++
                    synthesizeChord(chord, buffer)

                    val gain = (lvl / 10f) * 0.24f
                    track.setVolume(gain.coerceIn(0f, 1f))

                    var offset = 0
                    while (offset < buffer.size && musicRunning && !isPaused) {
                        val toWrite = minOf(chunkSize, buffer.size - offset)
                        track.write(buffer, offset, toWrite)
                        offset += toWrite
                    }
                }
            } catch (_: Exception) {
                // Interrupted or released
            } finally {
                try {
                    track.stop()
                    track.release()
                } catch (_: Exception) {}
                if (musicTrack === track) musicTrack = null
                musicRunning = false
            }
        }, "GridRun-Music").apply {
            isDaemon = true
            start()
        }
    }

    fun pause() {
        isPaused = true
        musicRunning = false
        try {
            musicTrack?.pause()
            musicTrack?.flush()
        } catch (_: Exception) {}
    }

    fun resume() {
        isPaused = false
        if (musicLevel > 0 && !musicRunning) {
            startMusic()
        }
    }

    fun release() {
        pause()
        musicThread?.interrupt()
        musicThread = null
        sfxExecutor.shutdownNow()
    }

    // ---- DSP Synthesis Helpers ----

    private fun generateSoftPop(): ShortArray {
        val len = (sampleRate * 0.07).toInt()
        val out = ShortArray(len)
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val p = (i.toDouble() / len).coerceIn(0.0, 1.0)
            // Exponential pitch drop 440Hz -> 250Hz
            val freq = 440.0 * (250.0 / 440.0).pow(p)
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 48.0) * (1.0 - exp(-t * 400.0))
            out[i] = (sin(phase) * env * 22000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateScoreAbsorb(): ShortArray {
        val len = (sampleRate * 0.14).toInt()
        val out = ShortArray(len)
        var phase = 0.0
        for (i in 0 until len) {
            val t = i.toDouble() / sampleRate
            val p = i.toDouble() / len
            // Rising chime 880Hz -> 1320Hz
            val freq = 880.0 * (1320.0 / 880.0).pow(p)
            phase += 2.0 * PI * freq / sampleRate
            val env = exp(-t * 24.0) * (1.0 - exp(-t * 300.0))
            out[i] = (sin(phase) * env * 19000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        return out
    }

    private fun generateGameOver(): ShortArray {
        val notes = doubleArrayOf(261.63, 220.00, 174.61) // C4, A3, F3
        val totalLen = (sampleRate * 0.72).toInt()
        val out = DoubleArray(totalLen)

        notes.forEachIndexed { idx, freq ->
            val start = (idx * 0.11 * sampleRate).toInt()
            val dur = (0.42 * sampleRate).toInt()
            var phase = 0.0
            for (j in 0 until dur) {
                val pos = start + j
                if (pos >= totalLen) break
                val t = j.toDouble() / sampleRate
                val p = j.toDouble() / dur
                val f = freq * (0.65).pow(p * 0.85)
                phase += 2.0 * PI * f / sampleRate
                val tri = 2.0 / PI * kotlin.math.asin(sin(phase))
                val attack = (t / 0.04).coerceIn(0.0, 1.0)
                val decay = exp(-t * 5.2)
                out[pos] += tri * attack * decay * 0.42
            }
        }

        return ShortArray(totalLen) {
            (out[it] * 26000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun generateLineClear(linesCleared: Int, comboCount: Int): ShortArray {
        val totalLen = (sampleRate * 0.46).toInt()
        val out = DoubleArray(totalLen)

        // 1. Sub thump body (220Hz -> 55Hz)
        var subPhase = 0.0
        val subLen = (sampleRate * 0.18).toInt()
        for (i in 0 until subLen) {
            val t = i.toDouble() / sampleRate
            val p = i.toDouble() / subLen
            val f = 220.0 * (55.0 / 220.0).pow(p)
            subPhase += 2.0 * PI * f / sampleRate
            val tri = 2.0 / PI * kotlin.math.asin(sin(subPhase))
            val env = exp(-t * 18.0)
            out[i] += tri * env * 0.55
        }

        // 2. Ascending major arpeggio chimes
        val baseFreq = 523.25 * 1.059463.pow(minOf(12, maxOf(0, comboCount - 1) * 2).toDouble())
        val intervals = doubleArrayOf(1.0, 1.25, 1.5, 1.875, 2.0)
        val notesToPlay = (linesCleared + 2).coerceIn(3, 5)
        for (n in 0 until notesToPlay) {
            val start = (n * 0.042 * sampleRate).toInt()
            val dur = (0.22 * sampleRate).toInt()
            val mult = if (n >= 4) 2.0 else 1.0
            val fStart = baseFreq * intervals[n % intervals.size] * mult
            var phase = 0.0
            for (j in 0 until dur) {
                val pos = start + j
                if (pos >= totalLen) break
                val t = j.toDouble() / sampleRate
                val f = fStart * (1.0 + 0.08 * (j.toDouble() / dur))
                phase += 2.0 * PI * f / sampleRate
                val wave = if (n % 2 == 0) sin(phase) else (2.0 / PI * kotlin.math.asin(sin(phase)))
                val attack = (t / 0.015).coerceIn(0.0, 1.0)
                val env = attack * exp(-t * 14.0)
                out[pos] += wave * env * 0.28
            }
        }

        // 3. Soft sparkle noise burst
        val noiseLen = (sampleRate * 0.12).toInt()
        var prev = 0.0
        for (i in 0 until noiseLen) {
            val t = i.toDouble() / sampleRate
            val n = Random.nextDouble(-1.0, 1.0)
            val hp = n - prev * 0.72
            prev = n
            out[i] += hp * exp(-t * 30.0) * 0.14
        }

        return ShortArray(totalLen) {
            (out[it] * 26000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun synthesizeChord(freqs: DoubleArray, out: ShortArray) {
        val len = out.size
        val sr = sampleRate.toDouble()
        var lpState = 0.0
        val phases = DoubleArray(freqs.size)

        for (i in 0 until len) {
            val t = i / sr
            var mix = 0.0
            for (n in freqs.indices) {
                val delay = n * 0.06
                val localT = t - delay
                if (localT < 0.0) continue
                val f = freqs[n]
                phases[n] += 2.0 * PI * f / sr
                val wave = if (n == 0) sin(phases[n]) else (sin(phases[n]) * 0.75 + sin(phases[n] * 2.0) * 0.15)
                val attack = (localT / 0.14).coerceIn(0.0, 1.0)
                val decay = exp(-localT * 1.45)
                mix += wave * attack * decay * 0.28
            }
            // Warm tape low-pass filter
            lpState += (mix - lpState) * 0.22
            out[i] = (lpState * 28000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
    }
}
