package com.springai.upgradeagent.fix;

import java.time.Duration;

/**
 * Tracks number of attempts taken to apply a fix.
 *
 * @param fix              The fix applied.
 * @param promptTokens     The number of tokens consumed during the fix.
 * @param completionTokens The completion tokens.
 * @param duration         The time take to apply the fix.
 */
public record FixAttempt(FileFix fix, int promptTokens, int completionTokens, Duration duration) {}
