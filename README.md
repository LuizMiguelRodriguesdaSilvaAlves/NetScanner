# NetScanner

**Network Reconnaissance & Analysis Tool**

[![License: Apache 2.0](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)

## Resumo (PT-BR)

O **NetScanner** é uma ferramenta educacional de reconhecimento e análise de redes, desenvolvida em Java e Python. Ela permite descobrir hosts IPv4 em redes privadas autorizadas, realizar varreduras TCP em portas selecionadas, manter um histórico local e comparar resultados de execuções anteriores.

A aplicação inclui Dashboard, Scan History, Scan Profiles, Reports e Compare Scans. Os resultados são armazenados localmente em SQLite. As sugestões de serviço são associações convencionais baseadas no número da porta e não confirmam qual aplicação está em execução.

**Status:** todas as funcionalidades planejadas para a série 0.x foram implementadas na v0.8.0. O projeto está em revisão técnica e estabilização antes da v1.0.0. A primeira release estável ainda não foi publicada.

## English

NetScanner is an educational network reconnaissance and analysis tool built with Java and Python. It provides bounded IPv4 host discovery, TCP connect port scanning, local scan history, reusable scan profiles, report exports, and comparisons between saved scans.

The application is designed for private networks and systems that the operator owns or is explicitly authorized to assess.

## Features

- **JavaFX Dashboard:** launch supported operations, view recent scans, and monitor summary metrics.
- **Host Discovery:** identify responsive hosts within bounded private IPv4 CIDR ranges and loopback.
- **TCP Port Scan:** perform TCP connect checks against one private IPv4 address and a user-selected set of ports.
- **Service Hints:** show conventional service associations for known open TCP ports; these hints are not protocol detection.
- **Scan History:** persist successful scan summaries and complete JSON results in local SQLite storage.
- **Scan Profiles:** create, edit, delete, and reuse local scan configurations without automatically starting a scan.
- **Reports:** inspect saved results and export self-contained HTML reports or CSV files.
- **Compare Scans:** compare chronological scans with the same operation and exact target, identifying added, removed, changed, and unchanged results.
- **Java/Python protocol:** communicate through a versioned JSON-over-stdin/stdout contract (protocol version 1.0).

## Architecture

The Java application is organized by responsibility: application entry points, configuration, engine communication, domain models, persistence, reporting, and JavaFX presentation. The Python package separates its process entry point, protocol routing, host discovery, TCP scanning, and service hints.

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) for the component map, runtime data flow, and architectural review. The request/response contract is documented in [docs/PROTOCOL.md](docs/PROTOCOL.md).

## Technology stack

| Component | Technology |
|---|---|
| Desktop application | Java 17 and JavaFX 21 |
| Java build | Maven |
| Java/Python JSON handling | Jackson |
| Local persistence | SQLite |
| Network engine | Python 3.11+ standard library |
| Java tests | JUnit 5 |
| Python tests | Pytest |

The Java desktop application and the Python engine package are versioned independently. Their version values are maintained in \`java-app/pom.xml\` and \`python-engine/pyproject.toml\`, respectively.

## Prerequisites

- JDK 17 or later.
- Maven 3.9 or later.
- Python 3.11 or later.
- Pytest for local Python test execution.

## Install and test

### Python engine — Linux/macOS

\`\`\`bash
cd python-engine
python3 -m pip install -e ".[dev]"
PYTHONPATH=src python3 -m pytest
\`\`\`

### Python engine — Windows PowerShell

\`\`\`powershell
cd python-engine
py -m pip install -e ".[dev]"
$env:PYTHONPATH = "src"
py -m pytest
\`\`\`

### Java application and integration tests

Run these commands from the repository's \`java-app\` directory.

Linux/macOS:

\`\`\`bash
NETSCANNER_PYTHON=python3 NETSCANNER_PYTHON_ENGINE=../python-engine mvn clean verify
\`\`\`

Windows PowerShell:

\`\`\`powershell
$env:NETSCANNER_PYTHON = "py"
$env:NETSCANNER_PYTHON_ENGINE = "../python-engine"
mvn clean verify
\`\`\`

### Launch the JavaFX dashboard

From \`java-app\`:

Linux/macOS:

\`\`\`bash
NETSCANNER_PYTHON=python3 NETSCANNER_PYTHON_ENGINE=../python-engine mvn javafx:run
\`\`\`

Windows PowerShell:

\`\`\`powershell
$env:NETSCANNER_PYTHON = "py"
$env:NETSCANNER_PYTHON_ENGINE = "../python-engine"
mvn javafx:run
\`\`\`

The application stores its database outside the repository:
- Windows: \`%LOCALAPPDATA%/NetScanner/netscanner.db\`
- Linux: \`$XDG_DATA_HOME/netscanner/netscanner.db\`, or \`~/.local/share/netscanner/netscanner.db\` when \`XDG_DATA_HOME\` is not set.
- macOS: \`$XDG_DATA_HOME/netscanner/netscanner.db\`, or \`~/.local/share/netscanner/netscanner.db\` when \`XDG_DATA_HOME\` is not set.

Scan history and scan profiles use separate SQLite tables in the same database. Reports and Compare Scans reuse the complete JSON results already stored in scan history; they do not require a separate database or a Python protocol change.

## Command-line operations

The Java CLI remains available alongside the JavaFX dashboard. Run CLI commands from \`java-app\`.

### Engine connectivity check

\`\`\`bash
mvn exec:java
\`\`\`

With no arguments, the CLI sends \`system.ping\` and confirms Java/Python communication.

### Host Discovery

Use a private IPv4 CIDR range that you own or are authorized to assess.

Linux/macOS:

\`\`\`bash
NETSCANNER_PYTHON=python3 mvn exec:java -Dexec.args="--discover 192.168.1.0/24"
\`\`\`

Windows PowerShell:

\`\`\`powershell
mvn exec:java "-Dexec.args=--discover 192.168.1.0/24"
\`\`\`

Host Discovery probes TCP ports 22, 53, 80, 443, 445, and 3389. It is not a full port scan.

### TCP Port Scan

A port scan accepts one private IPv4 address or loopback address, not a CIDR range. Specify the ports or inclusive ranges explicitly.

Linux/macOS:

\`\`\`bash
NETSCANNER_PYTHON=python3 mvn exec:java -Dexec.args="--scan 192.168.1.10 --ports 22,80,443,8000-8100"
\`\`\`

Windows PowerShell:

\`\`\`powershell
mvn exec:java "-Dexec.args=--scan 192.168.1.10 --ports 22,80,443,8000-8100"
\`\`\`

Optional settings:

\`\`\`text
--timeout-ms 500
--max-workers 64
\`\`\`

Complete PowerShell example:

\`\`\`powershell
mvn exec:java "-Dexec.args=--scan 192.168.1.10 --ports 1-1024 --timeout-ms 500 --max-workers 64"
\`\`\`

The port specification accepts comma-separated values and inclusive ranges. Duplicate ports are removed automatically. Each scan is limited to 1,024 unique ports in the range 1–65,535.

Each result includes the target, number of scanned ports, counts by state, the open-port list, duration, and scan timestamp. Individual result items include the state and latency. An open port may also include a conventional service hint when a mapping is available.

Example result item:

\`\`\`json
{
  "port": 22,
  "state": "open",
  "latency_ms": 2.1,
  "service_hint": "SSH",
  "service_hint_method": "well_known_tcp_port"
}
\`\`\`

## Engine parameters

### \`network.host_discovery\`

| Field | Default | Constraints | Description |
|---|---:|---:|---|
| \`cidr\` | — | Required | IPv4 network in CIDR notation. |
| \`timeout_ms\` | 500 | 100–3,000 | Timeout for each TCP connection, in milliseconds. |
| \`max_workers\` | 64 | 1–128 | Maximum number of hosts processed concurrently. |

### \`network.port_scan\`

| Field | Default | Constraints | Description |
|---|---:|---:|---|
| \`target\` | — | Required | One private RFC 1918 or loopback IPv4 address. |
| \`ports\` | — | Required | Comma-separated ports/ranges, up to 1,024 unique ports. |
| \`timeout_ms\` | 500 | 100–3,000 | Timeout for each TCP connection, in milliseconds. |
| \`max_workers\` | 64 | 1–128 | Maximum number of concurrent connections. |

### Java environment variables

| Variable | Default | Description |
|---|---|---|
| \`NETSCANNER_PYTHON\` | \`python\` | Python executable launched by Java. |
| \`NETSCANNER_PYTHON_ENGINE\` | Automatic discovery | Path to the Python engine directory. |
| \`NETSCANNER_TIMEOUT_SECONDS\` | 30 | Global Python process timeout (1–300 seconds). Increase it for larger scans or slow connections. |

## Security and limitations

- Use NetScanner only on networks you own or are explicitly authorized to assess.
- Host Discovery and TCP Port Scan accept only private RFC 1918 IPv4 ranges (\`10.0.0.0/8\`, \`172.16.0.0/12\`, and \`192.168.0.0/16\`) and loopback (\`127.0.0.0/8\`). Public IPv4 addresses and IPv6 are rejected.
- Host Discovery is limited to 1,024 usable host addresses per execution.
- TCP Port Scan accepts one destination address and up to 1,024 unique TCP ports per execution.
- The scanner uses TCP connect. It does not send application payloads and does not perform UDP scanning.
- \`service_hint\` is a conventional mapping based on the TCP port number. It is not protocol fingerprinting, banner grabbing, or version detection.
- \`open\` means the TCP connection was established; \`closed\` means the destination explicitly refused it; \`filtered\` represents a timeout or another inconclusive error without an explicit refusal. A \`filtered\` result does not prove that a firewall is present.
- Network conditions, rate limits, and service behavior may affect results. A missing response does not prove that a host or service is powered off.
- In Host Discovery, \`open_ports\` lists only the discovery probe set (22, 53, 80, 443, 445, and 3389).
- Discovered hostnames depend on the system's configured reverse DNS resolution and may be null.
- Java starts the Python engine with separate process arguments. Standard output is reserved for JSON; diagnostics use standard error.

## Project status

All planned v0.x features are implemented. Version 0.8.0 contains the final planned feature before the first stable release. The repository is in pre-release review and hardening; no v1.0.0 tag or GitHub Release has been published.

- [x] Java/Python project structure and JSON protocol 1.0.
- [x] \`system.ping\` integration and structured error handling.
- [x] Bounded IPv4 Host Discovery for private networks and loopback.
- [x] Bounded TCP connect port scanning for one private IPv4 host.
- [x] Conventional service hints for known TCP ports.
- [x] JavaFX Dashboard and recent scan history.
- [x] Local SQLite scan history.
- [x] Scan Profiles with local CRUD operations.
- [x] Reports with detailed previews and HTML/CSV exports.
- [x] Compare Scans for matching operations and targets.
- [x] Java and Python automated test suites and GitHub Actions CI.

## License

NetScanner is licensed under the **Apache License 2.0**. See [LICENSE](LICENSE) for the full license text.

Copyright 2026 Luiz Miguel Rodrigues da Silva Alves.

The license permits use, modification, and redistribution, including commercial use, subject to its terms. Applicable copyright, attribution, and license notices must be preserved. Modified distributions must clearly identify changed files as required by the Apache License 2.0.
