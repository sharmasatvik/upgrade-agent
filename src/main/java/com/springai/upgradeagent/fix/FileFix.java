package com.springai.upgradeagent.fix;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * The fixes applied to the file.
 *
 * @param path        The path of the file.
 * @param explanation The explanation behind the fix.
 * @param edits       The edits made to the file.
 */
public record FileFix(@JsonProperty(required = true) String path
        , @JsonProperty(required = true) String explanation
        , @JsonProperty(required = true) List<Edit> edits
) {}
