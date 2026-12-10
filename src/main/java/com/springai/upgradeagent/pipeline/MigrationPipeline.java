package com.springai.upgradeagent.pipeline;

import com.springai.upgradeagent.build.BuildRunner;
import com.springai.upgradeagent.fix.FixLoop;
import com.springai.upgradeagent.plan.MigrationPlan;
import com.springai.upgradeagent.plan.MigrationPlanner;
import com.springai.upgradeagent.rewrite.OpenRewriteStep;
import com.springai.upgradeagent.scan.RepoScanner;
import com.springai.upgradeagent.workspace.GitWorkspace;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;

/**
 * Runs one complete migration: clone, scan, plan, OpenRewrite, build, fix loop.
 * This class only decides the order of the steps. Each step's logic lives in its own
 * class, so every step can be tested and replaced on its own.
 */
@Service
@Slf4j
public class MigrationPipeline {

    private final BuildRunner builds;
    private final FixLoop fixLoop;
    private final GitWorkspace git;
    private final OpenRewriteStep openRewrite;
    private final MigrationPlanner planner;
    private final RepoScanner scanner;

    public MigrationPipeline(final GitWorkspace git
            , final RepoScanner scanner
            , final MigrationPlanner planner
            , final OpenRewriteStep openRewrite
            , final BuildRunner builds
            , final FixLoop fixLoop) {
        this.git = git;
        this.scanner = scanner;
        this.planner = planner;
        this.openRewrite = openRewrite;
        this.builds = builds;
        this.fixLoop = fixLoop;
    }

    /**
     * Migrates one repository to Java 21 and Spring Boot 4.0 and reports the
     * result. The original repository is never changed, because all work
     * happens in a fresh clone. Planning is best-effort: if it fails, the
     * failure is logged and the run continues.
     *
     * @param source a local folder or git URL, optionally followed by
     *               {@code #commit} to pin a version.
     *
     * @return The report of the run, whether the final build is green.
     *
     * @throws IOException           If the cloned repository cannot be read or
     *                               written.
     * @throws IllegalStateException If a git command or OpenRewrite fails.
     */
    public MigrationReport migrate(final String source) throws IOException {
        final var start = Instant.now();

        final var workspace = git.prepare(source);
        log.info("[1/5] Cloned into [{}]", workspace.directory());

        final var facts = scanner.scan(workspace.directory());
        log.info("[2/5] Scanned: Java [{}], Boot [{}], [{}] javax imports"
                , facts.javaVersion(), facts.springBootVersion(), facts.jakartaBoundJavaxImports());

        MigrationPlan plan = null;

        try {
            plan = planner.plan(facts);
            log.info("[3/5] Plan: [{}] steps, [{}] risk", plan.steps().size(), plan.overallRisk());
        } catch (RuntimeException e) {
            log.warn("[3/5] Planning failed, continuing without a plan: [{}]", e.getMessage());
        }

        openRewrite.apply(workspace.directory());

        git.commitAll(workspace.directory(), "upgrade-agent: OpenRewrite (Spring Boot 4.0, Java 21)");

        final var afterRewrite = builds.verify(workspace.directory());
        log.info("[4/5] After OpenRewrite: [{}] ([{}] problems)", afterRewrite.status(), afterRewrite.problemCount());

        final var loop = fixLoop.run(workspace.directory(), afterRewrite);
        log.info("[5/5] Fix loop finished: [{}]", loop.finalBuild().status());

        return new MigrationReport(source
                , workspace.directory()
                , facts
                , plan
                , afterRewrite
                , loop
                , git.diffStat(workspace.directory()
                , workspace.baseCommit())
                , Duration.between(start, Instant.now()));
    }
}
