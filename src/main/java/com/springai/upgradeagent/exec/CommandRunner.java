package com.springai.upgradeagent.exec;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static java.util.concurrent.TimeUnit.MILLISECONDS;

@Component
@Slf4j
public class CommandRunner {

    public CommandResult run(final List<String> command
            , final Path workingDirectory
            , final Duration timeout) {
        log.info("Running command: [{}]", String.join(" ", command));

        final var start = Instant.now();

        Path logFile = null;

        try {
            logFile = Files.createTempFile("agent-cmd", ".log");

            final var process = new ProcessBuilder(command).directory(workingDirectory.toFile())
                                                           .redirectErrorStream(true)
                                                           .redirectOutput(logFile.toFile())
                                                           .start();

            final var finished = process.waitFor(timeout.toMillis(), MILLISECONDS);

            if (!finished) {
                process.destroyForcibly();
            }

            final var exitCode = finished ? process.exitValue() : -1;
            final var output = Files.readString(logFile);

            return new CommandResult(exitCode, output, !finished, Duration.between(start, Instant.now()));

        } catch (final IOException e) {
            throw new UncheckedIOException("Could not run " + command.getFirst(), e);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while running " + command.getFirst(), e);
        } finally {
            if (logFile != null) {
                try {
                    Files.deleteIfExists(logFile);
                } catch (final IOException ignored) {
                }
            }
        }
    }
}
