package com.springai.upgradeagent.pipeline;

import com.springai.upgradeagent.config.AgentProperties;
import com.springai.upgradeagent.exec.DockerSandbox;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

import static com.springai.upgradeagent.build.BuildResult.Status.SUCCESS;
import static com.springai.upgradeagent.build.BuildResult.Status.TEST_FAILURE;

/**
 * Command-line entry point for the benchmark. With {@code --benchmark=<file>}
 * it migrates every repo listed in the file (one per line), then prints and
 * saves a Markdown table with the results and the totals.
 */
@Component
public class BenchmarkCommand implements ApplicationRunner {

    private final AgentProperties agentProperties;
    private final ConfigurableApplicationContext applicationContext;
    private final DockerSandbox dockerSandbox;
    private final MigrationPipeline migrationPipeline;
    public BenchmarkCommand(final MigrationPipeline migrationPipeline
            , final AgentProperties agentProperties
            , final ConfigurableApplicationContext applicationContext
            , final DockerSandbox dockerSandbox) {
        this.migrationPipeline = migrationPipeline;
        this.agentProperties = agentProperties;
        this.applicationContext = applicationContext;
        this.dockerSandbox = dockerSandbox;
    }

    /**
     * Runs the benchmark if {@code --benchmark} was passed. Otherwise, it
     * returns at once. A repo that throws is recorded as {@code CRASHED} and
     * the run moves on to the next one. The saved file's name says whether RAG
     * was on or off.
     *
     * @param args The application arguments; {@code --benchmark} gives the path
     *             of the repo list.
     *
     * @throws Exception If the repo list cannot be read or the results cannot
     *                   be saved.
     */
    @Override
    public void run(final ApplicationArguments args) throws Exception {
        if (!args.containsOption("benchmark")) {
            return;
        }

        if (!dockerSandbox.isDockerRunning()) {
            System.err.println("Docker is not running. Start Docker Desktop, " +
                    "wait for 'Engine running', then retry.");
            System.exit(SpringApplication.exit(applicationContext, () -> 2));
        }

        final var listFile = Path.of(args.getOptionValues("benchmark").getFirst());
        List<Row> rows = new ArrayList<>();

        for (final var line : Files.readAllLines(listFile)) {
            final var repo = line.strip();
            if (repo.isEmpty()) {
                continue;
            }
            try {
                final var row = migrationPipeline.migrate(repo);
                rows.add(new Row(repo,
                        row.afterOpenRewrite().status() + " (" + row.afterOpenRewrite().problemCount() + ")"
                        , row.fixLoop()
                             .finalBuild()
                             .status()
                             .name()
                        , row.fixLoop()
                             .iterations()
                        , row.fixLoop()
                             .llmCalls()
                        , row.fixLoop().promptTokens() + row.fixLoop().completionTokens()
                        , row.duration().toMinutes(), ""));
            } catch (final Exception e) {
                rows.add(new Row(repo, "-", "CRASHED", 0, 0, 0, 0, e.getMessage()));
            }
        }

        final var markdown = toMarkdown(rows);
        final var stamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm"));
        final var out = agentProperties.workDir().resolve("benchmark-rag-" + (agentProperties.ragEnabled() ? "on" : "off") + "-" + stamp + ".md");

        Files.writeString(out, markdown);

        System.out.println(markdown);
        System.out.println("Saved to " + out);
        System.exit(SpringApplication.exit(applicationContext, () -> 0));
    }

    /**
     * Builds the results table and three totals: green after OpenRewrite alone,
     * green after the fix loop, and compiling after the fix loop.
     *
     * @param rows one row per repo
     *
     * @return the table and totals as Markdown
     */
    private String toMarkdown(List<Row> rows) {
        long rewriteGreen = rows.stream().filter(r -> r.afterRewrite().startsWith(SUCCESS.name())).count();
        long finalGreen = rows.stream().filter(r -> r.finalStatus().equals(SUCCESS.name())).count();
        long compiles = rows.stream().filter(r -> r.finalStatus().equals(SUCCESS.name())
                || r.finalStatus().equals(TEST_FAILURE.name())).count();

        final var md = new StringBuilder("# Benchmark (RAG " + (agentProperties.ragEnabled() ? "on" : "off") + ")\n\n");
        md.append("| Repo | After OpenRewrite | Final | Iterations | LLM calls | Tokens | Minutes | Error |\n");
        md.append("|---|---|---|---|---|---|---|---|\n");
        rows.forEach(r -> md.append("| %s | %s | %s | %d | %d | %d | %d | %s |\n"
                .formatted(r.repo()
                        , r.afterRewrite()
                        , r.finalStatus()
                        , r.iterations()
                        , r.llmCalls()
                        , r.tokens()
                        , r.minutes()
                        , r.error() == null
                                ? ""
                                : r.error()
                                   .replace("|", "/")
                                   .replace("\n", " "))));
        md.append("\n- Green with OpenRewrite alone: %d of %d\n".formatted(rewriteGreen, rows.size()));
        md.append("- Green after the fix loop: %d of %d\n".formatted(finalGreen, rows.size()));
        md.append("- Compiling after the fix loop: %d of %d\n".formatted(compiles, rows.size()));

        return md.toString();
    }

    /**
     * Represents a row of the results table.
     *
     * @param repo         The repo as written in the benchmark file.
     * @param afterRewrite Build status and problem count straight after
     *                     OpenRewrite.
     * @param finalStatus  Build status after the fix loop, or {@code CRASHED}.
     * @param iterations   Fix-loop iterations used.
     * @param llmCalls     Calls made to the model.
     * @param tokens       Prompt plus completion tokens.
     * @param minutes      Total run time in minutes.
     * @param error        The exception message if the run crashed, otherwise
     *                     empty.
     */
    record Row(String repo
            , String afterRewrite
            , String finalStatus
            , int iterations
            , int llmCalls
            , int tokens
            , long minutes
            , String error) {}
}
