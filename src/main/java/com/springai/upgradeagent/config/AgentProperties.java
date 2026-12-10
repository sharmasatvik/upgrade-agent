package com.springai.upgradeagent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

/**
 * Properties for the AI agent.
 *
 * @param workDir          The working directory.
 * @param mavenImage       The maven image.
 * @param mavenCacheVolume The maven cache volume.
 * @param mavenExtraArgs   Any extra arguments in the maven.
 * @param buildTimeout     The default build timeout.
 * @param maxFixIterations The maximum number of iterations in which the file
 *                         can be fixed.
 * @param ragEnabled       Is RAG enabled for this particular setup.
 * @param guidesDir
 * @param vectorStoreFile  The vector store file.
 */
@ConfigurationProperties(prefix = "agent")
public record AgentProperties(Path workDir
        , String mavenImage
        , String mavenCacheVolume
        , List<String> mavenExtraArgs
        , Duration buildTimeout
        , int maxFixIterations
        , boolean ragEnabled
        , Path guidesDir
        , Path vectorStoreFile

) {}
