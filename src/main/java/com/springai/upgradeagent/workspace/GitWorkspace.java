package com.springai.upgradeagent.workspace;

import com.springai.upgradeagent.config.AgentProperties;
import com.springai.upgradeagent.exec.CommandResult;
import com.springai.upgradeagent.exec.CommandRunner;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Component
public class GitWorkspace {

    public static final String BRANCH = "upgrade-agent/boot4-java21";
    private static final Duration GIT_TIMEOUT = Duration.ofMinutes(5);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final AgentProperties props;
    private final CommandRunner runner;

    public GitWorkspace(final CommandRunner runner, final AgentProperties props) {
        this.props = props;
        this.runner = runner;
    }

    /**
     * Reads the repository name from the link provided.
     *
     * @param repo The repository link.
     *
     * @return The resolved repository name.
     */
    private static String repoName(final String repo) {
        var name = repo.replaceAll("[/\\\\]+$", "");

        name = name.substring(Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\')) + 1);

        return name.endsWith(".git") ? name.substring(0, name.length() - 4) : name;
    }

    /**
     * Clones a repo into the work folder and creates the upgrade branch.
     * source can be a local path or a git URL, optionally followed by #commit-or-tag.
     *
     * @param source The source of the repo.
     */
    public Workspace prepare(final String source) {
        if (source.startsWith("-")) {
            throw new IllegalArgumentException("Invalid repository: " + source);
        }

        final var parts = source.split("#", 2);
        final var repo = parts[0];
        final var target = props.workDir()
                                .resolve(repoName(repo) + "-" + LocalDateTime.now().format(STAMP))
                                .toAbsolutePath().normalize();
        try {
            Files.createDirectories(props.workDir());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        git(props.workDir(), "clone", "--", repo, target.toString());

        if (parts.length == 2) {
            git(target, "checkout", parts[1]);
        }

        git(target, "checkout", "-b", BRANCH);

        final var base = git(target, "rev-parse", "HEAD").output().trim();

        return new Workspace(target, base);
    }

    /**
     * Commits everything. Returns false if there was nothing to commit.
     *
     * @param repo    The repository where files need to be commited.
     * @param message The message of the commit.
     *
     * @return {@code true} if committed successfully, {@code false} otherwise.
     */
    public boolean commitAll(final Path repo, final String message) {
        if (git(repo, "status", "--porcelain").output().isBlank()) {
            return false;
        }

        git(repo, "add", "-A");
        git(repo, "-c"
                , "user.name=upgrade-agent"
                , "-c"
                , "user.email=upgrade-agent@localhost"
                , "commit"
                , "-q"
                , "-m"
                , message);

        return true;
    }

    /**
     * Throws away every uncommitted changes, acts as an undo for the AI agent.
     *
     * @param repo The repository path.
     */
    public void discardChanges(Path repo) {
        git(repo, "reset", "--hard", "-q", "HEAD");
        git(repo, "clean", "-fdq");
    }

    public String diffStat(Path repo, String fromCommit) {
        return git(repo, "diff", "--stat", fromCommit, "HEAD").output();
    }

    private CommandResult git(final Path dir, final String... args) {
        List<String> command = new ArrayList<>();
        command.add("git");
        command.addAll(List.of(args));

        final var result = runner.run(command, dir, GIT_TIMEOUT);

        if (!result.success()) {
            throw new IllegalStateException("git " + String.join(" ", args) + " failed:\n" + result.output());
        }

        return result;
    }
}
