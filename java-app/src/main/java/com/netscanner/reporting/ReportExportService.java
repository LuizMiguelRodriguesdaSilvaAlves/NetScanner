package com.netscanner.reporting;

import com.fasterxml.jackson.databind.JsonNode;
import com.netscanner.model.ScanHistoryEntry;
import com.netscanner.model.ScanReport;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Converts saved scan records into portable HTML and CSV documents.
 *
 * <p>The JavaFX view is responsible for choosing a destination. This service owns
 * the export formats, escaping rules, and file-writing behavior.</p>
 */
public final class ReportExportService {

    /** Builds display-ready rows shared by the report preview and export formats. */
    public List<ReportRow> buildRows(ScanReport report) {
        Objects.requireNonNull(report, "report must not be null");
        List<ReportRow> rows = new ArrayList<>();
        JsonNode details = report.details();

        if (report.entry().isHostDiscovery()) {
            JsonNode hosts = details.path("hosts");
            if (hosts.isArray()) {
                for (JsonNode host : hosts) {
                    rows.add(new ReportRow(
                            host.path("ip").asText("—"),
                            host.path("hostname").asText("—"),
                            "ACTIVE",
                            formatPorts(host.path("open_ports")),
                            formatLatency(host.path("latency_ms"))
                    ));
                }
            }
        } else {
            JsonNode results = details.path("results");
            if (results.isArray()) {
                for (JsonNode result : results) {
                    String service = result.path("service_hint").asText("");
                    rows.add(new ReportRow(
                            result.path("port").asText("—"),
                            service.isBlank() ? "—" : service,
                            result.path("state").asText("unknown").toUpperCase(Locale.ROOT),
                            "TCP connect",
                            formatLatency(result.path("latency_ms"))
                    ));
                }
            }
        }
        return List.copyOf(rows);
    }

    /** Creates a UTF-8 CSV document, including a summary record for empty scans. */
    public String toCsv(ScanReport report) {
        Objects.requireNonNull(report, "report must not be null");
        StringBuilder csv = new StringBuilder("\uFEFF");
        boolean discovery = report.entry().isHostDiscovery();
        JsonNode details = report.details();

        csvRow(csv, "row_type", "scan_id", "scan_type", "target", "scanned_at",
                "scanned_count", "active_hosts", "open_ports_count", "service_hint_count", "duration_ms",
                "host_ip", "hostname", "host_open_ports", "tcp_port", "port_state", "service_hint", "latency_ms");

        // Keep a summary record even when a scan returned no detailed hosts or ports.
        csvRow(csv, "SUMMARY",
                Long.toString(report.entry().id()),
                report.entry().scanType(),
                report.entry().target(),
                report.entry().scannedAt(),
                Long.toString(report.entry().scannedCount()),
                discovery ? Long.toString(report.entry().activeCount()) : "",
                discovery ? "" : Long.toString(report.entry().openCount()),
                Long.toString(report.entry().serviceHintCount()),
                details.path("duration_ms").asText(""),
                "", "", "", "", "", "", "");

        JsonNode resultRows = details.path(discovery ? "hosts" : "results");
        if (resultRows.isArray()) {
            for (JsonNode row : resultRows) {
                if (discovery) {
                    csvRow(csv, "DETAIL",
                            Long.toString(report.entry().id()),
                            report.entry().scanType(),
                            report.entry().target(),
                            report.entry().scannedAt(),
                            "", "", "", "", "",
                            row.path("ip").asText(""),
                            row.path("hostname").asText(""),
                            formatPorts(row.path("open_ports")),
                            "", "", "",
                            row.path("latency_ms").asText(""));
                } else {
                    csvRow(csv, "DETAIL",
                            Long.toString(report.entry().id()),
                            report.entry().scanType(),
                            report.entry().target(),
                            report.entry().scannedAt(),
                            "", "", "", "", "",
                            "", "", "",
                            row.path("port").asText(""),
                            row.path("state").asText(""),
                            row.path("service_hint").asText(""),
                            row.path("latency_ms").asText(""));
                }
            }
        }
        return csv.toString();
    }

    /** Creates a self-contained HTML report that can be opened or printed as PDF. */
    public String toHtml(ScanReport report) {
        Objects.requireNonNull(report, "report must not be null");
        ScanHistoryEntry entry = report.entry();
        JsonNode details = report.details();
        boolean discovery = entry.isHostDiscovery();
        StringBuilder rows = new StringBuilder();

        for (ReportRow row : buildRows(report)) {
            rows.append("<tr><td>").append(html(row.item()))
                    .append("</td><td>").append(html(row.name()))
                    .append("</td><td>").append(html(row.state()))
                    .append("</td><td>").append(html(row.details()))
                    .append("</td><td>").append(html(row.latency()))
                    .append("</td></tr>");
        }
        if (rows.isEmpty()) {
            rows.append("<tr><td colspan=\"5\">No detail rows were returned by this scan.</td></tr>");
        }

        String metricOneTitle = discovery ? "Hosts scanned" : "Ports scanned";
        String metricOne = Long.toString(entry.scannedCount());
        String metricTwoTitle = discovery ? "Active hosts" : "Open ports";
        String metricTwo = Long.toString(discovery ? entry.activeCount() : entry.openCount());
        String metricThreeTitle = discovery ? "Duration" : "Service hints";
        String metricThree = discovery
                ? formatDuration(details.path("duration_ms")) : Long.toString(entry.serviceHintCount());
        String note = discovery
                ? "Open ports shown for each host are limited to the discovery probe set (22, 53, 80, 443, 445 and 3389)."
                : "Service hints are conventional associations based on TCP port numbers; they do not confirm the service actually running.";
        String firstHeader = discovery ? "Host IP" : "TCP Port";
        String secondHeader = discovery ? "Hostname" : "Service hint";
        String thirdHeader = discovery ? "Status" : "State";
        String fourthHeader = discovery ? "Open ports" : "Method";

        return """
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <title>NetScanner Report #%d</title>
                  <style>
                    body{font-family:Segoe UI,Arial,sans-serif;margin:0;padding:36px;background:#f1f5f9;color:#172033}
                    main{max-width:1100px;margin:0 auto;background:#fff;padding:38px;border-radius:14px}
                    h1{margin:0 0 8px;font-size:28px} .muted{color:#64748b}
                    .meta{display:flex;flex-wrap:wrap;gap:10px 26px;margin:24px 0}
                    .meta strong{display:block;font-size:11px;color:#64748b;text-transform:uppercase;margin-bottom:5px}
                    .metrics{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:12px;margin:24px 0}
                    .metric{background:#f1f5f9;padding:16px;border-radius:9px}
                    .metric span{display:block;color:#64748b;font-size:11px;text-transform:uppercase}
                    .metric strong{display:block;font-size:24px;margin-top:7px}
                    table{width:100%%;border-collapse:collapse;margin-top:16px;font-size:13px}
                    th{text-align:left;background:#e2e8f0;color:#334155}
                    th,td{padding:11px 12px;border-bottom:1px solid #e2e8f0}
                    .note{margin-top:22px;padding:14px;background:#f8fafc;border-left:3px solid #0e7490;color:#475569;font-size:12px}
                    footer{margin-top:28px;color:#94a3b8;font-size:11px}
                    @media(max-width:700px){main{padding:20px}.metrics{grid-template-columns:1fr}}
                    @media print{body{padding:0;background:#fff}main{max-width:none;border-radius:0;padding:12px}.note{break-inside:avoid}}
                  </style>
                </head>
                <body>
                  <main>
                    <h1>NetScanner Scan Report</h1>
                    <div class="muted">Report #%d · %s</div>
                    <section class="meta">
                      <div><strong>Operation</strong>%s</div>
                      <div><strong>Target</strong>%s</div>
                      <div><strong>Scanned at</strong>%s</div>
                    </section>
                    <section class="metrics">
                      <div class="metric"><span>%s</span><strong>%s</strong></div>
                      <div class="metric"><span>%s</span><strong>%s</strong></div>
                      <div class="metric"><span>%s</span><strong>%s</strong></div>
                    </section>
                    <h2>Detailed results</h2>
                    <table>
                      <thead><tr><th>%s</th><th>%s</th><th>%s</th><th>%s</th><th>Latency</th></tr></thead>
                      <tbody>%s</tbody>
                    </table>
                    <div class="note">%s</div>
                    <footer>Generated locally by NetScanner. This report contains results saved on this device.</footer>
                  </main>
                </body>
                </html>
                """.formatted(
                entry.id(), entry.id(), html(entry.typeLabel()),
                html(entry.typeLabel()), html(entry.target()), html(displayDate(entry.scannedAt())),
                html(metricOneTitle), html(metricOne), html(metricTwoTitle), html(metricTwo),
                html(metricThreeTitle), html(metricThree),
                html(firstHeader), html(secondHeader), html(thirdHeader), html(fourthHeader), rows, html(note)
        );
    }

    /** Writes the generated HTML document to the selected destination. */
    public void writeHtml(ScanReport report, Path destination) throws IOException {
        Files.writeString(destination, toHtml(report), StandardCharsets.UTF_8);
    }

    /** Writes the generated CSV document to the selected destination. */
    public void writeCsv(ScanReport report, Path destination) throws IOException {
        Files.writeString(destination, toCsv(report), StandardCharsets.UTF_8);
    }

    private static void csvRow(StringBuilder csv, String... values) {
        for (int index = 0; index < values.length; index++) {
            if (index > 0) {
                csv.append(',');
            }
            csv.append(csvCell(values[index]));
        }
        csv.append("\r\n");
    }

    private static String csvCell(String rawValue) {
        String value = rawValue == null ? "" : rawValue;
        String trimmed = value.stripLeading();
        if (!trimmed.isEmpty() && "=+-@".indexOf(trimmed.charAt(0)) >= 0) {
            value = "'" + value;
        }
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    private static String displayDate(String value) {
        return value == null ? "—" : value.replace("T", " ").replace("Z", "");
    }

    private static String formatDuration(JsonNode duration) {
        return duration.isNumber() ? String.format(Locale.ROOT, "%.1f ms", duration.asDouble()) : "—";
    }

    private static String formatLatency(JsonNode latency) {
        return latency.isNumber() ? String.format(Locale.ROOT, "%.2f ms", latency.asDouble()) : "—";
    }

    private static String formatPorts(JsonNode ports) {
        if (!ports.isArray() || ports.isEmpty()) {
            return "—";
        }
        List<String> values = new ArrayList<>();
        ports.forEach(port -> values.add(port.asText()));
        return String.join(", ", values);
    }

    private static String html(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }

    /** One row in the detailed report preview and exported document. */
    public record ReportRow(String item, String name, String state, String details, String latency) {
    }
}
