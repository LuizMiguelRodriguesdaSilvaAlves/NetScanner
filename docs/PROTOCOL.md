# Java/Python Protocol

NetScanner uses JSON over standard input and standard output (stdin/stdout). Each Python process handles one request, writes one response, and exits.

## Request envelope

\`\`\`json
{
  "protocol_version": "1.0",
  "request_id": "uuid-generated-by-java",
  "action": "system.ping",
  "payload": {}
}
\`\`\`

## Supported actions

### \`system.ping\`

Checks that the Python process starts successfully. The response includes the engine version, Python version, and supported capability list.

### \`network.host_discovery\`

Performs bounded TCP-based discovery within a private IPv4 CIDR range or loopback network.

Request:

\`\`\`json
{
  "protocol_version": "1.0",
  "request_id": "discovery-001",
  "action": "network.host_discovery",
  "payload": {
    "cidr": "192.168.1.0/24",
    "timeout_ms": 500,
    "max_workers": 64
  }
}
\`\`\`

- \`cidr\` is required.
- \`timeout_ms\` is optional (default: 500 ms; range: 100–3,000 ms).
- \`max_workers\` is optional (default: 64; range: 1–128).

Example response:

\`\`\`json
{
  "protocol_version": "1.0",
  "request_id": "discovery-001",
  "success": true,
  "data": {
    "target": "192.168.1.0/24",
    "scanned_hosts": 254,
    "active_hosts": 1,
    "duration_ms": 812.4,
    "scanned_at": "2026-11-09T12:00:00+00:00",
    "method": "tcp_connect",
    "hosts": [
      {
        "ip": "192.168.1.10",
        "hostname": "workstation.local",
        "open_ports": [445],
        "latency_ms": 4.21,
        "discovery_method": "tcp_connect"
      }
    ]
  },
  "error": null
}
\`\`\`

\`hostname\` may be null when reverse DNS does not return a name. \`open_ports\` lists only the ports used for discovery: 22, 53, 80, 443, 445, and 3389. It is not a complete port scan.

### \`network.port_scan\`

Performs a TCP connect scan against one private RFC 1918 IPv4 address or loopback address. CIDR ranges, public addresses, and IPv6 targets are not accepted.

Request:

\`\`\`json
{
  "protocol_version": "1.0",
  "request_id": "port-scan-001",
  "action": "network.port_scan",
  "payload": {
    "target": "192.168.1.10",
    "ports": "22,80,443,8000-8100",
    "timeout_ms": 500,
    "max_workers": 64
  }
}
\`\`\`

- \`target\` and \`ports\` are required.
- \`ports\` is a string containing comma-separated values and/or inclusive ranges. Each port must be between 1 and 65,535. Duplicate values are removed, and the final set may contain at most 1,024 unique ports.
- \`timeout_ms\` is optional (default: 500; range: 100–3,000).
- \`max_workers\` is optional (default: 64; range: 1–128).

Example response:

\`\`\`json
{
  "protocol_version": "1.0",
  "request_id": "port-scan-001",
  "success": true,
  "data": {
    "target": "192.168.1.10",
    "total_ports": 4,
    "scanned_ports": 4,
    "open_count": 2,
    "closed_count": 1,
    "filtered_count": 1,
    "open_ports": [22, 443],
    "duration_ms": 15.4,
    "scanned_at": "2026-11-10T11:00:00+00:00",
    "method": "tcp_connect",
    "timeout_ms": 500,
    "max_workers": 4,
    "results": [
      {
        "port": 22,
        "state": "open",
        "latency_ms": 2.1,
        "service_hint": "SSH",
        "service_hint_method": "well_known_tcp_port"
      },
      {
        "port": 80,
        "state": "closed",
        "latency_ms": 1.4,
        "service_hint": null,
        "service_hint_method": null
      },
      {
        "port": 443,
        "state": "open",
        "latency_ms": 3.2,
        "service_hint": "HTTPS",
        "service_hint_method": "well_known_tcp_port"
      },
      {
        "port": 8080,
        "state": "filtered",
        "latency_ms": 500.5,
        "service_hint": null,
        "service_hint_method": null
      }
    ]
  },
  "error": null
}
\`\`\`

Each item in \`results\` contains \`port\`, \`state\`, and \`latency_ms\`, plus:

- \`service_hint\`: conventional name associated with a known TCP port when the connection is open; otherwise null.
- \`service_hint_method\`: \`well_known_tcp_port\` when a port-based association is available; otherwise null.

A service hint is only a suggestion based on the port number. It does not confirm the protocol in use, identify a version, collect banners, or send application probes. Unmapped ports keep \`service_hint: null\`. These fields are additive: the protocol remains at version 1.0, and consumers that ignore the new fields remain compatible.

Port states:

- \`open\`: the TCP connection was established.
- \`closed\`: the destination explicitly refused the connection.
- \`filtered\`: a timeout or another error occurred without an explicit refusal. The result is inconclusive and does not prove that a firewall is present.

The implementation does not send application data, perform UDP probes, or fingerprint service protocols or versions.

## Host discovery errors

Error responses use the same envelope with \`success: false\`, \`data: null\`, and an \`error\` object.

| Code | Meaning |
|---|---|
| \`INVALID_TARGET\` | CIDR is missing, invalid, or contains no usable addresses. |
| \`TARGET_OUT_OF_SCOPE\` | Network is outside the permitted private/loopback ranges. |
| \`NETWORK_TOO_LARGE\` | More than 1,024 usable host addresses were requested. |
| \`INVALID_DISCOVERY_OPTIONS\` | An option is unknown or outside its supported limits. |

## TCP port scan errors

| Code | Meaning |
|---|---|
| \`INVALID_TARGET\` | Address is missing, invalid, IPv6, or not a single IPv4 address. |
| \`TARGET_OUT_OF_SCOPE\` | Address is outside the permitted private/loopback ranges or is a disallowed special IPv4 address. |
| \`INVALID_PORT_SPEC\` | Port list or range is invalid. |
| \`TOO_MANY_PORTS\` | More than 1,024 unique ports were requested. |
| \`INVALID_PORT_SCAN_OPTIONS\` | An option is unknown or timeout/concurrency is outside supported limits. |

## General rules

- Java sends exactly one JSON document through stdin.
- Python writes exactly one JSON response to stdout.
- Diagnostic messages use stderr; stdout is reserved for the protocol.
- \`request_id\` is returned unchanged.
- Protocol version remains 1.0; new result properties are optional and additive.
- Maximum request size is 1 MiB.
- Java applies a global process timeout through \`NETSCANNER_TIMEOUT_SECONDS\` (default: 30; range: 1–300 seconds). This is independent of each TCP connection timeout.
- Host Discovery accepts only RFC 1918 private IPv4 networks and loopback, with at most 1,024 usable addresses.
- TCP Port Scan accepts one private RFC 1918 IPv4 or loopback address and at most 1,024 TCP ports per request.
- Discovery and scan results depend on network responses. A missing response must not be interpreted as proof that a host or service is powered off.
