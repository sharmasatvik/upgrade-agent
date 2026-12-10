package com.springai.upgradeagent.exec;

import com.springai.upgradeagent.config.AgentProperties;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Creates a sandbox docker environment.
 */
@Component
public class DockerSandbox {

    private final AgentProperties agentProperties;

    private final CommandRunner commandRunner;

    public DockerSandbox(final CommandRunner commandRunner
            , final AgentProperties agentProperties) {
        this.agentProperties = agentProperties;
        this.commandRunner = commandRunner;
    }

    /**
     * Runs "maven< args>" inside a throwaway JDK 21 container, with only the
     * repo mounted.
     *
     * @param repo      The repository.
     * @param mavenArgs The maven arguments to pass.
     *
     * @return The result obtained from running the container by the AI agent.
     */
    public CommandResult mvnRun(final Path repo, final List<String> mavenArgs) {
        final var name = "upgrade-agent-" + UUID.randomUUID()
                                                .toString()
                                                .substring(0, 8);

        final var command = new ArrayList<>(
                List.of(
                        "docker", "run", "--rm",
                        "--name", name,
                        "--memory", "3g",
                        "--cpus", "4",
                        "-v", repo.toAbsolutePath() + ":/workspace",
                        "-v", agentProperties.mavenCacheVolume() + ":/root/.m2",
                        "-w", "/workspace",
                        agentProperties.mavenImage(),
                        "mvn", "-B", "-ntp"));

        command.addAll(agentProperties.mavenExtraArgs());
        command.addAll(mavenArgs);

        final var result = commandRunner.run(command, repo, agentProperties.buildTimeout());

        if (result.timedOut()) {
            // Killing the docker CLI does not removes the container, so remove
            // the container explicitly.
            commandRunner.run(List.of("docker", "rm", "-f", name), repo, Duration.ofSeconds(30));
        }

        return result;
    }

    /**
     * Confirms whether docker is running or not.
     *
     * @return {@code true} if docker is running, otherwise {@code false}.
     */
    public boolean isDockerRunning() {
        return commandRunner.run(List.of("docker", "info"), Path.of(".")
                , Duration.ofSeconds(30)).success();
    }
}
