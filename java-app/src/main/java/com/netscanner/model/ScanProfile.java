package com.netscanner.model;

/** A reusable, locally stored configuration for one supported scan operation. */
public record ScanProfile(
        long id,
        String name,
        String scanType,
        String target,
        String ports,
        int timeoutMs,
        int maxWorkers,
        String createdAt,
        String updatedAt
) {
    /** Returns whether this reusable profile configures host discovery. */
    public boolean isHostDiscovery() {
        return "HOST_DISCOVERY".equals(scanType);
    }

    /** Returns the display name for the profile's scan operation. */
    public String operationLabel() {
        return isHostDiscovery() ? "Host Discovery" : "TCP Port Scan";
    }

    /** Formats the profile's main settings for the saved-profile table. */
    public String settingsSummary() {
        String common = timeoutMs + " ms timeout · " + maxWorkers + " workers";
        return isHostDiscovery() ? common : ports + " · " + common;
    }
}
