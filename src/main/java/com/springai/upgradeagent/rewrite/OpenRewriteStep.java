package com.springai.upgradeagent.rewrite;

import com.springai.upgradeagent.exec.CommandResult;
import com.springai.upgradeagent.exec.DockerSandbox;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.List;

/**
 * OpenRewrite is an open-source automated refactoring ecosystem for source code,
 * enabling developers to effectively eliminate technical debt within their
 * repositories.
 * <p>
 * For more information: <a href="https://docs.openrewrite.org/">OpenRewrite Documentation</a>
 */
@Component
public class OpenRewriteStep {

    static final String PLUGIN = "org.openrewrite.maven:rewrite-maven-plugin:6.46.1:runNoFork";

    static final List<String> RECIPES = List.of(
            "org.openrewrite.java.spring.boot4.UpgradeSpringBoot_4_0"
            , "org.openrewrite.java.migrate.UpgradeToJava21");

    private final DockerSandbox dockerSandbox;

    public OpenRewriteStep(final DockerSandbox dockerSandbox) {
        this.dockerSandbox = dockerSandbox;
    }

    /**
     * Apply fixes using OpenRewrite.
     *
     * @param repo The path of the repository.
     *
     * @return The result.
     */
    public CommandResult apply(final Path repo) {
        final var result = dockerSandbox.mvnRun(repo
                , List.of("-U"
                        , PLUGIN
                        , "-Drewrite.recipeArtifactCoordinates=org.openrewrite.recipe:rewrite-spring:RELEASE"
                        , "-Drewrite.activeRecipes=" + String.join(",", RECIPES)
                ));

        if (!result.success()) {
            throw new IllegalStateException("OpenRewrite failed:\n" + result.tail(60));
        }

        return result;
    }
}
