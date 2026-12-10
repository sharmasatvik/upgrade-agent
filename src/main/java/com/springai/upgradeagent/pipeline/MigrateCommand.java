package com.springai.upgradeagent.pipeline;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.stereotype.Component;

import java.nio.file.Files;

/**
 * Command-line entry point for a single migration. It does nothing on a normal
 * start.
 * <p>
 * With {@code --migrate --repo=<folder or URL>} it runs the pipeline, prints
 * and saves the report, then exits with code 0 (build green) or 1 (still failing).
 */
@Component
public class MigrateCommand implements ApplicationRunner {

    private final ConfigurableApplicationContext context;
    private final MigrationPipeline pipeline;

    public MigrateCommand(final MigrationPipeline pipeline, final ConfigurableApplicationContext context) {
        this.context = context;
        this.pipeline = pipeline;
    }

    /**
     * Runs a migration if {@code --migrate} was passed. Otherwise, it returns
     * at once so the web app starts as usual.
     *
     * @param args the application arguments; {@code --repo} gives the
     *             repository to migrate
     *
     * @throws Exception if the migration or writing the report fails; Spring
     *                   Boot then stops start-up
     */
    @Override
    public void run(final ApplicationArguments args) throws Exception {
        if (!args.containsOption("migrate")) {
            return;   // normal web-app start-up
        }

        final var repo = args.getOptionValues("repo");

        if (repo == null || repo.isEmpty()) {
            System.err.println("Usage: --migrate --repo=<folder or git URL>[#commit]");
            return;
        }

        final var report = pipeline.migrate(repo.getFirst());
        final var markdown = report.toMarkdown();
        final var reportFile = report.workDir()
                                     .resolveSibling(report.workDir()
                                                           .getFileName() + "-report.md");
        Files.writeString(reportFile, markdown);
        System.out.println(markdown);
        System.out.println("Report saved to " + reportFile);

        int exitCode = SpringApplication.exit(context, () -> report.fixLoop().finalBuild().success() ? 0 : 1);

        System.exit(exitCode);
    }
}
