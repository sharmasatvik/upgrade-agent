package com.springai.upgradeagent.fix;

import com.springai.upgradeagent.build.TestFailure;
import com.springai.upgradeagent.knowledge.MigrationKnowledge;
import com.springai.upgradeagent.tools.ProjectFileTools;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;

@Service
@Slf4j
public class CodeFixer {

    private static final int WHOLE_FILE_LIMIT = 300;   // lines
    private static final int RADIUS = 25;              // lines shown around each error in bigger files

    private static final String SYSTEM_PROMPT = """
            You fix build errors in a Java project that was just migrated to Java 21 and
            Spring Boot 4.0 (Spring Framework 7, Jakarta EE 11, Hibernate 7, Jackson 3).
            You answer with search/replace edits for ONE file.
            Rules:
            - "search" must be copied exactly from the file, including indentation, and must
              appear only once in the file. Include one or two unchanged lines around the change.
            - Never include the line numbers shown in the prompt in "search" or "replace".
            - Keep edits as small as possible. Do not reformat or rewrite unrelated code.
            - Never delete or disable a test to make the build pass.
            - Only use APIs you are sure exist in the versions above.
            - If an import or annotation no longer exists and the code does not need it,
              remove it instead of inventing a replacement.
            """;

    private static final String USER_TEMPLATE = """
            File: {path}
            
            Problems in this file:
            {problems}
            
            {feedback}
            
            Content of the file. Line numbers are shown for reference only and are not part of the file:
            {source}
            
            Notes from the official Spring Boot migration guides (use them only if they are relevant):
            {references}
            """;

    private final ChatClient chatClient;
    private final MigrationKnowledge migrationKnowledge;

    public CodeFixer(final ChatClient chatClient
            , final MigrationKnowledge migrationKnowledge) {
        this.chatClient = chatClient;
        this.migrationKnowledge = migrationKnowledge;
    }

    /**
     * Adds line numbers. For big files, only shows the imports and the lines
     * near the errors.
     *
     * @param source     The source file.
     * @param errorLines The error lines in the file to which are to be numbered.
     *
     * @return The numbered lines.
     */
    static String numbered(final String source, final Collection<Integer> errorLines) {
        final var lines = source.replace("\r\n", "\n").lines().toList();
        var wholeFile = lines.size() <= WHOLE_FILE_LIMIT;
        var lastImport = 0;

        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).startsWith("import ")) {
                lastImport = i + 1;
            }
        }

        final var out = new StringBuilder();
        var lastShown = 0;

        for (int n = 1; n <= lines.size(); n++) {
            final var lineNo = n;
            var show = wholeFile || n <= lastImport + 1
                    || errorLines.stream().anyMatch(e -> Math.abs(e - lineNo) <= RADIUS);

            if (!show) {
                continue;
            }

            if (lastShown != 0 && n > lastShown + 1) {
                out.append("     ...\n");
            }
            out.append(String.format("%4d| %s", n, lines.get(n - 1))).append('\n');
            lastShown = n;
        }

        return out.toString();
    }

    /**
     * Attempts the apply the fixes to the repository.
     *
     * @param repo     The repository to apply the fixes to.
     * @param target   The target files.
     * @param feedback The feedback from the LLM while applying the fix.
     *
     * @return The fix attempts.
     *
     * @throws IOException if there is any error encountered.
     */
    public FixAttempt fix(final Path repo, final FixTarget target, final String feedback) throws IOException {
        final var source = Files.readString(repo.resolve(target.file()));
        final var start = Instant.now();

        final var response = chatClient.prompt()
                                       .system(SYSTEM_PROMPT)
                                       .user(u -> u.text(USER_TEMPLATE)
                                                   .param("path", target.file())
                                                   .param("problems", String.join("\n", target.problems()))
                                                   .param("feedback", feedback == null
                                                           ? ""
                                                           : "Your previous attempt failed: " + feedback)
                                                   .param("references", migrationKnowledge.lookup(target.problems()))
                                                   .param("source", numbered(source, target.lines())))
                                       .call()
                                       .responseEntity(FileFix.class, spec -> spec.useProviderStructuredOutput()
                                                                                  .validateSchema());

        final var took = Duration.between(start, Instant.now());
        var promptTokens = 0;
        var completionTokens = 0;

        if (response.response() != null) {
            final var usage = response.response().getMetadata().getUsage();
            promptTokens = usage.getPromptTokens();
            completionTokens = usage.getCompletionTokens();
        }

        log.info("Fix for {}: {} prompt + {} completion tokens in {}s",
                target.file(), promptTokens, completionTokens, took.toSeconds());

        if (promptTokens > 7500) {
            log.warn("Prompt is close to num-ctx (8192); the start may have been cut off");
        }

        return new FixAttempt(response.entity(), promptTokens, completionTokens, took);
    }

    /**
     * Asks the model to fix a failing test. Unlike {@code fix}, the model explores the repo
     * with {@code ProjectFileTools} and chooses which file to change.
     *
     * @param repo           The working copy.
     * @param failure        The failing test and its message, from
     *                       {@code MavenOutputParser}.
     * @param surefireReport The first lines of the test's Surefire report
     *                       (the stack trace).
     * @param feedback       Why the previous attempt failed, or {@code null} on
     *                       the first try.
     *
     * @return the proposed fix, with token usage and timing
     */
    public FixAttempt fixTestFailure(final Path repo
            , final TestFailure failure
            , final String surefireReport
            , final String feedback) {
        final var start = Instant.now();

        final var response = chatClient.prompt()
                                       .system(SYSTEM_PROMPT)
                                       .user(u -> u.text("""
                                                           A test fails after the migration.
                                                           Test: {test}
                                                           Failure: {failure}
                                                           
                                                           Surefire report:
                                                           {report}
                                                           
                                                           {feedback}
                                                           
                                                           Use the tools to read the test and the code or configuration it depends on.
                                                           Then return ONE fix. Set "path" to the file that causes the failure. Only change
                                                           the test itself if it uses an API that no longer exists.
                                                           """)
                                                   .param("test", failure.testClass() + "." + failure.testMethod())
                                                   .param("failure", failure.message())
                                                   .param("report", surefireReport)
                                                   .param("feedback", feedback == null ? "" : "Your previous attempt failed: " + feedback))
                                       .tools(new ProjectFileTools(repo))
                                       .call()
                                       .responseEntity(FileFix.class, ChatClient.EntityParamSpec::validateSchema);

        final var took = Duration.between(start, Instant.now());
        var promptTokens = 0;
        var completionTokens = 0;

        if (response.response() != null) {
            final var usage = response.response().getMetadata().getUsage();
            promptTokens = usage.getPromptTokens();
            completionTokens = usage.getCompletionTokens();
        }

        return new FixAttempt(response.entity(), promptTokens, completionTokens, took);
    }
}
