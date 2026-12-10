package com.springai.upgradeagent.fix;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Searches the file and replaces the code.
 *
 * @param search  The keyword to search.
 * @param replace The keyword to replace with.
 */
public record Edit(@JsonProperty(required = true) String search
        , @JsonProperty(required = true) String replace
) {}
