package dev.takeoff.brain

import java.util.concurrent.atomic.AtomicBoolean

/**
 * Single-flight, zero-retry token bucket for free-tier RPM budgets (e.g. 5 RPM).
 */
class TokenBucket(
    private val maxTokens: Int = 5,
    private val refillWindowMs: Long = 60_000L,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
) {
    private val timestamps = ArrayDeque<Long>()
    private val inFlight = AtomicBoolean(false)

    @Synchronized
    fun tryAcquire(): Boolean {
        if (!inFlight.compareAndSet(false, true)) return false
        val now = clockMs()
        while (timestamps.isNotEmpty() && now - timestamps.first() >= refillWindowMs) {
            timestamps.removeFirst()
        }
        if (timestamps.size >= maxTokens) {
            inFlight.set(false)
            return false
        }
        timestamps.addLast(now)
        return true
    }

    fun release() {
        inFlight.set(false)
    }
}
