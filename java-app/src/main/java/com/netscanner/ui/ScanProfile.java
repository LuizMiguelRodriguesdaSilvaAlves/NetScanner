package com.netscanner.ui;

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
    public boolean isHostDiscovery() {
        return "HOST_DISCOVERY".equals(scanType);
    }

    public String operationLabel() {
        return isHostDiscovery() ? "Host Discovery" : "TCP Port Scan";
    }

    public String settingsSummary() {
        String common = timeoutMs + " ms timeout · " + maxWorkers + " workers";
        return isHostDiscovery() ? common : ports + " · " + common;
    }
}
