package com.rydecam.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import com.rydecam.app.R
import kotlin.math.PI
import kotlin.math.sin

/**
 * Shared automotive acoustic alert synthesizer for RydeCam Android.
 *
 * Uses AudioTrack on the Media stream (USAGE_MEDIA / CONTENT_TYPE_SONIFICATION) so warning
 * chimes remain audible even when the device is on Vibrate/Silent notification mode, with a
 * ToneGenerator(STREAM_MUSIC) fallback for maximum OEM device compatibility.
 */
object SpeedAlertPlayer {

    private const val SAMPLE_RATE = 44100
    private const val OVERSPEED_DEBOUNCE_MS = 2500L
    private const val SIGN_DETECT_DEBOUNCE_MS = 1200L

    @Volatile
    private var lastOverspeedTimeMs: Long = 0L

    @Volatile
    private var lastSignChimeTimeMs: Long = 0L

    /**
     * Plays the dual-tone automotive overspeed warning chime (880 Hz A5 -> 1174.66 Hz D6).
     *
     * @param context Android context used to inspect Media volume state
     * @param force When true, bypasses the 2.5s debounce interval (used for Test Chime)
     * @return Short status text for UI feedback ("Playing…", "Media vol 0", or "Throttled")
     */
    fun playOverspeedChime(context: Context, force: Boolean = false): String {
        val now = System.currentTimeMillis()
        if (!force && now - lastOverspeedTimeMs < OVERSPEED_DEBOUNCE_MS) {
            return context.getString(R.string.audio_chime_throttled)
        }
        lastOverspeedTimeMs = now

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val isMediaMuted = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

        val pcm = buildOverspeedPcm()
        playPcmAsync(
            pcm = pcm,
            holdMs = 520L,
            fallbackTone = ToneGenerator.TONE_PROP_BEEP2,
            fallbackDurationMs = 260
        )

        return if (isMediaMuted) {
            context.getString(R.string.audio_chime_muted)
        } else {
            context.getString(R.string.audio_chime_playing)
        }
    }

    /**
     * Plays a soft single-tone confirmation chime (1046.5 Hz C6) when a new speed limit sign
     * is recognized optically or changed manually.
     */
    fun playSignDetectedChime(context: Context) {
        val now = System.currentTimeMillis()
        if (now - lastSignChimeTimeMs < SIGN_DETECT_DEBOUNCE_MS) return
        lastSignChimeTimeMs = now

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) == 0) return

        val pcm = buildSignDetectedPcm()
        playPcmAsync(
            pcm = pcm,
            holdMs = 340L,
            fallbackTone = ToneGenerator.TONE_PROP_BEEP,
            fallbackDurationMs = 140
        )
    }

    private fun buildOverspeedPcm(): ShortArray {
        val tone1Samples = (SAMPLE_RATE * 0.11).toInt()
        val gapSamples = (SAMPLE_RATE * 0.03).toInt()
        val tone2Samples = (SAMPLE_RATE * 0.18).toInt()
        val pcm = ShortArray(tone1Samples + gapSamples + tone2Samples)

        writeSineTone(
            buffer = pcm,
            offset = 0,
            sampleCount = tone1Samples,
            frequencyHz = 880.0,
            amplitude = 0.85,
            attackSeconds = 0.012,
            releaseSeconds = 0.025
        )

        writeSineTone(
            buffer = pcm,
            offset = tone1Samples + gapSamples,
            sampleCount = tone2Samples,
            frequencyHz = 1174.66,
            amplitude = 0.90,
            attackSeconds = 0.012,
            releaseSeconds = 0.04
        )

        return pcm
    }

    private fun buildSignDetectedPcm(): ShortArray {
        val sampleCount = (SAMPLE_RATE * 0.18).toInt()
        val pcm = ShortArray(sampleCount)
        writeSineTone(
            buffer = pcm,
            offset = 0,
            sampleCount = sampleCount,
            frequencyHz = 1046.5,
            amplitude = 0.55,
            attackSeconds = 0.015,
            releaseSeconds = 0.06
        )
        return pcm
    }

    private fun writeSineTone(
        buffer: ShortArray,
        offset: Int,
        sampleCount: Int,
        frequencyHz: Double,
        amplitude: Double,
        attackSeconds: Double,
        releaseSeconds: Double
    ) {
        val attackSamples = (SAMPLE_RATE * attackSeconds).toInt().coerceAtLeast(1)
        val releaseSamples = (SAMPLE_RATE * releaseSeconds).toInt().coerceAtLeast(1)

        for (i in 0 until sampleCount) {
            val env = when {
                i < attackSamples -> i.toDouble() / attackSamples
                i > sampleCount - releaseSamples -> (sampleCount - i).toDouble() / releaseSamples
                else -> 1.0
            }.coerceIn(0.0, 1.0)
            val sample = sin(2.0 * PI * frequencyHz * i / SAMPLE_RATE) * env * amplitude
            buffer[offset + i] = (sample * Short.MAX_VALUE)
                .toInt()
                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                .toShort()
        }
    }

    private fun playPcmAsync(
        pcm: ShortArray,
        holdMs: Long,
        fallbackTone: Int,
        fallbackDurationMs: Int
    ) {
        Thread {
            var playedWithTrack = false
            var track: AudioTrack? = null
            try {
                val bufferBytes = pcm.size * 2
                val attributes = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                val format = AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(SAMPLE_RATE)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()

                track = AudioTrack.Builder()
                    .setAudioAttributes(attributes)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()

                if (track.state == AudioTrack.STATE_INITIALIZED) {
                    track.write(pcm, 0, pcm.size)
                    track.setVolume(1.0f)
                    track.play()
                    playedWithTrack = true
                    Thread.sleep(holdMs)
                }
            } catch (_: Exception) {
                playedWithTrack = false
            } finally {
                try {
                    track?.stop()
                } catch (_: Exception) {
                }
                try {
                    track?.release()
                } catch (_: Exception) {
                }
            }

            if (!playedWithTrack) {
                try {
                    val tone = ToneGenerator(AudioManager.STREAM_MUSIC, 95)
                    tone.startTone(fallbackTone, fallbackDurationMs)
                    Handler(Looper.getMainLooper()).postDelayed({
                        try {
                            tone.release()
                        } catch (_: Exception) {
                        }
                    }, fallbackDurationMs + 140L)
                } catch (_: Exception) {
                }
            }
        }.start()
    }
}
