package com.springai.upgradeagent.fix;

import com.springai.upgradeagent.build.BuildResult;
import com.springai.upgradeagent.build.BuildRunner;
import com.springai.upgradeagent.build.CompileError;
import com.springai.upgradeagent.config.AgentProperties;
import com.springai.upgradeagent.workspace.GitWorkspace;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static com.springai.upgradeagent.build.BuildResult.Status.COMPILE_ERROR;

/**
 * Applies fixes to the code.
 */
@Service
@Slf4j
public class FixLoop {

    private static final int MAX_ATTEMPTS_WITHOUT_PROGRESS = 3;

    private final AgentProperties agentProperties;
    private final BuildRunner buildRunner;
    private final CodeFixer codeFixer;
    private final EditApplier editApplier;
    private final GitWorkspace git;

    public FixLoop(final AgentProperties agentProperties
            , final BuildRunner buildRunner
            , final CodeFixer codeFixer
            , final EditApplier editApplier
            , final GitWorkspace git) {
        this.agentProperties = agentProperties;
        this.buildRunner = buildRunner;
        this.codeFixer = codeFixer;
        this.editApplier = editApplier;
        this.git = git;
    }

    /**
     * Runs the migration process on the specified repository.
     *
     * @param repo  The repository to migrate.
     * @param start The current stage of the build.
     *
     * @return The fixed loop result.
     *
     * @throws IOException if there is any error encountered.
     */
    public FixLoopResult run(final Path repo, final BuildResult start) throws IOException {
        BuildResult current = start;

        int iteration = 0, llmCalls = 0, rejected = 0, withoutProgress = 0;

        int promptTokens = 0, completionTokens = 0;

        Map<String, String> feedback = new HashMap<>();

        List<String> history = new ArrayList<>();

        while (!current.success() && iteration < agentProperties.maxFixIterations()) {
            iteration++;

            final var next = pickTarget(repo, current);

            if (next.isEmpty()) {
                history.add(("Stopped: %s needs human intervention (see the" +
                        " build report output).").formatted(current.status()));
                break;
            }

            final var target = next.get();

            log.info("Iteration [{}]: [{}] with [{}] problem(s)", iteration
                    , target.file()
                    , target.problems().size());

            final var attempt = codeFixer.fix(repo
                    , target
                    , feedback.get(target.file()));

            llmCalls++;
            promptTokens += attempt.promptTokens();
            completionTokens += attempt.completionTokens();

            if (attempt.fix() == null) {
                history.add("#%d %s: the model returned no fix".formatted(iteration, target.file()));
                if (++withoutProgress >= MAX_ATTEMPTS_WITHOUT_PROGRESS) break;
                continue;
            }


            // The loop decides which file is edited, not the model.
            final var fix = new FileFix(target.file(), attempt.fix().explanation(), attempt.fix().edits());
            final var applied = editApplier.apply(repo, fix);

            if (!applied.applied()) {
                rejected++;
                feedback.put(target.file(), applied.problem());
                history.add("#%d %s: edit rejected (%s)".formatted(iteration, target.file(), applied.problem()));
                if (++withoutProgress >= MAX_ATTEMPTS_WITHOUT_PROGRESS) break;
                continue;
            }

            final var after = buildRunner.verify(repo);

            if (madeProgress(current, after, target.file())) {
                git.commitAll(repo, "upgrade-agent: fix " + target.file() + "\n\n" + fix.explanation());
                history.add("#%d %s: %s (%d) -> %s (%d), kept. %s".formatted(iteration
                        , target.file()
                        , current.status()
                        , current.problemCount()
                        , after.status()
                        , after.problemCount()
                        , fix.explanation()));

                feedback.remove(target.file());
                current = after;
                withoutProgress = 0;
            } else {
                git.discardChanges(repo);
                feedback.put(target.file(), after.hasSyntaxErrors()
                        ? "your edit broke the Java syntax (" + after.compileErrors().getFirst().message()
                        + "). Make sure \"replace\" is complete, valid Java."
                        : "the edit applied, but the build was not better ("
                        + after.status() + ", " + after.problemCount() + " problems). Try a different fix.");
                history.add("#%d %s: no improvement (%s, %d problems), reverted. Tried: %s Edits: %s".formatted(iteration
                        , target.file()
                        , after.status()
                        , after.problemCount()
                        , fix.explanation()
                        , fix.edits()));
                if (++withoutProgress >= MAX_ATTEMPTS_WITHOUT_PROGRESS) break;
            }
        }

        if (withoutProgress == MAX_ATTEMPTS_WITHOUT_PROGRESS) {
            history.add("Stopped: %d attempts in a row without progress"
                    .formatted(MAX_ATTEMPTS_WITHOUT_PROGRESS));
        }

        return new FixLoopResult(current
                , iteration
                , llmCalls
                , rejected
                , promptTokens
                , completionTokens
                , history);
    }

    private Optional<FixTarget> pickTarget(final Path repo, final BuildResult build) throws IOException {
        return switch (build.status()) {
            case COMPILE_ERROR -> {
                final var file = build.compileErrors().getFirst().file();
                final var inFile = build.compileErrors()
                                        .stream()
                                        .filter(e -> e.file().equals(file)).toList();
                yield Optional.of(new FixTarget(file
                        , inFile.stream().map(e -> "line " + e.line() + ": " + e.message()).toList()
                        , inFile.stream().map(CompileError::line).toList()));
            }
            case POM_ERROR -> Optional.of(new FixTarget("pom.xml", List.of(build.outputTail()), List.of()));

            case TEST_FAILURE -> {
                final var first = build.testFailures().getFirst();
                final var testFile = findTestFile(repo, first.testClass());
                if (testFile.isEmpty()) {
                    yield Optional.empty();   // can't locate the test, so a human needs to look
                }
                final var inClass = build.testFailures()
                                         .stream()
                                         .filter(f -> f.testClass().equals(first.testClass()))
                                         .toList();
                yield Optional.of(new FixTarget(testFile.get(),
                        inClass.stream().map(f -> "test " + f.testMethod() + " failed: " + f.message()).toList(),
                        List.of()));
            }

            default -> Optional.empty();   // UNKNOWN/TIMEOUT: a human intervention required.
        };
    }

    /**
     * javac reports errors in phases: fixing "package does not exist" can reveal
     * type errors that were hidden before. So fewer errors in the file we just
     * edited also counts as progress.
     *
     * @param before The build result before the fixes were implemented.
     * @param after  The build result after the fixes were implemented.
     * @param file   The file to check whether any progress was made.
     *
     * @return {@code true} if there is a progress in fixing the errors,
     * {@code false} otherwise.
     */
    private boolean madeProgress(final BuildResult before
            , final BuildResult after
            , final String file) {
        if (after.hasSyntaxErrors() && !before.hasSyntaxErrors()) {
            return false;   // a parse error hides every other error
        }

        if (after.isBetterThan(before)) {
            return true;
        }

        return before.status() == COMPILE_ERROR
                && after.status() == COMPILE_ERROR
                && after.errorsIn(file) < before.errorsIn(file);
    }

    /**
     * Finds a test class's source file under src/test/java.
     *
     * @param repo      The working copy
     * @param testClass The simple class name Surefire reports, e.g.
     *                  "OwnerControllerTests".
     *
     * @return The path relative to the repo with "/" separators, or empty if
     * not found.
     *
     * @throws IOException Tf the folder cannot be searched.
     */
    private Optional<String> findTestFile(Path repo, String testClass) throws IOException {
        Path testRoot = repo.resolve("src/test/java");
        if (!Files.isDirectory(testRoot)) {
            return Optional.empty();
        }
        try (final var paths = Files.walk(testRoot)) {
            return paths.filter(p -> p.getFileName()
                                      .toString()
                                      .equals(testClass + ".java"))
                        .map(p -> repo.relativize(p)
                                      .toString()
                                      .replace('\\', '/'))
                        .findFirst();
        }
    }
}
