package com.springai.upgradeagent.config;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class VectorStoreConfig {

    /**
     * An in-memory vector store backed by a JSON file. If the file from an
     * earlier ingest exists, its vectors are loaded, so nothing needs to be
     * embedded again.
     *
     * @param embeddingModel  The autoconfigured Ollama embedding model
     *                        (nomic-embed-text), used to embed both the
     *                        documents and the search queries.
     * @param agentProperties Agent settings, {@code vectorStoreFile} is where
     *                        the store is saved.
     *
     * @return The store, which is empty if nothing has been ingested yet.
     */
    @Bean
    SimpleVectorStore migrationGuideStore(final EmbeddingModel embeddingModel
            , final AgentProperties agentProperties) {
        final var store = SimpleVectorStore.builder(embeddingModel).build();
        final var file = agentProperties.vectorStoreFile().toFile();

        if (file.exists()) {
            store.load(file);
        }

        return store;
    }
}
