package dev.takeoff.capture

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Base64
import dev.takeoff.shared.vision.FrameFingerprint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import kotlin.math.roundToInt

data class CapturedFrame(
    val base64Jpeg: String,
    val fingerprint: FrameFingerprint,
    val captureTimeMs: Long,
    val fromHardwareProjection: Boolean,
)

/**
 * Hardware-downscaled MediaProjection + VirtualDisplay -> ImageReader capture engine.
 * Bypasses AccessibilityService's 333 ms screenshot throttle and GPU-scales frames
 * directly in SurfaceFlinger while filtering unchanged screens before JPEG/network I/O.
 */
class FastScreenCapturer(private val appContext: Context) {
    private val _projectionActive = MutableStateFlow(false)
    val projectionActive: StateFlow<Boolean> = _projectionActive.asStateFlow()

    private val lock = Any()
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null

    private var targetWidth: Int = TARGET_STREAM_WIDTH
    private var targetHeight: Int = 960
    private var lastFrameFingerprint: FrameFingerprint? = null
    private var lastTransmittedFingerprint: FrameFingerprint? = null
    private var lastEncodedBase64: String? = null
    private var frameCounter: Long = 0L
    private var lastFrameArrivalMs: Long = 0L

    @Volatile
    private var settleWaiter: CompletableDeferred<Unit>? = null

    private var latestImageFrameBytes: ByteArray? = null
    private var latestImageRowStride: Int = 0
    private var latestImagePixelStride: Int = 4
    private var latestImageWidth: Int = 0
    private var latestImageHeight: Int = 0

    fun isReady(): Boolean = _projectionActive.value && imageReader != null

    fun startProjection(resultCode: Int, data: Intent): Boolean {
        stopProjection()
        val mgr = appContext.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return false
        val projection = runCatching { mgr.getMediaProjection(resultCode, data) }.getOrNull()
            ?: return false

        val dm = appContext.resources.displayMetrics
        val srcW = dm.widthPixels.coerceAtLeast(1)
        val srcH = dm.heightPixels.coerceAtLeast(1)
        val outW = TARGET_STREAM_WIDTH
        val outH = ((srcH.toFloat() / srcW.toFloat()) * outW)
            .roundToInt()
            .coerceAtLeast(2)
            .let { if (it % 2 == 1) it + 1 else it }
        val scaledDpi = ((dm.densityDpi.toFloat() * outW) / srcW.toFloat())
            .roundToInt()
            .coerceIn(72, dm.densityDpi)

        val thread = HandlerThread("TakeoffFastCapture").apply { start() }
        val handler = Handler(thread.looper)

        val reader = ImageReader.newInstance(outW, outH, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ r ->
            onImageReady(r)
        }, handler)

        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                stopProjection()
            }
        }
        projection.registerCallback(callback, handler)

        val vd = runCatching {
            projection.createVirtualDisplay(
                "TakeoffFastStream",
                outW,
                outH,
                scaledDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler,
            )
        }.getOrNull()

        if (vd == null) {
            runCatching { projection.unregisterCallback(callback) }
            runCatching { projection.stop() }
            runCatching { reader.close() }
            runCatching { thread.quitSafely() }
            return false
        }

        synchronized(lock) {
            mediaProjection = projection
            virtualDisplay = vd
            imageReader = reader
            captureThread = thread
            captureHandler = handler
            targetWidth = outW
            targetHeight = outH
            lastFrameFingerprint = null
            lastTransmittedFingerprint = null
            lastEncodedBase64 = null
            latestImageFrameBytes = null
            frameCounter = 0L
        }
        _projectionActive.value = true
        return true
    }

    fun stopProjection() {
        val waiter = settleWaiter
        settleWaiter = null
        waiter?.complete(Unit)

        synchronized(lock) {
            runCatching { virtualDisplay?.release() }
            runCatching { imageReader?.setOnImageAvailableListener(null, null) }
            runCatching { imageReader?.close() }
            runCatching { mediaProjection?.stop() }
            runCatching { captureThread?.quitSafely() }
            virtualDisplay = null
            imageReader = null
            mediaProjection = null
            captureHandler = null
            captureThread = null
            latestImageFrameBytes = null
            lastFrameFingerprint = null
            lastTransmittedFingerprint = null
        }
        _projectionActive.value = false
    }

    fun currentFingerprint(): FrameFingerprint? = synchronized(lock) { lastFrameFingerprint }

    fun resetStreamDeltaGate() {
        synchronized(lock) {
            lastTransmittedFingerprint = null
        }
    }

    private fun onImageReady(reader: ImageReader) {
        var image: Image? = null
        try {
            image = reader.acquireLatestImage() ?: return
            val plane = image.planes.firstOrNull() ?: return
            val buf = plane.buffer
            val w = image.width
            val h = image.height
            val rowStride = plane.rowStride
            val pixelStride = plane.pixelStride.coerceAtLeast(4)
            val totalBytes = rowStride * h

            val fp = computeFingerprintFromBuffer(buf, w, h, rowStride, pixelStride)
            buf.rewind()
            val copy = synchronized(lock) {
                val targetBuf = if (latestImageFrameBytes?.size == totalBytes) {
                    latestImageFrameBytes!!
                } else {
                    ByteArray(totalBytes).also { latestImageFrameBytes = it }
                }
                val toRead = minOf(buf.remaining(), totalBytes)
                buf.get(targetBuf, 0, toRead)
                latestImageRowStride = rowStride
                latestImagePixelStride = pixelStride
                latestImageWidth = w
                latestImageHeight = h

                val prev = lastFrameFingerprint
                lastFrameFingerprint = fp
                frameCounter++
                lastFrameArrivalMs = SystemClock.elapsedRealtime()
                prev
            }

            if (FrameFingerprint.isSettled(copy, fp)) {
                val waiter = settleWaiter
                if (waiter != null && !waiter.isCompleted) {
                    settleWaiter = null
                    waiter.complete(Unit)
                }
            }
        } catch (_: Throwable) {
            // Surface teardown race on configuration change; next frame recovers automatically.
        } finally {
            runCatching { image?.close() }
        }
    }

    /**
     * Waits for hardware display motion to settle via ImageReader frame stability (typically ~80-160 ms).
     * Returns true if hardware projection ran the settle wait, false if fallback timer should be used.
     */
    suspend fun awaitMotionSettled(maxWaitMs: Long): Boolean {
        if (!isReady()) return false
        val startCount = synchronized(lock) { frameCounter }
        val waiter = CompletableDeferred<Unit>()
        settleWaiter = waiter
        withTimeoutOrNull(maxWaitMs.coerceAtLeast(60L)) {
            if (synchronized(lock) { frameCounter } > startCount) {
                val prev = synchronized(lock) { lastFrameFingerprint }
                kotlinx.coroutines.delay(55L)
                val curr = synchronized(lock) { lastFrameFingerprint }
                if (FrameFingerprint.isSettled(prev, curr)) {
                    return@withTimeoutOrNull
                }
            }
            waiter.await()
        }
        if (settleWaiter === waiter) {
            settleWaiter = null
        }
        return true
    }

    /**
     * Compresses the latest hardware-buffered frame into a compact JPEG base64 string.
     * When [onlyIfChanged] is true, returns null if pixels did not meaningfully change since the last upload.
     */
    suspend fun captureLatestJpegBase64(
        onlyIfChanged: Boolean,
        jpegQuality: Int = STREAM_JPEG_QUALITY,
    ): CapturedFrame? = withContext(Dispatchers.Default) {
        val snapshot = synchronized(lock) {
            val bytes = latestImageFrameBytes ?: return@synchronized null
            val fp = lastFrameFingerprint ?: return@synchronized null
            if (onlyIfChanged && !FrameFingerprint.hasMeaningfulChange(lastTransmittedFingerprint, fp)) {
                return@synchronized null
            }
            BufferedFrameCopy(
                bytes = bytes.copyOf(),
                width = latestImageWidth,
                height = latestImageHeight,
                rowStride = latestImageRowStride,
                pixelStride = latestImagePixelStride,
                fingerprint = fp,
                arrivalMs = lastFrameArrivalMs,
            )
        } ?: return@withContext null

        val b64 = encodeBufferToJpegBase64(snapshot, jpegQuality) ?: return@withContext null
        synchronized(lock) {
            if (onlyIfChanged) {
                lastTransmittedFingerprint = snapshot.fingerprint
            }
            lastEncodedBase64 = b64
        }
        CapturedFrame(
            base64Jpeg = b64,
            fingerprint = snapshot.fingerprint,
            captureTimeMs = snapshot.arrivalMs,
            fromHardwareProjection = true,
        )
    }

    fun cachedBase64(): String? = synchronized(lock) { lastEncodedBase64 }

    private fun encodeBufferToJpegBase64(frame: BufferedFrameCopy, quality: Int): String? {
        if (frame.width <= 0 || frame.height <= 0) return null
        return runCatching {
            val rowPadding = (frame.rowStride - frame.pixelStride * frame.width).coerceAtLeast(0)
            val bufferWidth = frame.width + rowPadding / frame.pixelStride
            val paddedBitmap = Bitmap.createBitmap(bufferWidth, frame.height, Bitmap.Config.ARGB_8888)
            paddedBitmap.copyPixelsFromBuffer(ByteBuffer.wrap(frame.bytes))
            val cropped = if (bufferWidth != frame.width) {
                Bitmap.createBitmap(paddedBitmap, 0, 0, frame.width, frame.height).also {
                    paddedBitmap.recycle()
                }
            } else {
                paddedBitmap
            }
            val out = ByteArrayOutputStream(18_432)
            cropped.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(35, 85), out)
            cropped.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    private data class BufferedFrameCopy(
        val bytes: ByteArray,
        val width: Int,
        val height: Int,
        val rowStride: Int,
        val pixelStride: Int,
        val fingerprint: FrameFingerprint,
        val arrivalMs: Long,
    )

    companion object {
        const val TARGET_STREAM_WIDTH = 448
        const val STREAM_JPEG_QUALITY = 54
        const val DECISION_JPEG_QUALITY = 62
        private const val FINGERPRINT_COLS = 24
        private const val FINGERPRINT_ROWS = 32

        fun computeFingerprintFromBitmap(bitmap: Bitmap): FrameFingerprint {
            val w = bitmap.width.coerceAtLeast(1)
            val h = bitmap.height.coerceAtLeast(1)
            val samples = IntArray(FINGERPRINT_COLS * FINGERPRINT_ROWS)
            var idx = 0
            for (r in 0 until FINGERPRINT_ROWS) {
                val y = ((r + 0.5f) * h / FINGERPRINT_ROWS).toInt().coerceIn(0, h - 1)
                for (c in 0 until FINGERPRINT_COLS) {
                    val x = ((c + 0.5f) * w / FINGERPRINT_COLS).toInt().coerceIn(0, w - 1)
                    val px = bitmap.getPixel(x, y)
                    val red = (px shr 16) and 0xFF
                    val green = (px shr 8) and 0xFF
                    val blue = px and 0xFF
                    samples[idx++] = (red * 77 + green * 150 + blue * 29) shr 8
                }
            }
            return FrameFingerprint(FINGERPRINT_COLS, FINGERPRINT_ROWS, samples)
        }

        private fun computeFingerprintFromBuffer(
            buf: ByteBuffer,
            width: Int,
            height: Int,
            rowStride: Int,
            pixelStride: Int,
        ): FrameFingerprint {
            val samples = IntArray(FINGERPRINT_COLS * FINGERPRINT_ROWS)
            val limit = buf.limit()
            var idx = 0
            for (r in 0 until FINGERPRINT_ROWS) {
                val y = ((r + 0.5f) * height / FINGERPRINT_ROWS).toInt().coerceIn(0, height - 1)
                val rowBase = y * rowStride
                for (c in 0 until FINGERPRINT_COLS) {
                    val x = ((c + 0.5f) * width / FINGERPRINT_COLS).toInt().coerceIn(0, width - 1)
                    val offset = rowBase + x * pixelStride
                    if (offset + 2 < limit) {
                        val red = buf.get(offset).toInt() and 0xFF
                        val green = buf.get(offset + 1).toInt() and 0xFF
                        val blue = buf.get(offset + 2).toInt() and 0xFF
                        samples[idx++] = (red * 77 + green * 150 + blue * 29) shr 8
                    } else {
                        samples[idx++] = 0
                    }
                }
            }
            return FrameFingerprint(FINGERPRINT_COLS, FINGERPRINT_ROWS, samples)
        }
    }
}
