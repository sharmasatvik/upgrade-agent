package com.springai.upgradeagent.common;

import com.fasterxml.jackson.annotation.JsonCreator;

/**
 * Risk level associated with the migration of any file.
 */
public enum RiskLevel {
    LOW, MEDIUM, HIGH;

    @JsonCreator
    public static RiskLevel from(final String value) {
        return RiskLevel.valueOf(value.trim().toUpperCase());
    }
}
