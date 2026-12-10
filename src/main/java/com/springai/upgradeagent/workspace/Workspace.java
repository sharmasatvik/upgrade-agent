package com.springai.upgradeagent.workspace;

import java.nio.file.Path;

/**
 * A private clone of the repository where the agent is allowed to make changes.
 *
 * @param directory  The directory where the agent will work.
 * @param baseCommit The commit done by the agent.
 */
public record Workspace(Path directory, String baseCommit) {}
