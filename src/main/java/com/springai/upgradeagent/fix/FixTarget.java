package com.springai.upgradeagent.fix;

import java.util.List;

/**
 * The target which the LLM has to fix. Moves with one file and it's problems,
 * highlighting the lines which they are on.
 *
 * @param file     The file name.
 * @param problems The problems in the file.
 * @param lines    The line numbers.
 */
public record FixTarget(String file, List<String> problems, List<Integer> lines) {}
