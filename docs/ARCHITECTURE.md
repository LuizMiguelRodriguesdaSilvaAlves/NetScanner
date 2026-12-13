# NetScanner Architecture

## Architectural assessment

The repository is organized as a small layered desktop application rather than a single mixed-purpose codebase. The Java application owns the user interface, process integration, domain models, local persistence, and report formatting. The Python package owns network operations and the JSON protocol boundary.

The pre-release review found no circular dependency between the main layers and no evidence of a single file controlling every subsystem. The main maintainability issue was package cohesion: scan models and SQLite repositories were previously stored under the JavaFX \`ui\` package, and report file generation lived inside the Reports screen. This review moves those responsibilities into dedicated packages.

The JavaFX views remain sizeable because they compose controls and coordinate their respective workflows, but domain comparison, persistence, process communication, and report export are now separate collaborators.

## Java component map

\`\`\`text
com.netscanner
├── app
│   └── NetScannerApplication       CLI entry point
├── config
│   └── EngineConfiguration        Environment-based engine settings
├── engine
│   ├── PythonEngineClient         Python process and JSON transport
│   ├── EngineCommunicationException
│   └── EngineTimeoutException
├── model
│   ├── EngineRequest / EngineResponse / EngineError
│   ├── ScanHistoryEntry
│   ├── ScanProfile
│   ├── ScanReport
│   ├── ScanComparison
│   └── DashboardMetrics
├── persistence
│   ├── AppDataDirectory
│   ├── ScanHistoryRepository
│   └── ScanProfileRepository
├── reporting
│   └── ReportExportService        HTML/CSV formatting and file output
└── ui
    ├── DashboardApplication       JavaFX lifecycle and composition root
    ├── DashboardView              Main dashboard and workspace navigation
    ├── ScanProfilesView
    ├── ReportsView
    └── CompareScansView
\`\`\`

## Python component map

\`\`\`text
python-engine/src/netscanner
├── __main__.py              Module entry point
├── cli.py                   One-request stdin/stdout process wrapper
├── protocol.py              Envelope validation and action routing
├── host_discovery.py        Bounded IPv4 host discovery
├── port_scanner.py          Bounded TCP connect port scanning
└── service_detection.py     Conventional TCP service hints
\`\`\`

## Dependency direction

The Java dependency direction is intentionally one-way:

- \`ui\` depends on models and delegates storage, engine communication, and report generation to dedicated components.
- \`persistence\` maps SQLite records to immutable model objects. It does not depend on JavaFX controls.
- \`reporting\` converts saved model data into HTML/CSV. It does not open JavaFX dialogs.
- \`engine\` owns subprocess lifecycle, stdin/stdout transport, timeout handling, and response validation.
- \`config\` resolves environment variables and the Python source directory.
- \`model\` contains data contracts and comparison rules without JavaFX dependencies.

The Python engine is a separate process and does not import Java code or know about the desktop UI.

## Runtime data flow

### Running a scan

1. A JavaFX view validates the fields needed to create an operation request.
2. A JavaFX \`Task\` runs the request on the background executor, keeping network I/O off the UI thread.
3. \`PythonEngineClient\` serializes an \`EngineRequest\`, starts \`python -m netscanner\`, writes one JSON document to stdin, and drains stdout/stderr concurrently.
4. The Python CLI reads one bounded request. \`protocol.py\` validates the envelope and routes the action to the appropriate network module.
5. The network module validates target scope and options, performs bounded TCP operations, and returns structured data.
6. Python writes one JSON response to stdout. Java validates the protocol version and request ID before accepting the response.
7. Successful scan details are persisted in SQLite. The JavaFX task completion handler updates the interface on the JavaFX application thread.

### Reviewing and comparing saved scans

1. \`ScanHistoryRepository\` returns compact history entries for lists and selectors.
2. When a user selects a report or comparison, the repository loads the full \`details_json\` payload for the relevant scan IDs.
3. \`ScanComparison\` performs a deterministic, UI-independent comparison of compatible scans.
4. \`ReportExportService\` formats report rows and serializes HTML or CSV independently from JavaFX controls.

## Persistence

The application uses one local SQLite database per user:

- \`scan_history\` stores operation metadata, aggregate counters, timestamps, and the complete JSON result in \`details_json\`.
- \`scan_profiles\` stores reusable operation settings in a separate table.

Repositories use prepared statements, short-lived JDBC connections, and a bounded SQLite busy timeout. Reports and Compare Scans reuse stored JSON. They do not duplicate scan data or require a schema migration.

## Key design decisions

- **Explicit process boundary:** Java and Python communicate through a small versioned JSON contract instead of sharing runtime state.
- **One request per Python process:** this keeps process lifecycle and failure recovery simple for the current workload. A persistent worker process can be considered later if startup overhead becomes material.
- **Bounded network work:** host count, port count, timeout, and worker limits are validated before concurrent probes start.
- **Immutable result models:** history summaries, profiles, reports, and comparison results are represented as Java records.
- **Pure comparison rules:** \`ScanComparison\` does not depend on JavaFX and can be tested directly.
- **Constructor-based composition:** the JavaFX application creates and passes shared services and repositories explicitly; a dependency-injection framework is not needed at this scale.

## Review notes and future opportunities

The current structure is appropriate for the project's scope and avoids cross-layer entanglement. The following are reasonable future improvements, not blockers for the v1.0.0 release:

- Add JavaFX UI tests for navigation, dialogs, and selector behavior.
- Consider a shared SQLite connection/configuration helper if persistence behavior expands.
- Consider a persistent Python worker only if measured process-start overhead justifies the added lifecycle complexity.
- Add static analysis and formatting checks to CI when the preferred Java and Python toolchains are selected.
- Split a JavaFX view further only when a subcomponent gains independent state or behavior; avoid introducing abstractions that merely wrap a few layout statements.

## Test layout

- \`java-app/src/test/java/com/netscanner/engine\`: request serialization and Java/Python integration.
- \`java-app/src/test/java/com/netscanner/model\`: pure scan comparison behavior.
- \`java-app/src/test/java/com/netscanner/persistence\`: SQLite history and profile repositories.
- \`java-app/src/test/java/com/netscanner/reporting\`: HTML/CSV formatting and escaping.
- \`python-engine/tests\`: protocol, discovery, port scanning, and service hint behavior.

GitHub Actions runs the Python engine tests and Java Maven verification for pull requests and pushes to \`main\`.
