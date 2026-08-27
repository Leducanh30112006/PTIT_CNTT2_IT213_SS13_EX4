package com.example.ptit_cntt2_it213_ss13_ex4.dto;

/**
 * Record response for post office audit endpoint.
 */
public record AuditApiResponse(
        String postOfficeCode,
        int totalDelayedOrders,
        String reportFilePath,
        String archiveStatus,
        long executionTimeMs,
        String aiSummary
) {
}
