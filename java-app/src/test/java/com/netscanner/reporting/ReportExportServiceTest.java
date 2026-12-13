package com.netscanner.reporting;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.netscanner.model.ScanHistoryEntry;
import com.netscanner.model.ScanReport;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests report formatting independently from JavaFX dialogs and controls. */
class ReportExportServiceTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private final ReportExportService exporter = new ReportExportService();

    @Test
    void createsCsvSummaryEvenWhenThereAreNoDetailRows() {
        ObjectNode details = MAPPER.createObjectNode();
        details.put("duration_ms", 2.5);
        details.putArray("results");
        ScanReport report = report("TCP_PORT_SCAN", "127.0.0.1", details);

        String csv = exporter.toCsv(report);

        assertTrue(csv.startsWith("\uFEFF"));
        assertTrue(csv.contains("\"SUMMARY\""));
        assertFalse(csv.contains("\"DETAIL\""));
        assertTrue(csv.contains("\"127.0.0.1\""));
    }

    @Test
    void protectsCsvFormulaCellsAndEscapesQuotes() {
        ObjectNode details = MAPPER.createObjectNode();
        details.putArray("results");
        ScanReport report = report("TCP_PORT_SCAN", "=HYPERLINK(\"https://example.invalid\",\"open\")", details);

        String csv = exporter.toCsv(report);

        assertTrue(csv.contains("'=HYPERLINK"));
        assertTrue(csv.contains("\"\"https://example.invalid\"\""));
    }

    @Test
    void escapesDynamicContentInHtmlReports() {
        ObjectNode details = MAPPER.createObjectNode();
        ArrayNode results = details.putArray("results");
        results.addObject()
                .put("port", 8080)
                .put("state", "open")
                .put("service_hint", "<script>alert('x')</script>")
                .put("latency_ms", 1.2);
        ScanReport report = report("TCP_PORT_SCAN", "127.0.0.1 & <lab>", details);

        String html = exporter.toHtml(report);

        assertTrue(html.contains("127.0.0.1 &amp; &lt;lab&gt;"));
        assertTrue(html.contains("&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt;"));
        assertFalse(html.contains("<script>alert"));
    }

    @Test
    void mapsDiscoveryRowsIntoPreviewValues() {
        ObjectNode details = MAPPER.createObjectNode();
        ArrayNode hosts = details.putArray("hosts");
        hosts.addObject()
                .put("ip", "127.0.0.1")
                .put("hostname", "localhost")
                .putArray("open_ports").add(22);
        ScanReport report = report("HOST_DISCOVERY", "127.0.0.1/32", details);

        var rows = exporter.buildRows(report);

        assertEquals(1, rows.size());
        assertEquals("127.0.0.1", rows.get(0).item());
        assertEquals("localhost", rows.get(0).name());
        assertEquals("22", rows.get(0).details());
    }

    private static ScanReport report(String scanType, String target, ObjectNode details) {
        ScanHistoryEntry entry = new ScanHistoryEntry(
                1, scanType, target, "2026-12-13T12:00:00Z", 1, 1, 1, 0);
        return new ScanReport(entry, details);
    }
}
