package com.springai.upgradeagent.exec;

import java.time.Duration;

/**
 * A generic result for an answer which came from the AI agent.
 *
 * @param exitCode The exit code.
 * @param output   The output from the agent.
 * @param timedOut Whether the request was timed out.
 * @param duration The total duration for which the command ran.
 */
public record CommandResult(int exitCode
        , String output
        , boolean timedOut
        , Duration duration) {

    /**
     * Return whether the request was successful or not.
     *
     * @return The status of the request.
     */
    public boolean success() {
        return exitCode == 0 && !timedOut;
    }

    /**
     * The last N lines of output, which is where Maven puts the useful part.
     */
    public String tail(int lines) {
        final var all = output.lines().toList();

        return String.join("\n", all.subList(Math.max(0, all.size() - lines), all.size()));
    }
}
