package com.springai.upgradeagent.analysis;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.stereotype.Service;

/**
 * Analyzes a given pom to give advice for migration.
 */
@Service
public class PomAnalyzer {

    private final ChatClient chatClient;

    private final BeanOutputConverter<PomAnalysis> converter = new BeanOutputConverter<>(PomAnalysis.class);

    public PomAnalyzer(final ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    /**
     * Analyzes a given pom file using the prompt mentioned below and advises
     * the route ahead.
     *
     * @param pomXml The pom file to analyze.
     *
     * @return The analysis of the pom file done by the AI agent.
     */
    public PomAnalysis analyze(final String pomXml) {
        return chatClient.prompt()
                         .options(OllamaChatOptions.builder()
                                                   .temperature(0.0)
                                                   .outputSchema(converter.getJsonSchema()))
                         .user(u -> u.text("""
                                             Analyse this Maven pom.xml for an upgrade to Java 21 and Spring Boot 4.x.
                                             List every dependency or plugin that will break or needs a version change.
                                             
                                             pom.xml:
                                             {pom}
                                             """)
                                     .param("pom", pomXml))
                         .call()
                         .entity(converter);
    }
}
