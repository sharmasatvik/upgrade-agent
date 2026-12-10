package com.springai.upgradeagent.build;

/**
 * Shows the compile error faced while running the build process.
 *
 * @param file    The file name.
 * @param line    The line number.
 * @param column  The column number.
 * @param message The message of the error.
 */
public record CompileError(String file, int line, int column, String message) {
}
