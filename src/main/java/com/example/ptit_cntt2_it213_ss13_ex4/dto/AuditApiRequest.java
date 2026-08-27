package com.example.ptit_cntt2_it213_ss13_ex4.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

public record AuditApiRequest(
        @JsonProperty("postOfficeCode")
        String postOfficeCode
) {
}
