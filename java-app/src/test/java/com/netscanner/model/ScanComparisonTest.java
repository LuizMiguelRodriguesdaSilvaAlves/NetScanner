package com.netscanner.model;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Regression tests for scan comparison rules and change classification. */
class ScanComparisonTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void comparesHostDiscoveryAndFindsNewMissingAndChangedHosts() {
        ScanReport baseline = report(1, "HOST_DISCOVERY", "127.0.0.0/29",
                host("127.0.0.1", "alpha.local", 22),
                host("127.0.0.2", "beta.local"));
        ScanReport current = report(2, "HOST_DISCOVERY", "127.0.0.0/29",
                host("127.0.0.1", "alpha.local", 22, 443),
                host("127.0.0.3", "gamma.local", 80));

        ScanComparison comparison = ScanComparison.compare(baseline, current);

        assertEquals(2, comparison.summary().baselineItems());
        assertEquals(2, comparison.summary().currentItems());
        assertEquals(1, comparison.summary().added());
        assertEquals(1, comparison.summary().removed());
        assertEquals(1, comparison.summary().changed());
        assertEquals(0, comparison.summary().unchanged());
        assertTrue(comparison.changes().stream().anyMatch(change ->
                change.item().equals("127.0.0.3") && change.type().equals("NEWLY DISCOVERED HOST")));
        assertTrue(comparison.changes().stream().anyMatch(change ->
                change.item().equals("127.0.0.2") && change.type().equals("NO LONGER RESPONDING")));
        assertTrue(comparison.changes().stream().anyMatch(change ->
                change.item().equals("127.0.0.1") && change.type().equals("HOST DETAILS CHANGED")
                        && change.current().contains("443")));
    }

    @Test
    void ignoresHostLatencyFluctuationsWhenTheHostDetailsAreUnchanged() {
        ObjectNode oldHost = host("127.0.0.1", "router.local", 22);
        oldHost.put("latency_ms", 1.2);
        ObjectNode newHost = host("127.0.0.1", "router.local", 22);
        newHost.put("latency_ms", 8.7);

        ScanComparison comparison = ScanComparison.compare(
                report(10, "HOST_DISCOVERY", "127.0.0.0/30", oldHost),
                report(11, "HOST_DISCOVERY", "127.0.0.0/30", newHost)
        );

        assertEquals(1, comparison.summary().unchanged());
        assertTrue(comparison.changes().isEmpty());
    }

    @Test
    void comparesTcpPortStatesAndReportsScopeChangesSeparately() {
        ScanReport baseline = report(20, "TCP_PORT_SCAN", "127.0.0.1",
                port(22, "open", "SSH"),
                port(80, "closed", null),
                port(443, "filtered", null),
                port(8080, "open", "HTTP alternate"));
        ScanReport current = report(21, "TCP_PORT_SCAN", "127.0.0.1",
                port(22, "closed", null),
                port(80, "open", "HTTP"),
                port(443, "filtered", null),
                port(8443, "open", null));

        ScanComparison comparison = ScanComparison.compare(baseline, current);

        assertEquals(4, comparison.summary().baselineItems());
        assertEquals(4, comparison.summary().currentItems());
        assertEquals(1, comparison.summary().added());
        assertEquals(1, comparison.summary().removed());
        assertEquals(2, comparison.summary().changed());
        assertEquals(1, comparison.summary().unchanged());
        assertTrue(comparison.changes().stream().anyMatch(change ->
                change.item().equals("22") && change.type().equals("NO LONGER OPEN")));
        assertTrue(comparison.changes().stream().anyMatch(change ->
                change.item().equals("80") && change.type().equals("NEWLY OPEN")));
        assertTrue(comparison.changes().stream().anyMatch(change ->
                change.item().equals("8080") && change.type().equals("REMOVED FROM SCAN SCOPE")));
        assertTrue(comparison.changes().stream().anyMatch(change ->
                change.item().equals("8443") && change.type().equals("ADDED TO SCAN SCOPE")));
    }

    @Test
    void detectsServiceHintChangesOnlyForPortsThatRemainOpen() {
        ScanComparison comparison = ScanComparison.compare(
                report(30, "TCP_PORT_SCAN", "127.0.0.1", port(8080, "open", "HTTP")),
                report(31, "TCP_PORT_SCAN", "127.0.0.1", port(8080, "open", "HTTP alternate"))
        );

        assertEquals(1, comparison.summary().changed());
        assertEquals("SERVICE HINT CHANGED", comparison.changes().get(0).type());
    }

    @Test
    void rejectsSameScanDifferentTargetsAndDifferentOperations() {
        ScanReport discovery = report(40, "HOST_DISCOVERY", "127.0.0.0/30",
                host("127.0.0.1", "localhost", 22));
        ScanReport otherTarget = report(41, "HOST_DISCOVERY", "127.0.0.4/30",
                host("127.0.0.5", "other.local", 22));
        ScanReport portScan = report(42, "TCP_PORT_SCAN", "127.0.0.1",
                port(22, "open", "SSH"));

        assertThrows(IllegalArgumentException.class,
                () -> ScanComparison.compare(discovery, otherTarget));
        assertThrows(IllegalArgumentException.class,
                () -> ScanComparison.compare(discovery, portScan));
        assertThrows(IllegalArgumentException.class,
                () -> ScanComparison.compare(discovery, discovery));
    }

    private static ScanReport report(
            long id,
            String type,
            String target,
            ObjectNode... rows
    ) {
        ObjectNode details = MAPPER.createObjectNode();
        if ("HOST_DISCOVERY".equals(type)) {
            ArrayNode hosts = details.putArray("hosts");
            for (ObjectNode row : rows) {
                hosts.add(row);
            }
        } else {
            ArrayNode results = details.putArray("results");
            for (ObjectNode row : rows) {
                results.add(row);
            }
        }
        ScanHistoryEntry entry = new ScanHistoryEntry(
                id, type, target, "2026-12-13T12:00:00Z", rows.length, rows.length, 0, 0);
        return new ScanReport(entry, details);
    }

    private static ObjectNode host(String ip, String hostname, int... ports) {
        ObjectNode host = MAPPER.createObjectNode();
        host.put("ip", ip);
        if (hostname == null) {
            host.putNull("hostname");
        } else {
            host.put("hostname", hostname);
        }
        ArrayNode openPorts = host.putArray("open_ports");
        for (int port : ports) {
            openPorts.add(port);
        }
        return host;
    }

    private static ObjectNode port(int number, String state, String serviceHint) {
        ObjectNode port = MAPPER.createObjectNode();
        port.put("port", number);
        port.put("state", state);
        if (serviceHint == null) {
            port.putNull("service_hint");
        } else {
            port.put("service_hint", serviceHint);
        }
        return port;
    }
}
