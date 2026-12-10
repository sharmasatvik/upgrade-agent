package com.springai.upgradeagent.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * General tool to read the project files and directories.
 */
public class ProjectFileTools {

    private final Path projectRoot;

    public ProjectFileTools(final Path projectRoot) {
        this.projectRoot = projectRoot;
    }

    /**
     * Lists all the file in the specified project with the given file extension
     * such as ".java" or ".xml".
     *
     * @param extension The file extension to list, must be mentioned without the
     *                  "." for example: just java, or xml.
     *
     * @return The list of files.
     *
     * @throws IOException I/O exception in case of file read failure.
     */
    @Tool
    public String listFiles(@ToolParam final String extension) throws IOException {
        try (final var paths = Files.walk(this.projectRoot)) {
            return paths.filter(p -> p.toString().endsWith("." + extension))
                        .map(p -> projectRoot.relativize(p).toString())
                        .limit(200)
                        .reduce("", (a, b) -> a + b + "\n");
        }
    }

    /**
     * Reads a file from the path specified.
     *
     * @param relativePath The relative path of the file to read.
     *
     * @return The content of the file.
     *
     * @throws IOException I/O exception in case of failure to read the file.
     */
    public String readFile(@ToolParam final String relativePath) throws IOException {
        final var file = projectRoot.resolve(relativePath)
                                    .normalize();

        if (!file.startsWith(projectRoot)) {
            return "ERROR: access outside of project root is not allowed";
        }

        return Files.readString(file);
    }
}
