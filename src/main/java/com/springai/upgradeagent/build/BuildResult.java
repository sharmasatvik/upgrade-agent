package com.springai.upgradeagent.build;

import java.util.List;

/**
 * Returns the build result.
 *
 * @param status        The status of the build.
 * @param compileErrors The compilation errors, if any.
 * @param testFailures  The test failures, if any.
 * @param outputTail    The output tail.
 */
public record BuildResult(Status status
        , List<CompileError> compileErrors
        , List<TestFailure> testFailures
        , String outputTail) {

    private static final List<String> SYNTAX_MARKERS = List.of(
            "<identifier> expected", "';' expected", "')' expected", "illegal start of",
            "class, interface, enum, or record expected", "reached end of file while parsing",
            "unclosed", "not a statement");

    /**
     * Returns whether the file has syntax errors.
     *
     * @return {@code true} if the file has syntax errors, {@code false}
     * otherwise.
     */
    public boolean hasSyntaxErrors() {
        return compileErrors.stream()
                            .anyMatch(e -> SYNTAX_MARKERS.stream().anyMatch(e.message()::contains));
    }

    /**
     * Returns whether the build was successful or not.
     *
     * @return Whether the build was successful or not.
     */
    public boolean success() {
        return status == Status.SUCCESS;
    }

    /**
     * Returns the number of problems faced while running the build.
     *
     * @return The number of problems faced while running the build.
     */
    public int problemCount() {
        return switch (status) {
            case SUCCESS -> 0;
            case TEST_FAILURE -> testFailures.size();
            case COMPILE_ERROR -> compileErrors.size();
            default -> 1;
        };
    }

    /**
     * Returns the number of errors in a file.
     *
     * @param file The file path.
     *
     * @return The number of errors in the file.
     */
    public long errorsIn(final String file) {
        return compileErrors.stream().filter(e -> e.file().equals(file)).count();
    }

    /**
     * Compares the status code received in the build result with the ordinal.
     *
     * @param result The build result.
     *
     * @return Whether the current build status is better or not.
     */
    public boolean isBetterThan(final BuildResult result) {
        if (status != result.status) {
            return status.ordinal() < result.status.ordinal();
        }

        return problemCount() < result.problemCount();
    }

    /**
     * The status of the build. Ordered from Best -> Worst so that the ordinal
     * can be compared between two statuses.
     */
    public enum Status {SUCCESS, TEST_FAILURE, COMPILE_ERROR, POM_ERROR, UNKNOWN_ERROR, TIMEOUT}
}
