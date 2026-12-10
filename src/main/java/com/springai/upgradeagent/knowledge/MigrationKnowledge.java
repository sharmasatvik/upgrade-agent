package com.springai.upgradeagent.knowledge;

import com.springai.upgradeagent.config.AgentProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * Looks up the migration-guide sections that best match a set of build errors.
 * This gives the fixer up-to-date Spring Boot 4 knowledge that the model may
 * not have.
 */
@Service
@Slf4j
public class MigrationKnowledge {

    private final AgentProperties agentProperties;
    private final SimpleVectorStore simpleVectorStore;

    public MigrationKnowledge(final AgentProperties agentProperties
            , final SimpleVectorStore simpleVectorStore) {
        this.agentProperties = agentProperties;
        this.simpleVectorStore = simpleVectorStore;
    }

    /**
     * Searches the guides using the compiler errors as the query, and returns
     * the best matches (at most 3, with a similarity of 0.5 or more), each
     * labeled with its section.
     *
     * @param problems The error messages for one file, e.g.
     *                 {@code line 12: package javax.persistence does not exist}.
     *
     * @return The matching sections as one block of text for the prompt, or
     * {@code (none)} if RAG is turned off or nothing is similar enough.
     */
    public String lookup(final List<String> problems) {
        if (!agentProperties.ragEnabled()) {
            return "none";
        }

        var query = String.join("\n", problems);

        if (query.length() > 1000) {
            query = query.substring(0, 1000);
        }

        final var hits = simpleVectorStore.similaritySearch(SearchRequest.builder()
                                                                         .query(query)
                                                                         .topK(3)
                                                                         .similarityThreshold(0.5)
                                                                         .build());

        hits.forEach(document -> log.info("RAG hit [{}] (score [{}])"
                , document.getMetadata()
                          .get("section")
                , document.getScore()));

        if (hits.isEmpty()) {
            return "(none)";
        }
        return hits.stream()
                   .map(d -> "[" + d.getMetadata().get("section") + "]\n" + d.getText())
                   .collect(Collectors.joining("\n---\n"));
    }
}
