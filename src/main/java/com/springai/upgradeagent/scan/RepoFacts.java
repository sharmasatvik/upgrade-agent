package com.springai.upgradeagent.scan;

import java.util.List;

/**
 * Shows the final scanned repository
 */
public record RepoFacts(String javaVersion
        , String springBootVersion
        , List<String> dependencies         // groupId:artifactId[:version]
        , int javaFileCount
        , int jakartaBoundJavaxImports
        , List<String> filesWithJavaxImports
        , List<String> riskFindings
) {}
