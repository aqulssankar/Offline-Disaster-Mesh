package com.disastermesh.app.security

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

/**
 * Per-sender token-bucket rate limiter and temporary mute enforcement.
 * Default policy: 5 messages/minute sustained, burst of 5, 2-minute mute on abuse.
 */
class RateLimiter(
    private val capacity: Double = 5.0,
    private val refillPerSecond: Double = 5.0 / 60.0,
    private val muteDurationMs: Long = 120_000L,
) {
    private data class Bucket(
        var tokens: Double,
        var lastRefillMs: Long,
        var mutedUntilMs: Long = 0L,
        var violations: Int = 0,
    )

    private val buckets = ConcurrentHashMap<String, Bucket>()

    @Synchronized
    fun allow(senderPubKey: String, nowMs: Long = System.currentTimeMillis()): RateLimitDecision {
        val bucket = buckets.getOrPut(senderPubKey) {
            Bucket(tokens = capacity, lastRefillMs = nowMs)
        }

        if (nowMs < bucket.mutedUntilMs) {
            return RateLimitDecision.Muted(bucket.mutedUntilMs - nowMs)
        }

        val elapsedSec = ((nowMs - bucket.lastRefillMs).coerceAtLeast(0L)) / 1000.0
        bucket.tokens = min(capacity, bucket.tokens + elapsedSec * refillPerSecond)
        bucket.lastRefillMs = nowMs

        return if (bucket.tokens >= 1.0) {
            bucket.tokens -= 1.0
            RateLimitDecision.Allowed(remainingTokens = bucket.tokens)
        } else {
            bucket.violations += 1
            if (bucket.violations >= 2) {
                bucket.mutedUntilMs = nowMs + muteDurationMs
                RateLimitDecision.Muted(muteDurationMs)
            } else {
                RateLimitDecision.RateLimited
            }
        }
    }

    fun isMuted(senderPubKey: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val bucket = buckets[senderPubKey] ?: return false
        return nowMs < bucket.mutedUntilMs
    }

    fun mutedKeysCount(nowMs: Long = System.currentTimeMillis()): Int =
        buckets.values.count { nowMs < it.mutedUntilMs }
}

sealed class RateLimitDecision {
    data class Allowed(val remainingTokens: Double) : RateLimitDecision()
    data object RateLimited : RateLimitDecision()
    data class Muted(val remainingMuteMs: Long) : RateLimitDecision()
}

/**
 * Prevents replay of stale or future-dated messages beyond acceptable mesh clock skew.
 */
class ReplayGuard(
    private val maxPastAgeMs: Long = 24L * 60 * 60 * 1000L,
    private val maxFutureSkewMs: Long = 5L * 60 * 1000L,
) {
    fun isTimestampAcceptable(createdAt: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (createdAt > nowMs + maxFutureSkewMs) return false
        if (nowMs - createdAt > maxPastAgeMs) return false
        return true
    }
}
