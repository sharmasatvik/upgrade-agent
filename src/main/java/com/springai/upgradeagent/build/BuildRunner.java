package com.springai.upgradeagent.build;

import com.springai.upgradeagent.exec.DockerSandbox;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;

/**
 * Runs the build tests for the repository.
 */
@Component
public class BuildRunner {

    private final DockerSandbox dockerSandbox;

    private final MavenOutputParser parser;

    public BuildRunner(final DockerSandbox dockerSandbox, final MavenOutputParser parser) {
        this.dockerSandbox = dockerSandbox;
        this.parser = parser;
    }

    /**
     * Compile main and test code first; only run the (slow) tests once
     * everything compiles.
     *
     * @param repo The path to the repository.
     *
     * @return The build result.
     */
    public BuildResult verify(final Path repo) {
        final var compile = parser.parse(dockerSandbox.mvnRun(repo, List.of("test-compile")));

        if (!compile.success()) {
            return compile;
        }

        return parser.parse(dockerSandbox.mvnRun(repo, List.of("test")));
    }
}
