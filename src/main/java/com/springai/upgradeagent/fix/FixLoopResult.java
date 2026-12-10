package com.springai.upgradeagent.fix;

import com.springai.upgradeagent.build.BuildResult;

import java.util.List;

/**
 * The final build result after looping through the migration process.
 *
 * @param finalBuild       The final build result.
 * @param iterations       The number of iterations taken to fix errors.
 * @param llmCalls         The number of calls made to the llm to fix errors.
 * @param rejectedEdits    The number of rejected edits.
 * @param promptTokens     The prompt tokens consumed during the fix.
 * @param completionTokens The total completion tokens.
 * @param history          The fix history.
 */
public record FixLoopResult(BuildResult finalBuild
        , int iterations
        , int llmCalls
        , int rejectedEdits
        , int promptTokens
        , int completionTokens
        , List<String> history) {
}
