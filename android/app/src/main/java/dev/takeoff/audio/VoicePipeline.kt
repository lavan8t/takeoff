package dev.takeoff.audio

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class VoicePipeline(
    private val scope: CoroutineScope,
    private val onPcmChunkBase64: (String) -> Unit,
    private val onError: (String) -> Unit = {},
) {
    private var captureJob: Job? = null
    private var playbackJob: Job? = null
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var audioTrack: AudioTrack? = null
    private val playbackQueue = Channel<ByteArray>(
        capacity = 64,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )

    @SuppressLint("MissingPermission")
    fun startCapture() {
        startPlaybackIfNeeded()
        if (captureJob?.isActive == true) return

        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(3200)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                minBuf,
            )
        }.getOrNull()

        if (recorder == null || recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder?.release() }
            onError("Microphone failed to initialize")
            return
        }

        if (AcousticEchoCanceler.isAvailable()) {
            runCatching {
                echoCanceler = AcousticEchoCanceler.create(recorder.audioSessionId)?.apply {
                    enabled = true
                }
            }
        }

        audioRecord = recorder
        runCatching { recorder.startRecording() }.onFailure { err ->
            onError("Microphone start failed: ${err.message ?: "unknown"}")
            stopCapture()
            return
        }

        captureJob = scope.launch(Dispatchers.IO) {
            val frame = ByteArray(640) // 20 ms at 16 kHz, 16-bit mono
            while (isActive) {
                val read = recorder.read(frame, 0, frame.size)
                if (read > 0) {
                    val encoded = Base64.encodeToString(frame, 0, read, Base64.NO_WRAP)
                    onPcmChunkBase64(encoded)
                } else if (read < 0) {
                    break
                }
            }
        }
    }

    fun startPlaybackIfNeeded() {
        if (playbackJob?.isActive == true) return
        val outputRate = 24_000
        val minOut = AudioTrack.getMinBufferSize(
            outputRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4800)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(outputRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(minOut)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        }.getOrNull() ?: return

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            runCatching { track.release() }
            return
        }

        audioTrack = track
        runCatching { track.play() }

        playbackJob = scope.launch(Dispatchers.IO) {
            for (chunk in playbackQueue) {
                if (!isActive) break
                runCatching {
                    track.write(chunk, 0, chunk.size)
                }
            }
        }
    }

    fun enqueuePlaybackPcm(base64Pcm24k: String) {
        if (base64Pcm24k.isEmpty()) return
        startPlaybackIfNeeded()
        val decoded = runCatching { Base64.decode(base64Pcm24k, Base64.DEFAULT) }.getOrNull() ?: return
        if (decoded.isNotEmpty()) {
            playbackQueue.trySend(decoded)
        }
    }

    fun clearPlaybackBuffer() {
        while (playbackQueue.tryReceive().isSuccess) {
            // drain pending chunks on barge-in
        }
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.play()
        }
    }

    fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        runCatching {
            echoCanceler?.release()
            echoCanceler = null
        }
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null

        playbackJob?.cancel()
        playbackJob = null
        while (playbackQueue.tryReceive().isSuccess) {
            // drain
        }
        runCatching {
            audioTrack?.stop()
            audioTrack?.release()
        }
        audioTrack = null
    }
}
