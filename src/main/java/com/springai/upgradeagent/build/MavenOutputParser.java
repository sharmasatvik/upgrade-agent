package com.springai.upgradeagent.build;

import com.springai.upgradeagent.exec.CommandResult;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static com.springai.upgradeagent.build.BuildResult.Status.*;

/**
 * Parses output for maven files allowing easy identification of failures.
 */
@Component
public class MavenOutputParser {
    // [ERROR] /workspace/src/main/java/com/x/Foo.java:[12,8] package javax.persistence does not exist
    private static final Pattern COMPILE_ERROR =
            Pattern.compile("^\\[ERROR] /workspace/(.+?\\.java):\\[(\\d+),(\\d+)] (.+)$");

    // [ERROR]   OwnerControllerTests.testInitCreationForm:85 Status expected:<200> but was:<404>
    private static final Pattern TEST_FAILURE =
            Pattern.compile("^\\[ERROR]\\s{2,}([\\w$]+)\\.([\\w$]+)(?::\\d+)?\\s+(?:» )?(.+)$");

    private static final List<String> POM_MARKERS = List.of(
            "Could not resolve dependencies"
            , "Non-resolvable parent POM"
            , "Could not find artifact"
            , "'dependencies.dependency.version'"
            , "The build could not read");

    /**
     * Parses the maven file.
     *
     * @param result The command result received for parsing.
     *
     * @return The build result.
     */
    public BuildResult parse(final CommandResult result) {
        final var tail = result.tail(80);

        if (result.timedOut()) {
            return new BuildResult(TIMEOUT, List.of(), List.of(), tail);
        }

        if (result.success()) {
            return new BuildResult(SUCCESS, List.of(), List.of(), tail);
        }

        final var lines = result.output()
                                .replace("\r", "")
                                .lines()
                                .toList();

        Map<String, CompileError> errors = new LinkedHashMap<>();

        for (int i = 0; i < lines.size(); i++) {
            final var matcher = COMPILE_ERROR.matcher(lines.get(i));
            if (!matcher.matches()) {
                continue;
            }

            final var message = new StringBuilder(matcher.group(4).trim());

            for (int j = i + 1; j < lines.size() && lines.get(j).startsWith("  "); j++) {
                message.append(" | ").append(lines.get(j).trim());
            }

            errors.putIfAbsent(matcher.group(1) + ":" + matcher.group(2) + ":" + matcher.group(3)
                    , new CompileError(matcher.group(1), Integer.parseInt(matcher.group(2))
                            , Integer.parseInt(matcher.group(3)), message.toString()));
        }

        if (!errors.isEmpty()) {
            return new BuildResult(BuildResult.Status.COMPILE_ERROR, List.copyOf(errors.values()), List.of(), tail);
        }

        final var output = String.join("\n", lines);

        if (POM_MARKERS.stream().anyMatch(output::contains)) {
            return new BuildResult(POM_ERROR, List.of(), List.of(), tail);
        }

        int results = output.lastIndexOf("Results:");

        if (results >= 0) {
            List<TestFailure> failures = new ArrayList<>();
            for (final var line : output.substring(results).lines().toList()) {
                final var matcher = TEST_FAILURE.matcher(line);
                if (matcher.matches() && !line.contains("Tests run:")) {
                    failures.add(new TestFailure(matcher.group(1), matcher.group(2)
                            , matcher.group(3).trim()));
                }
            }

            if (!failures.isEmpty()) {
                return new BuildResult(BuildResult.Status.TEST_FAILURE, List.of(), failures, tail);
            }
        }

        return new BuildResult(UNKNOWN_ERROR, List.of(), List.of(), tail);
    }
}
