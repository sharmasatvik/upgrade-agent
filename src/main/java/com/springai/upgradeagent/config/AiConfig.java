package com.springai.upgradeagent.config;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Config class to pass context to the agent before starting the migration.
 */
@Configuration
public class AiConfig {

    /**
     * The prompt to send to the agent before starting the work.
     *
     * @param builder The agent chat builder.
     *
     * @return The developed prompt.
     */
    @Bean
    ChatClient chatClient(final ChatClient.Builder builder) {
        return builder
                .defaultSystem("""
                        You are a senior Java engineer who specialises in migrating
                        applications from Java 8 / Spring Boot 2.x to Java 21 / Spring Boot 4.x.
                        Be precise. If you are not sure about an API change, say so instead of guessing.
                        """)
                .build();
    }
}
