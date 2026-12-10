package com.springai.upgradeagent.build;

/**
 * Shows the test failure errors when building the project.
 *
 * @param testClass  The name of the test class that failed.
 * @param testMethod The name of the test method that failed.
 * @param message    The message associated.
 */
public record TestFailure(String testClass, String testMethod, String message) {
}
