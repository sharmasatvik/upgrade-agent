package com.springai.upgradeagent.plan;

import com.springai.upgradeagent.scan.RepoFacts;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/**
 * Prompt to generate a migration plan.
 */
@Service
public class MigrationPlanner {

    private final ChatClient chatClient;
    private final JsonMapper jsonMapper;

    public MigrationPlanner(final ChatClient chatClient, final JsonMapper jsonMapper) {
        this.chatClient = chatClient;
        this.jsonMapper = jsonMapper;
    }

    /**
     * Help generate a migration plan so that it is easier for the LLM as well
     * as a human to understand.
     *
     * @param facts The final scanned repository.
     *
     * @return The migration plan.
     */
    public MigrationPlan plan(RepoFacts facts) {
        return chatClient.prompt()
                         .user(u -> u.text("""
                                             Create a migration plan to move this project to Java 21 and Spring Boot 4.0.
                                             The facts below come from a scanner and are accurate. Do not invent other problems.
                                             
                                             The OpenRewrite recipe UpgradeSpringBoot_4_0 runs first. It upgrades versions,
                                             changes javax imports to jakarta, renames configuration properties and
                                             migrates many Spring Security, Hibernate and test APIs.
                                             Use kind OPENREWRITE for work that recipe covers, LLM_FIX for code that
                                             will probably still need a manual edit afterwards, and MANUAL for decisions a
                                             human must make, such as replacing a library with a different one.
                                             
                                             Facts:
                                             {facts}
                                             """)
                                     .param("facts", jsonMapper.writeValueAsString(facts)))
                         .call()
                         .entity(MigrationPlan.class, spec -> spec.useProviderStructuredOutput()
                                                                  .validateSchema());
    }
}
