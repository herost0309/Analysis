package com.chatplatform.agent.genesys;

import lombok.extern.slf4j.Slf4j;

import java.util.random.RandomGenerator;

/**
 * Reconnection Strategy with Exponential Backoff
 * Implements exponential backoff algorithm for connection retries
 *
 * Delay formula: delay = baseDelay * 2^(retryCount-1)
 *
 * Example with baseDelay=1000ms:
 *   Retry 1: 1000ms (1s)
 *   Retry 2: 2000ms (2s)
 *   Retry 3: 4000ms (4s)
 *   Retry 4: 8000ms (8s)
 */
@Slf4j
public class ReconnectionStrategy {

    private final int maxRetries;
    private final long baseDelayMs;
    private final long maxDelayMs;
    private final RandomGenerator randomGenerator;

    /**
     * Create reconnection strategy with specified parameters
     *
     * @param maxRetries Maximum number of retry attempts
     * @param baseDelayMs Base delay in milliseconds
     * @param maxDelayMs Maximum delay cap in milliseconds
     */
    public ReconnectionStrategy(int maxRetries, long baseDelayMs, long maxDelayMs) {
        this.maxRetries = maxRetries;
        this.baseDelayMs = baseDelayMs;
        this.maxDelayMs = maxDelayMs;
        this.randomGenerator = RandomGenerator.getDefault();
    }

    /**
     * Calculate delay for next retry attempt using exponential backoff
     *
     * @param retryCount Current retry count (1-based)
     * @return Delay in milliseconds before next retry
     */
    public long getNextDelay(int retryCount) {
        if (retryCount <= 0) {
            return baseDelayMs;
        }

        // Exponential backoff: delay = baseDelay * 2^(retryCount-1)
        long delay = baseDelayMs * (1L << (retryCount - 1));

        // Cap at maximum delay
        delay = Math.min(delay, maxDelayMs);

        // Add jitter (10% randomization) to prevent thundering herd
        long jitter = (long) (delay * 0.1 * randomGenerator.nextDouble());
        delay = delay + jitter;

        log.debug("Calculated retry delay: {}ms for retry attempt {}", delay, retryCount);
        return delay;
    }

    /**
     * Check if another retry should be attempted
     *
     * @param retryCount Current retry count
     * @return true if should retry, false if max retries exceeded
     */
    public boolean shouldRetry(int retryCount) {
        boolean shouldRetry = retryCount < maxRetries;
        if (!shouldRetry) {
            log.warn("Maximum retry attempts ({}) reached", maxRetries);
        }
        return shouldRetry;
    }

    /**
     * Get maximum retry attempts
     */
    public int getMaxRetries() {
        return maxRetries;
    }

    /**
     * Get base delay in milliseconds
     */
    public long getBaseDelayMs() {
        return baseDelayMs;
    }

    /**
     * Get maximum delay cap in milliseconds
     */
    public long getMaxDelayMs() {
        return maxDelayMs;
    }

    /**
     * Reset the strategy (for use after successful connection)
     */
    public void reset() {
        log.debug("Reconnection strategy reset");
    }

    @Override
    public String toString() {
        return String.format("ReconnectionStrategy{maxRetries=%d, baseDelayMs=%d, maxDelayMs=%d}",
                maxRetries, baseDelayMs, maxDelayMs);
    }
}
