package me.dmitritrofimov.reminder.shared.alarm

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import me.dmitritrofimov.reminder.shared.model.ReminderLevel

/**
 * Plays alarm/siren audio and haptics for Level 2 ([ReminderLevel.ALARM]) and Level 3 ([ReminderLevel.CRITICAL]).
 * For Level 3, saves the original `STREAM_ALARM` volume once before boosting and always restores it on [stop].
 */
class AlarmPlaybackController(
    private val context: Context,
) {
    private val audioManager by lazy {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mediaPlayer: MediaPlayer? = null
    private var sirenJob: Job? = null
    private var focusRequest: AudioFocusRequest? = null

    private val volumeBoosted = AtomicBoolean(false)
    @Volatile
    private var savedAlarmVolume: Int = -1

    @Synchronized
    fun start(level: ReminderLevel) {
        stopAudioAndVibrationOnly()
        requestAlarmAudioFocus()

        when (level) {
            ReminderLevel.GENTLE -> Unit
            ReminderLevel.ALARM -> {
                startVibration(critical = false)
                startStandardAlarmAudio()
            }
            ReminderLevel.CRITICAL -> {
                boostAlarmVolumeIfNeeded()
                startVibration(critical = true)
                startCriticalSirenAudio()
            }
        }
    }

    @Synchronized
    fun stop() {
        stopAudioAndVibrationOnly()
        restoreAlarmVolumeIfBoosted()
        abandonAlarmAudioFocus()
    }

    private fun stopAudioAndVibrationOnly() {
        sirenJob?.cancel()
        sirenJob = null

        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
                mp.reset()
                mp.release()
            }
        }
        mediaPlayer = null

        runCatching { vibrator?.cancel() }
    }

    private fun boostAlarmVolumeIfNeeded() {
        if (volumeBoosted.compareAndSet(false, true)) {
            runCatching {
                savedAlarmVolume = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                if (maxVol > 0) {
                    audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxVol, 0)
                }
            }.onFailure { err ->
                Log.w(TAG, "Unable to boost alarm stream volume", err)
                volumeBoosted.set(false)
                savedAlarmVolume = -1
            }
        }
    }

    private fun restoreAlarmVolumeIfBoosted() {
        if (volumeBoosted.compareAndSet(true, false)) {
            val previous = savedAlarmVolume
            savedAlarmVolume = -1
            if (previous >= 0) {
                runCatching {
                    audioManager.setStreamVolume(AudioManager.STREAM_ALARM, previous, 0)
                }.onFailure { err ->
                    Log.w(TAG, "Unable to restore previous alarm stream volume", err)
                }
            }
        }
    }

    private fun requestAlarmAudioFocus() {
        val attrs = alarmAudioAttributes()
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setWillPauseWhenDucked(false)
            .build()
        focusRequest = req
        runCatching { audioManager.requestAudioFocus(req) }
    }

    private fun abandonAlarmAudioFocus() {
        focusRequest?.let { req ->
            runCatching { audioManager.abandonAudioFocusRequest(req) }
        }
        focusRequest = null
    }

    private fun startStandardAlarmAudio() {
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        if (uri != null) {
            val started = runCatching {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(alarmAudioAttributes())
                    setDataSource(context, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                mediaPlayer = mp
                true
            }.getOrDefault(false)
            if (started) return
        }
        // Fallback synthesized pleasant alarm chime if device has no default ringtone (e.g. Wear OS watch)
        startSynthesizedLoop(critical = false)
    }

    private fun startCriticalSirenAudio() {
        startSynthesizedLoop(critical = true)
    }

    private fun startSynthesizedLoop(critical: Boolean) {
        sirenJob = scope.launch {
            val sampleRate = 24_000
            val minBuf = AudioTrack.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(4096)

            val track = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(alarmAudioAttributes())
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setBufferSizeInBytes(minBuf * 2)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
            }.getOrNull() ?: return@launch

            val chunkSamples = sampleRate / 10 // 100 ms chunks
            val buffer = ShortArray(chunkSamples)
            var totalSamples = 0L

            try {
                track.play()
                while (isActive) {
                    if (critical) {
                        fillCriticalSirenChunk(buffer, sampleRate, totalSamples)
                    } else {
                        fillGentleAlarmChimeChunk(buffer, sampleRate, totalSamples)
                    }
                    totalSamples += chunkSamples
                    val written = track.write(buffer, 0, buffer.size)
                    if (written < 0) break
                }
            } catch (e: Exception) {
                Log.w(TAG, "AudioTrack synthesis interrupted", e)
            } finally {
                runCatching {
                    track.pause()
                    track.flush()
                    track.stop()
                    track.release()
                }
            }
        }
    }

    private fun fillCriticalSirenChunk(buffer: ShortArray, sampleRate: Int, startSample: Long) {
        // Urgent alternating high-salience dual-tone siren with 3.5 s smooth ramp from 55% to 100%.
        val rampSamples = sampleRate * 3.5
        val cycleSeconds = 1.10
        for (i in buffer.indices) {
            val sampleIdx = startSample + i
            val t = sampleIdx.toDouble() / sampleRate
            val ramp = (0.55 + 0.45 * (sampleIdx / rampSamples).coerceIn(0.0, 1.0))
            val phaseInCycle = t % cycleSeconds
            val sampleValue = when {
                phaseInCycle < 0.38 -> {
                    val sweep = 880.0 + (phaseInCycle / 0.38) * 440.0 // 880 Hz -> 1320 Hz
                    0.75 * sin(2.0 * PI * sweep * t) + 0.25 * sin(2.0 * PI * (sweep * 2.0) * t)
                }
                phaseInCycle < 0.46 -> 0.0
                phaseInCycle < 0.84 -> {
                    val sweep = 1320.0 - ((phaseInCycle - 0.46) / 0.38) * 440.0 // 1320 Hz -> 880 Hz
                    0.75 * sin(2.0 * PI * sweep * t) + 0.25 * sin(2.0 * PI * (sweep * 2.0) * t)
                }
                else -> 0.0
            }
            buffer[i] = (sampleValue * ramp * Short.MAX_VALUE * 0.92).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun fillGentleAlarmChimeChunk(buffer: ShortArray, sampleRate: Int, startSample: Long) {
        // Clean two-note chime every 1.4 seconds (587 Hz D5 -> 880 Hz A5).
        val cycleSeconds = 1.40
        for (i in buffer.indices) {
            val t = (startSample + i).toDouble() / sampleRate
            val phase = t % cycleSeconds
            val sampleValue = when {
                phase < 0.22 -> {
                    val env = sin(PI * (phase / 0.22))
                    env * (0.8 * sin(2.0 * PI * 587.33 * t) + 0.2 * sin(2.0 * PI * 1174.66 * t))
                }
                phase in 0.28..0.55 -> {
                    val env = sin(PI * ((phase - 0.28) / 0.27))
                    env * (0.8 * sin(2.0 * PI * 880.0 * t) + 0.2 * sin(2.0 * PI * 1760.0 * t))
                }
                else -> 0.0
            }
            buffer[i] = (sampleValue * Short.MAX_VALUE * 0.65).toInt().coerceIn(-32767, 32767).toShort()
        }
    }

    private fun startVibration(critical: Boolean) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val timings = if (critical) {
            longArrayOf(0, 500, 140, 500, 140, 700, 260)
        } else {
            longArrayOf(0, 350, 350, 350, 750)
        }
        val amplitudes = if (critical) {
            intArrayOf(0, 255, 0, 255, 0, 255, 0)
        } else {
            intArrayOf(0, 180, 0, 180, 0)
        }
        val effect = if (vib.hasAmplitudeControl()) {
            VibrationEffect.createWaveform(timings, amplitudes, 0)
        } else {
            VibrationEffect.createWaveform(timings, 0)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = android.os.VibrationAttributes.Builder()
                    .setUsage(android.os.VibrationAttributes.USAGE_ALARM)
                    .build()
                vib.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(effect, alarmAudioAttributes())
            }
        }
    }

    private fun alarmAudioAttributes(): AudioAttributes {
        return AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
    }

    companion object {
        private const val TAG = "AlarmPlaybackController"
    }
}
