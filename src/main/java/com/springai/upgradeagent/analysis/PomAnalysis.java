package com.springai.upgradeagent.analysis;

import com.springai.upgradeagent.common.RiskLevel;

import java.util.List;

/**
 * A record for maintaining the pom.xml file structure in an understandable and
 * readable way.
 *
 * @param currentJavaVersion       The current {@code Java} version.
 * @param currentSpringBootVersion The current {@code Spring Boot} version.
 * @param issues                   The issues with the pom file, like vulnerability issues.
 * @param overallRisk              The overall risk associated with migrating the file.
 */
public record PomAnalysis(String currentJavaVersion
        , String currentSpringBootVersion
        , List<DependencyIssue> issues
        , RiskLevel overallRisk            // LOW, MEDIUM or HIGH
) {
    /**
     * Tracks the issues with dependencies of a project.
     *
     * @param artifact        The artifact name.
     * @param problem         The problem associated with it.
     * @param suggestedAction The suggested course of action.
     */
    public record DependencyIssue(String artifact
            , String problem
            , String suggestedAction
    ) {}
}
