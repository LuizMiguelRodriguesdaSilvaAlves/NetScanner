package com.netscanner.model;

import com.fasterxml.jackson.databind.JsonNode;

/** Full persisted JSON result paired with its compact history entry. */
public record ScanReport(ScanHistoryEntry entry, JsonNode details) {
    public ScanReport {
        if (entry == null || details == null || !details.isObject()) {
            throw new IllegalArgumentException("A report entry and object details are required.");
        }
    }
}
