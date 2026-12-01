package com.springai.upgradeagent.controller;

import com.springai.upgradeagent.analysis.PomAnalysis;
import com.springai.upgradeagent.analysis.PomAnalyzer;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Controller to perform analysis on a given pom file.
 */
@RestController
@RequestMapping("/api/analyze")
public class AnalysisController {

    private final PomAnalyzer analyzer;

    public AnalysisController(final PomAnalyzer analyzer) {
        this.analyzer = analyzer;
    }

    /**
     * Analyzes a given pom file using the agent.
     *
     * @param pomXml The pom file to analyze.
     *
     * @return The analysis of the pom file done by the agent.
     */
    @PostMapping(value = "/pom", consumes = "text/plain")
    public PomAnalysis analyzePom(@RequestBody String pomXml) {
        return analyzer.analyze(pomXml);
    }
}
