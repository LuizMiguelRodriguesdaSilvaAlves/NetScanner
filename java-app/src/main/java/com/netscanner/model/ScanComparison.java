package com.netscanner.model;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * Immutable, domain-level comparison of two persisted scans.
 *
 * Comparisons are deliberately limited to the same operation and exact target.
 * Latency and duration are not treated as configuration changes because they
 * naturally fluctuate between otherwise equivalent scans.
 */
public record ScanComparison(
        ScanReport baseline,
        ScanReport current,
        Summary summary,
        List<Change> changes
) {
    public ScanComparison {
        if (baseline == null || current == null || summary == null || changes == null) {
            throw new IllegalArgumentException("Two reports, a summary and a change list are required.");
        }
        changes = List.copyOf(changes);
    }

    /** Compares two compatible reports and returns deterministic summary and change rows. */
    public static ScanComparison compare(ScanReport baseline, ScanReport current) {
        validateComparable(baseline, current);
        return baseline.entry().isHostDiscovery()
                ? compareHosts(baseline, current)
                : comparePorts(baseline, current);
    }

    /** Enforces chronological order, matching operation type, and an identical target. */
    private static void validateComparable(ScanReport baseline, ScanReport current) {
        if (baseline == null || current == null) {
            throw new IllegalArgumentException("Select two saved scans before comparing.");
        }
        if (baseline.entry().id() >= current.entry().id()) {
            throw new IllegalArgumentException("The baseline scan must be older than the comparison scan.");
        }
        if (!baseline.entry().scanType().equals(current.entry().scanType())) {
            throw new IllegalArgumentException("Only scans that use the same operation can be compared.");
        }
        if (!baseline.entry().target().equals(current.entry().target())) {
            throw new IllegalArgumentException("Only scans with the exact same target can be compared.");
        }
    }

    /** Compares discovered hosts by IP, hostname, and discovery probe port set. */
    private static ScanComparison compareHosts(ScanReport baseline, ScanReport current) {
        Map<String, HostSnapshot> before = readHosts(baseline.details());
        Map<String, HostSnapshot> after = readHosts(current.details());
        Set<String> addresses = new TreeSet<>();
        addresses.addAll(before.keySet());
        addresses.addAll(after.keySet());

        List<Change> changes = new ArrayList<>();
        int added = 0;
        int removed = 0;
        int changed = 0;
        int unchanged = 0;

        for (String address : addresses) {
            HostSnapshot previous = before.get(address);
            HostSnapshot latest = after.get(address);
            if (previous == null) {
                added++;
                changes.add(new Change(address, "NEWLY DISCOVERED HOST", "Not present",
                        describeHost(latest)));
            } else if (latest == null) {
                removed++;
                changes.add(new Change(address, "NO LONGER RESPONDING",
                        describeHost(previous), "Not present"));
            } else {
                List<String> differences = new ArrayList<>();
                if (!previous.hostname().equals(latest.hostname())) {
                    differences.add("Hostname: " + display(previous.hostname())
                            + " → " + display(latest.hostname()));
                }
                Set<Integer> newlyOpen = new TreeSet<>(latest.openPorts());
                newlyOpen.removeAll(previous.openPorts());
                Set<Integer> noLongerOpen = new TreeSet<>(previous.openPorts());
                noLongerOpen.removeAll(latest.openPorts());
                if (!newlyOpen.isEmpty()) {
                    differences.add("Newly open probe ports: " + newlyOpen);
                }
                if (!noLongerOpen.isEmpty()) {
                    differences.add("No longer open probe ports: " + noLongerOpen);
                }

                if (differences.isEmpty()) {
                    unchanged++;
                } else {
                    changed++;
                    changes.add(new Change(address, "HOST DETAILS CHANGED",
                            String.join("; ", hostDetails(previous)),
                            String.join("; ", differences)));
                }
            }
        }

        Summary summary = new Summary(before.size(), after.size(), added, removed, changed, unchanged);
        return new ScanComparison(baseline, current, summary, changes);
    }

    private static Map<String, HostSnapshot> readHosts(JsonNode details) {
        Map<String, HostSnapshot> hosts = new TreeMap<>();
        JsonNode values = details.path("hosts");
        if (!values.isArray()) {
            return hosts;
        }
        for (JsonNode host : values) {
            String address = host.path("ip").asText("").trim();
            if (address.isEmpty()) {
                continue;
            }
            String hostname = host.path("hostname").isTextual()
                    ? host.path("hostname").asText().trim() : "";
            Set<Integer> ports = new TreeSet<>();
            JsonNode openPorts = host.path("open_ports");
            if (openPorts.isArray()) {
                for (JsonNode port : openPorts) {
                    int number = port.asInt(-1);
                    if (number >= 1 && number <= 65535) {
                        ports.add(number);
                    }
                }
            }
            hosts.put(address, new HostSnapshot(hostname, Collections.unmodifiableSet(ports)));
        }
        return hosts;
    }

    private static List<String> hostDetails(HostSnapshot host) {
        return List.of("Hostname: " + display(host.hostname()), "Open probe ports: " + host.openPorts());
    }

    private static String describeHost(HostSnapshot host) {
        return String.join("; ", hostDetails(host));
    }

    /** Compares TCP states while keeping scan-scope changes distinct from port-state changes. */
    private static ScanComparison comparePorts(ScanReport baseline, ScanReport current) {
        Map<Integer, PortSnapshot> before = readPorts(baseline.details());
        Map<Integer, PortSnapshot> after = readPorts(current.details());
        Set<Integer> ports = new TreeSet<>();
        ports.addAll(before.keySet());
        ports.addAll(after.keySet());

        List<Change> changes = new ArrayList<>();
        int added = 0;
        int removed = 0;
        int changed = 0;
        int unchanged = 0;

        for (int port : ports) {
            PortSnapshot previous = before.get(port);
            PortSnapshot latest = after.get(port);
            if (previous == null) {
                changed++;
                changes.add(new Change(Integer.toString(port), "ADDED TO SCAN SCOPE",
                        "Not scanned", describePort(latest)));
            } else if (latest == null) {
                changed++;
                changes.add(new Change(Integer.toString(port), "REMOVED FROM SCAN SCOPE",
                        describePort(previous), "Not scanned"));
            } else if (!previous.state().equals(latest.state())) {
                if ("open".equals(latest.state())) {
                    added++;
                    changes.add(new Change(Integer.toString(port), "NEWLY OPEN",
                            describePort(previous), describePort(latest)));
                } else if ("open".equals(previous.state())) {
                    removed++;
                    changes.add(new Change(Integer.toString(port), "NO LONGER OPEN",
                            describePort(previous), describePort(latest)));
                } else {
                    changed++;
                    changes.add(new Change(Integer.toString(port), "STATE CHANGED",
                            describePort(previous), describePort(latest)));
                }
            } else if ("open".equals(latest.state())
                    && !previous.serviceHint().equals(latest.serviceHint())) {
                changed++;
                changes.add(new Change(Integer.toString(port), "SERVICE HINT CHANGED",
                        describePort(previous), describePort(latest)));
            } else {
                unchanged++;
            }
        }

        Summary summary = new Summary(before.size(), after.size(), added, removed, changed, unchanged);
        return new ScanComparison(baseline, current, summary, changes);
    }

    private static Map<Integer, PortSnapshot> readPorts(JsonNode details) {
        Map<Integer, PortSnapshot> ports = new TreeMap<>();
        JsonNode values = details.path("results");
        if (!values.isArray()) {
            return ports;
        }
        for (JsonNode result : values) {
            int port = result.path("port").asInt(-1);
            if (port < 1 || port > 65535) {
                continue;
            }
            String state = result.path("state").asText("unknown").trim().toLowerCase(Locale.ROOT);
            String hint = result.path("service_hint").isTextual()
                    ? result.path("service_hint").asText().trim() : "";
            ports.put(port, new PortSnapshot(state, hint));
        }
        return ports;
    }

    private static String describePort(PortSnapshot port) {
        return "State: " + port.state() + "; Service hint: " + display(port.serviceHint());
    }

    private static String display(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }

    private record HostSnapshot(String hostname, Set<Integer> openPorts) {
    }

    private record PortSnapshot(String state, String serviceHint) {
    }

    /** Counts comparable items and classifies the observed changes. */
    public record Summary(
            long baselineItems,
            long currentItems,
            int added,
            int removed,
            int changed,
            int unchanged
    ) {
    }

    /** One human-readable difference between the baseline and comparison scans. */
    public record Change(String item, String type, String previous, String current) {
        public Change {
            if (item == null || type == null || previous == null || current == null) {
                throw new IllegalArgumentException("Change values must not be null.");
            }
        }
    }
}
