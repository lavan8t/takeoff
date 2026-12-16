package dev.takeoff.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class VoicePipeline(
    private val scope: CoroutineScope,
    private val onPcmChunkBase64: (String) -> Unit,
) {
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun startCapture() {
        if (captureJob?.isActive == true) return
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(3200)

        val recorder = AudioRecord(
            MediaRecorder.AudioSource.VOICE_COMMUNICATION,
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
            minBuf,
        )
        audioRecord = recorder
        recorder.startRecording()

        captureJob = scope.launch(Dispatchers.IO) {
            val frame = ByteArray(640) // 20 ms at 16 kHz, 16-bit mono
            while (isActive) {
                val read = recorder.read(frame, 0, frame.size)
                if (read > 0) {
                    val encoded = Base64.encodeToString(frame, 0, read, Base64.NO_WRAP)
                    onPcmChunkBase64(encoded)
                }
            }
        }
    }

    fun stopCapture() {
        captureJob?.cancel()
        captureJob = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
    }
}
