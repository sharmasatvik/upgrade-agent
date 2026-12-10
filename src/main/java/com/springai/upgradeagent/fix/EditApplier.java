package com.springai.upgradeagent.fix;

import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Applies edits to the file.
 */
@Component
public class EditApplier {

    /**
     * Prevents the LLM from forcefully deleting a test. Known as <b>Reward
     * Hacking</b> where the LLM will delete the test case
     * just to make the build pass.
     */
    private static int count(String text, String token) {
        int n = 0;
        for (int i = text.indexOf(token); i >= 0; i = text.indexOf(token, i + 1)) {
            n++;
        }
        return n;
    }

    private static String shorten(final String s) {
        final var oneLine = s.strip().replace("\n", " ⏎ ");

        return oneLine.length() > 120 ? oneLine.substring(0, 120) + "..." : oneLine;
    }

    /**
     * Applies the fixes to the repository.
     *
     * @param repo The repository to fix.
     * @param fix  The fixes applied.
     *
     * @return The final result.
     *
     * @throws IOException if there is an error reading the file.
     */
    public ApplyResult apply(final Path repo, final FileFix fix) throws IOException {
        final var root = repo.toAbsolutePath().normalize();
        final var file = root.resolve(fix.path()).normalize();

        if (!file.startsWith(root)) {
            return ApplyResult.rejected("path is outside the repository: " + fix.path());
        }

        if (!Files.isRegularFile(file)) {
            return ApplyResult.rejected("file does not exist: " + fix.path());
        }

        if (fix.edits() == null || fix.edits().isEmpty()) {
            return ApplyResult.rejected("the fix contained no edits");
        }

        final var original = Files.readString(file);

        final var windowsLineEndings = original.contains("\r\n");

        var content = original.replace("\r\n", "\n");

        for (final var edit : fix.edits()) {
            final var search = edit.search().replace("\r\n", "\n");
            final var replace = edit.replace().replace("\r\n", "\n");

            if (search.isBlank()) {
                return ApplyResult.rejected("an edit had empty search text");
            }

            if (search.equals(replace)) {
                return ApplyResult.rejected("search and replace are identical" +
                        ", so the edit changes nothing");
            }

            if (count(replace, "@Test") < count(search, "@Test")) {
                return ApplyResult.rejected("removing tests is not allowed");
            }

            final var first = content.indexOf(search);

            if (first < 0) {
                // clearer feedback when search isn't found
                return ApplyResult.rejected("search text not found in the file" +
                        ". \"search\" must contain only the CURRENT text, copied" +
                        " exactly; the new text goes in \"replace\". You sent: " +
                        shorten(search));
            }

            if (content.indexOf(search, first + 1) >= 0) {
                return ApplyResult.rejected("search text appears more than " +
                        "once; include more context: " + shorten(search));
            }

            content = content.substring(0, first) + replace + content.substring(first + search.length());
        }

        if (windowsLineEndings) {
            content = content.replace("\n", "\r\n");
        }

        Files.writeString(file, content, StandardCharsets.UTF_8);

        return ApplyResult.ok();
    }

    /**
     * The final result after applying the suggested changes.
     *
     * @param applied Whether the changes were applied or not.
     * @param problem The problem with the file.
     */
    public record ApplyResult(boolean applied, String problem) {
        static ApplyResult ok() {
            return new ApplyResult(true, null);
        }

        static ApplyResult rejected(final String why) {
            return new ApplyResult(false, why);
        }
    }
}
