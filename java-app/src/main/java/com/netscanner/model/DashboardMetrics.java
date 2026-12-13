package com.netscanner.model;

/** Immutable aggregate of values displayed by the dashboard metric cards. */
public record DashboardMetrics(
        long totalScans,
        long activeHosts,
        long openPorts,
        long serviceHints
) {
    /** Returns a zero-value aggregate for an empty scan history. */
    public static DashboardMetrics empty() {
        return new DashboardMetrics(0, 0, 0, 0);
    }
}
