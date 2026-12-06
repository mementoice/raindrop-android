package com.dinesh.raindrop.data.api

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the app under Raindrop's limit of 120 requests a minute per user.
 *
 * Every request first takes a slot from a sliding one-minute window. When the window is full,
 * or the API has said to wait (a 429, or no requests left until the reset time it sends),
 * the caller suspends until a slot frees up instead of being refused.
 */
class RateLimiter(
    private val perMinute: Int = 110, // a little under 120, so other Raindrop apps the user runs leave us room
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val mutex = Mutex()
    private val sent = ArrayDeque<Long>()
    private var pausedUntil = 0L

    suspend fun acquire() {
        while (true) {
            val wait = mutex.withLock {
                val t = now()
                while (sent.isNotEmpty() && t - sent.first() >= WINDOW_MS) sent.removeFirst()
                val untilSlot = if (sent.size >= perMinute) sent.first() + WINDOW_MS - t else 0L
                val w = maxOf(pausedUntil - t, untilSlot)
                if (w <= 0L) sent.addLast(t)
                w
            }
            if (wait <= 0L) return
            delay(wait)
        }
    }

    /** Reads the API's rate headers after each answer. */
    suspend fun observe(remaining: Int?, resetEpochSeconds: Long?) {
        if (remaining == 0) pauseUntil(resetEpochSeconds, retryAfterSeconds = null)
    }

    /** After a 429: waits until the reset time the API gave, or a few seconds when it gave none. */
    suspend fun backOff(resetEpochSeconds: Long?, retryAfterSeconds: Long?) =
        pauseUntil(resetEpochSeconds, retryAfterSeconds)

    private suspend fun pauseUntil(resetEpochSeconds: Long?, retryAfterSeconds: Long?) = mutex.withLock {
        val t = now()
        val target = when {
            retryAfterSeconds != null -> t + retryAfterSeconds * 1000
            resetEpochSeconds != null -> resetEpochSeconds * 1000
            else -> t + DEFAULT_BACKOFF_MS
        }
        // Never trust a reset time further out than one window; a wrong clock shouldn't freeze the app.
        pausedUntil = maxOf(pausedUntil, target.coerceIn(t, t + WINDOW_MS))
    }

    private companion object {
        const val WINDOW_MS = 60_000L
        const val DEFAULT_BACKOFF_MS = 5_000L
    }
}
