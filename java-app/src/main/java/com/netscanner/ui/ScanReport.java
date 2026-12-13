package com.netscanner.ui;

import com.fasterxml.jackson.databind.JsonNode;

/** Full persisted result data used to render and export one scan report. */
public record ScanReport(ScanHistoryEntry entry, JsonNode details) {
    public ScanReport {
        if (entry == null || details == null || !details.isObject()) {
            throw new IllegalArgumentException("A report entry and object details are required.");
        }
    }
}
