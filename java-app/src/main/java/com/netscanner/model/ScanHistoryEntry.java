package com.netscanner.model;

/** Immutable summary of one persisted scan, without its complete JSON result payload. */
public record ScanHistoryEntry(
        long id,
        String scanType,
        String target,
        String scannedAt,
        long scannedCount,
        long activeCount,
        long openCount,
        long serviceHintCount
) {
    /** Identifies whether this entry represents a host discovery operation. */
    public boolean isHostDiscovery() {
        return "HOST_DISCOVERY".equals(scanType);
    }

    /** Returns the human-readable operation name used by the UI. */
    public String typeLabel() {
        return "HOST_DISCOVERY".equals(scanType) ? "Host Discovery" : "TCP Port Scan";
    }

    /** Builds the compact result summary shown in scan history tables. */
    public String summaryLabel() {
        if ("HOST_DISCOVERY".equals(scanType)) {
            return activeCount + " active / " + scannedCount + " scanned";
        }
        return openCount + " open / " + scannedCount + " scanned";
    }
}
