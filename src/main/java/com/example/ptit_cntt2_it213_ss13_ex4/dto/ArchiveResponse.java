package com.example.ptit_cntt2_it213_ss13_ex4.dto;

public record ArchiveResponse(
        String archiveFilePath,
        int filesArchivedCount,
        long freedSpaceBytes,
        String status,
        String message
) {
    public static ArchiveResponse success(String archiveFilePath, int count, long freedBytes) {
        return new ArchiveResponse(
                archiveFilePath,
                count,
                freedBytes,
                "SUCCESS",
                String.format("Successfully compressed %d log file(s) into %s and freed %d bytes.", count, archiveFilePath, freedBytes)
        );
    }

    public static ArchiveResponse failure(String message) {
        return new ArchiveResponse(null, 0, 0L, "FAILED", message);
    }
}
