package com.springai.upgradeagent.knowledge;

import com.springai.upgradeagent.config.AgentProperties;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Loads the official Spring Boot 3.0 and 4.0 migration guides, plus our own
 * known fixes, into the vector store, one document per guide section, so the
 * fixer can look up advice for a build error.
 */
@Service
public class MigrationGuideIngestor {

    private static final List<String> GUIDES = List.of(
            "Spring-Boot-3.0-Migration-Guide.asciidoc"
            , "Spring-Boot-4.0-Migration-Guide.asciidoc"
            , "known-fixes.asciidoc"
    );

    private static final Pattern HEADING = Pattern.compile("^(={2,4}) (.+)$");

    private final AgentProperties agentProperties;

    private final SimpleVectorStore simpleVectorStore;

    public MigrationGuideIngestor(final AgentProperties agentProperties
            , final SimpleVectorStore simpleVectorStore) {
        this.agentProperties = agentProperties;
        this.simpleVectorStore = simpleVectorStore;
    }

    /**
     * Reads every file in GUIDES, splits them by heading, splits long sections
     * into chunks of about 400 tokens, embeds every chunk and saves the store
     * to disk. Only need to run it once.
     *
     * @return The number of chunks stored.
     *
     * @throws IOException           If a guide cannot be read or the store file cannot be
     *                               written.
     * @throws IllegalStateException If the store file already exists.
     */
    public int ingest() throws IOException {
        if (Files.exists(agentProperties.vectorStoreFile())) {
            throw new IllegalStateException("Already ingested. Delete " + agentProperties.vectorStoreFile()
                    + " and restart to rebuild it.");
        }

        List<Document> sections = new ArrayList<>();

        for (final var guide : GUIDES) {
            sections.addAll(splitBySection(agentProperties.guidesDir().resolve(guide)));
        }

        final var chunks = TokenTextSplitter.builder()
                                            .withChunkSize(400)
                                            .build()
                                            .apply(sections);
        simpleVectorStore.add(chunks);

        Files.createDirectories(agentProperties.vectorStoreFile().toAbsolutePath().getParent());

        simpleVectorStore.save(agentProperties.vectorStoreFile().toFile());

        return chunks.size();
    }

    /**
     * Splits one AsciiDoc guide into one {@link Document} per heading.
     * Each document's text starts with its heading path, for example:
     * {@code Upgrade to Spring Boot 3 > Jakarta EE}, so the path is embedded
     * with the text.
     *
     * @param file The AsciiDoc guide to read.
     *
     * @return The sections, in the order they appear in the guide.
     *
     * @throws IOException If the file cannot be read.
     */
    private List<Document> splitBySection(final Path file) throws IOException {
        final var guide = file.getFileName()
                              .toString()
                              .replace(".asciidoc", "");

        List<Document> documents = new ArrayList<>();
        String[] headings = new String[5];
        var title = guide;
        StringBuilder body = new StringBuilder();

        for (final var line : Files.readAllLines(file)) {
            final var matcher = HEADING.matcher(line);

            if (!matcher.matches()) {
                body.append(line).append("\n");
                continue;
            }

            addSection(documents, guide, title, body);

            final var level = matcher.group(1).length();

            headings[level] = matcher.group(2).trim();
            Arrays.fill(headings, level + 1, headings.length, null);
            final var path = new StringJoiner(" > ");

            for (int i = 0; i <= level; i++) {
                if (headings[i] != null) {
                    path.add(headings[i]);
                }
            }

            title = path.toString();
            body.setLength(0);
        }

        addSection(documents, guide, title, body);

        return documents;
    }

    /**
     * Adds one section to the list if it has any text, with its guide and
     * heading path as metadata.
     *
     * @param documents The list to add to.
     * @param guide     The guide's name, e.g. {@code Spring-Boot-3.0-Migration-Guide}.
     * @param title     The heading path of the section.
     * @param body      The section's text, without its heading.
     */
    private void addSection(final List<Document> documents
            , final String guide
            , final String title
            , final StringBuilder body) {

        final var text = body.toString().strip();

        if (!text.isEmpty()) {
            documents.add(new Document(title + "\n\n" + text
                    , Map.of("guide", guide, "title", title)));
        }
    }
}
