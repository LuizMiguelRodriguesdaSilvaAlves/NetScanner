# Changelog

All notable NetScanner changes are documented in this file.

## [1.0.0] - Unreleased

The first stable release of NetScanner. This release consolidates the complete feature set developed during the 0.x development cycle and the pre-release architecture review.

### Features

- JavaFX desktop dashboard for launching network operations and reviewing local scan activity.
- Bounded IPv4 Host Discovery for private RFC 1918 networks and loopback.
- Bounded TCP connect port scanning for one private IPv4 address.
- Conventional service hints for known open TCP ports.
- Local SQLite scan history with saved result details.
- Reusable Scan Profiles with create, edit, delete, and apply workflows.
- Reports workspace with saved-result previews and HTML/CSV exports.
- Compare Scans workspace for identifying added, removed, changed, and unchanged results.
- Versioned Java/Python JSON protocol (protocol version 1.0).

### Architecture and documentation

- Separate Java packages for application entry points, configuration, engine communication, domain models, persistence, reporting, and JavaFX presentation.
- Extracted HTML/CSV report formatting and file output into `ReportExportService`.
- Added architecture and protocol documentation.
- Rewrote the README in English while retaining a Portuguese (PT-BR) summary at the top.
- Added English Javadocs and Python docstrings for important classes and helpers.
- Organized tests by the application layer they cover.

### Security and limitations

- Network operations are restricted to private RFC 1918 IPv4 ranges and loopback.
- Host Discovery and TCP Port Scan enforce explicit address/host-count, port-count, timeout, and concurrency limits.
- The engine uses TCP connect checks only; it does not perform UDP scanning, application payload probing, banner grabbing, or service-version fingerprinting.
- Service hints are conventional port associations and do not confirm the application running on a port.

### Validation

- GitHub Actions: Python engine tests passed.
- GitHub Actions: Java application tests passed, including Python process integration tests.
- Manual Windows regression testing was confirmed by the project owner after pulling the pre-release review branch.

### Versioning

- Java desktop application: `1.0.0`.
- Python engine package: `0.5.0`, versioned independently.
- JSON protocol: `1.0`.

> This entry remains marked **Unreleased** until the `v1.0.0` Git tag and GitHub Release are published.
