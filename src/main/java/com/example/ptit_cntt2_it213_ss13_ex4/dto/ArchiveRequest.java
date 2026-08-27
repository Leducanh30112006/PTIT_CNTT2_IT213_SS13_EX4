package com.example.ptit_cntt2_it213_ss13_ex4.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;

public record ArchiveRequest(
        @JsonProperty(required = true)
        @JsonPropertyDescription("The directory path containing the .log files to archive (e.g. C:/data/logistics/logs/)")
        String logDirectoryPath,

        @JsonProperty(required = true)
        @JsonPropertyDescription("The name of the resulting zip archive (e.g. logs_archive_2026.zip)")
        String archiveZipName
) {
}
