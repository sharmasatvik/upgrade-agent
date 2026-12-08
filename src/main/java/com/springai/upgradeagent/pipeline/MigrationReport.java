package com.springai.upgradeagent.pipeline;

import com.springai.upgradeagent.build.BuildResult;
import com.springai.upgradeagent.fix.FixLoopResult;
import com.springai.upgradeagent.plan.MigrationPlan;
import com.springai.upgradeagent.scan.RepoFacts;
import com.springai.upgradeagent.workspace.GitWorkspace;

import java.nio.file.Path;
import java.time.Duration;

/**
 * Everything that happened during one migration run. Used for the console output,
 * the saved report file and, the dashboard.
 *
 * @param source           The repo that was migrated.
 * @param workDir          The cloned working copy where the agent made its
 *                         changes.
 * @param facts            What {@code RepoScanner} found before any change was
 *                         made.
 * @param plan             The LLM's migration plan, or {@code null} if planning
 *                         failed.
 * @param afterOpenRewrite The build result straight after OpenRewrite, before
 *                         any LLM fix.
 * @param fixLoop          What the fix loop did, including the final build
 *                         result.
 * @param diffStat         {@code git diff --stat} from the original commit to
 *                         the final one.
 * @param duration         Total wall-clock time of the run.
 */
public record MigrationReport(String source
        , Path workDir
        , RepoFacts facts
        , MigrationPlan plan                          // null if planning failed
        , BuildResult afterOpenRewrite
        , FixLoopResult fixLoop
        , String diffStat
        , Duration duration
) {
    /**
     * Renders the report as Markdown: before/after status, token and time
     * figures, the plan, the fix-loop history, the changed files and, if the
     * build is still red, the end of the last build output.
     *
     * @return The report as a Markdown string.
     */
    public String toMarkdown() {
        final var md = new StringBuilder();
        md.append("# Upgrade report: ")
          .append(source)
          .append("\n\n");
        md.append("- Work folder: `")
          .append(workDir)
          .append("`, branch `")
          .append(GitWorkspace.BRANCH)
          .append("`\n");
        md.append("- Before: Java ")
          .append(facts.javaVersion())
          .append(", Spring Boot ")
          .append(facts.springBootVersion())
          .append('\n');
        md.append("- After OpenRewrite: ")
          .append(afterOpenRewrite.status())
          .append(" (")
          .append(afterOpenRewrite.problemCount())
          .append(" problems)\n");
        md.append("- After the fix loop: ")
          .append(fixLoop.finalBuild().status())
          .append(" after ")
          .append(fixLoop.iterations())
          .append(" iterations, ")
          .append(fixLoop.llmCalls())
          .append(" LLM calls, ")
          .append(fixLoop.rejectedEdits())
          .append(" rejected edits\n");
        md.append("- Tokens: ")
          .append(fixLoop.promptTokens())
          .append(" prompt, ")
          .append(fixLoop.completionTokens())
          .append(" completion\n");
        md.append("- Time: ")
          .append(duration.toMinutes())
          .append(" min\n\n");

        if (plan != null) {
            md.append("## Plan (")
              .append(plan.overallRisk())
              .append(" risk)\n\n")
              .append(plan.summary())
              .append("\n\n");

            plan.steps().forEach(planStep -> md.append(planStep.order())
                                               .append(". **")
                                               .append(planStep.kind())
                                               .append("** ")
                                               .append(planStep.title())
                                               .append(": ")
                                               .append(planStep.reason())
                                               .append('\n'));
        }

        md.append("\n## Fix loop\n\n");

        fixLoop.history()
               .forEach(h -> md.append("- ")
                               .append(h)
                               .append('\n'));

        md.append("\n## Changed files\n\n```\n").append(diffStat).append("```\n");

        if (!fixLoop.finalBuild().success()) {
            md.append("\n## Still failing\n\n```\n")
              .append(fixLoop.finalBuild().outputTail())
              .append("\n```\n");
        }

        return md.toString();
    }
}
