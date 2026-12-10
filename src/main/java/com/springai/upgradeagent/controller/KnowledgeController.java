package com.springai.upgradeagent.controller;

import com.springai.upgradeagent.knowledge.MigrationGuideIngestor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.Map;

/**
 * Controller to create a JSON file from the knowledge base for easy retrieval
 * of information by the LLM.
 */
@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    private final MigrationGuideIngestor ingestor;

    public KnowledgeController(MigrationGuideIngestor ingestor) {
        this.ingestor = ingestor;
    }

    /**
     * Embeds the files in knowledge/ and saves them to data/. Run once, or
     * again after editing them.
     *
     * @return Chunks of data from the knowledge.
     */
    @PostMapping("/ingest")
    public Map<String, Integer> ingest() throws IOException {
        return Map.of("chunks", ingestor.ingest());
    }
}
