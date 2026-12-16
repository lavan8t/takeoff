package dev.takeoff.brain

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Shared pre-warmed HTTP/2 + WebSocket clients to avoid cold DNS/TLS handshake spikes
 * and keep network overhead minimal across Live and Decisions calls.
 */
object TakeoffHttpClients {
    private val warmScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val warming = AtomicBoolean(false)

    private val sharedPool = ConnectionPool(6, 5, TimeUnit.MINUTES)

    private val sharedDispatcher = Dispatcher().apply {
        maxRequests = 16
        maxRequestsPerHost = 8
    }

    val liveWebSocketClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedPool)
            .dispatcher(sharedDispatcher)
            .connectTimeout(6, TimeUnit.SECONDS)
            .writeTimeout(8, TimeUnit.SECONDS)
            .readTimeout(0, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    val restHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedPool)
            .dispatcher(sharedDispatcher)
            .connectTimeout(4, TimeUnit.SECONDS)
            .writeTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Asynchronously resolves DNS and warms the pooled TLS/HTTP2 socket to Gemini
     * so the first command skips the ~250-600 ms handshake tax.
     */
    fun warmUpAsync() {
        if (!warming.compareAndSet(false, true)) return
        warmScope.launch {
            try {
                runCatching { InetAddress.getAllByName(GEMINI_HOST) }
                val req = Request.Builder()
                    .url("https://$GEMINI_HOST/v1beta/models?pageSize=1")
                    .head()
                    .build()
                runCatching { restHttpClient.newCall(req).execute().close() }
            } finally {
                warming.set(false)
            }
        }
    }

    private const val GEMINI_HOST = "generativelanguage.googleapis.com"
}
