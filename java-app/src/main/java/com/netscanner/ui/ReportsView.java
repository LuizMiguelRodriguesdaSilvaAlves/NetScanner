package com.netscanner.ui;

import com.netscanner.model.ScanHistoryEntry;
import com.netscanner.model.ScanReport;
import com.netscanner.persistence.ScanHistoryRepository;
import com.netscanner.reporting.ReportExportService;
import com.netscanner.reporting.ReportExportService.ReportRow;

import com.fasterxml.jackson.databind.JsonNode;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.stage.FileChooser;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.stage.Window;

import java.io.IOException;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Locale;

/** Browse, inspect and export reports from scans already saved in local history. */
public final class ReportsView extends BorderPane {
    private static final int REPORT_LIST_LIMIT = 100;

    private final ScanHistoryRepository repository;
    private final ObservableList<ScanHistoryEntry> allEntries = FXCollections.observableArrayList();
    private final FilteredList<ScanHistoryEntry> filteredEntries =
            new FilteredList<>(allEntries, entry -> true);

    private final TableView<ScanHistoryEntry> historyTable = new TableView<>();
    private final TableView<ReportRow> detailsTable = new TableView<>();
    private final TextField searchField = new TextField();
    private final ComboBox<String> typeFilter = new ComboBox<>();
    private final Label detailTitle = new Label("Select a scan");
    private final Label detailSubtitle = new Label("Choose an entry to inspect its saved results.");
    private final HBox metricsRow = new HBox(10);
    private final Label statusMessage = new Label();
    private final Button exportHtmlButton = new Button("Export HTML");
    private final Button exportCsvButton = new Button("Export CSV");

    private final ReportExportService reportExporter = new ReportExportService();
    private ScanReport selectedReport;

    public ReportsView(ScanHistoryRepository repository) {
        this.repository = repository;
        setCenter(buildContent());
        refreshReports();
    }

    private Parent buildContent() {
        VBox content = new VBox(18);
        content.getStyleClass().add("dashboard-content");
        content.setPadding(new Insets(30, 34, 34, 34));

        HBox heading = new HBox(18);
        heading.setAlignment(Pos.CENTER_LEFT);
        VBox titleBlock = new VBox(5);
        Label title = new Label("Scan Reports");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Review, inspect and export results saved in your local scan history.");
        subtitle.getStyleClass().add("page-subtitle");
        titleBlock.getChildren().addAll(title, subtitle);
        Region headingSpacer = new Region();
        HBox.setHgrow(headingSpacer, Priority.ALWAYS);
        Button refreshButton = new Button("Refresh");
        refreshButton.getStyleClass().add("secondary-button");
        refreshButton.setOnAction(event -> refreshReports());
        heading.getChildren().addAll(titleBlock, headingSpacer, refreshButton);

        HBox toolbar = new HBox(10);
        toolbar.setAlignment(Pos.CENTER_LEFT);
        searchField.setPromptText("Search target or date...");
        searchField.getStyleClass().add("field-control");
        searchField.setPrefWidth(280);
        typeFilter.getItems().setAll("All scans", "Host Discovery", "TCP Port Scan");
        typeFilter.setValue("All scans");
        typeFilter.getStyleClass().add("field-control");
        typeFilter.setPrefWidth(180);
        searchField.textProperty().addListener((observable, previous, value) -> applyFilters());
        typeFilter.valueProperty().addListener((observable, previous, value) -> applyFilters());
        Label countLabel = new Label("Latest " + REPORT_LIST_LIMIT + " saved scans");
        countLabel.getStyleClass().add("muted-text");
        Region toolbarSpacer = new Region();
        HBox.setHgrow(toolbarSpacer, Priority.ALWAYS);
        toolbar.getChildren().addAll(searchField, typeFilter, toolbarSpacer, countLabel);

        VBox listPanel = new VBox(12);
        listPanel.getStyleClass().add("panel");
        listPanel.setMinWidth(320);
        HBox listHeading = new HBox(10);
        listHeading.setAlignment(Pos.CENTER_LEFT);
        Label listTitle = new Label("Saved scans");
        listTitle.getStyleClass().add("section-title");
        Region listSpacer = new Region();
        HBox.setHgrow(listSpacer, Priority.ALWAYS);
        Label localBadge = new Label("LOCAL SQLITE");
        localBadge.getStyleClass().add("subtle-badge");
        listHeading.getChildren().addAll(listTitle, listSpacer, localBadge);
        configureHistoryTable();
        VBox.setVgrow(historyTable, Priority.ALWAYS);
        listPanel.getChildren().addAll(listHeading, historyTable);

        VBox reportPanel = buildReportPanel();
        HBox.setHgrow(reportPanel, Priority.ALWAYS);
        HBox panels = new HBox(16, listPanel, reportPanel);
        VBox.setVgrow(panels, Priority.ALWAYS);

        statusMessage.getStyleClass().add("status-message");
        content.getChildren().addAll(heading, toolbar, panels, statusMessage);

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("dashboard-scroll");
        return scrollPane;
    }

    private VBox buildReportPanel() {
        VBox panel = new VBox(14);
        panel.getStyleClass().add("panel");
        panel.setMinWidth(400);

        HBox titleRow = new HBox(12);
        titleRow.setAlignment(Pos.CENTER_LEFT);
        VBox reportHeading = new VBox(5);
        detailTitle.getStyleClass().add("section-title");
        detailSubtitle.getStyleClass().add("muted-text");
        detailSubtitle.setWrapText(true);
        reportHeading.getChildren().addAll(detailTitle, detailSubtitle);
        Region titleSpacer = new Region();
        HBox.setHgrow(titleSpacer, Priority.ALWAYS);
        Label reportBadge = new Label("REPORT PREVIEW");
        reportBadge.getStyleClass().add("subtle-badge");
        titleRow.getChildren().addAll(reportHeading, titleSpacer, reportBadge);

        metricsRow.getStyleClass().add("report-metrics");
        configureDetailsTable();
        VBox.setVgrow(detailsTable, Priority.ALWAYS);

        HBox actions = new HBox(9);
        actions.setAlignment(Pos.CENTER_RIGHT);
        exportHtmlButton.getStyleClass().add("secondary-button");
        exportCsvButton.getStyleClass().add("primary-button");
        exportHtmlButton.setDisable(true);
        exportCsvButton.setDisable(true);
        exportHtmlButton.setOnAction(event -> exportHtml());
        exportCsvButton.setOnAction(event -> exportCsv());
        actions.getChildren().addAll(exportHtmlButton, exportCsvButton);

        panel.getChildren().addAll(titleRow, metricsRow, detailsTable, actions);
        showEmptyDetails();
        return panel;
    }

    // Table setup is kept separate from filtering and report rendering.
    private void configureHistoryTable() {
        TableColumn<ScanHistoryEntry, String> dateColumn = new TableColumn<>("DATE");
        dateColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                displayDate(cell.getValue().scannedAt())));
        dateColumn.setPrefWidth(125);

        TableColumn<ScanHistoryEntry, String> typeColumn = new TableColumn<>("OPERATION");
        typeColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().typeLabel()));
        typeColumn.setPrefWidth(115);

        TableColumn<ScanHistoryEntry, String> targetColumn = new TableColumn<>("TARGET");
        targetColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().target()));

        TableColumn<ScanHistoryEntry, String> summaryColumn = new TableColumn<>("SUMMARY");
        summaryColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().summaryLabel()));
        summaryColumn.setPrefWidth(125);

        historyTable.getColumns().setAll(dateColumn, typeColumn, targetColumn, summaryColumn);
        historyTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        historyTable.setItems(filteredEntries);
        historyTable.setPlaceholder(new Label("No saved scans match these filters."));
        historyTable.setPrefHeight(510);
        historyTable.getStyleClass().add("data-table");
        historyTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> loadSelectedReport(selected)
        );
    }

    private void configureDetailsTable() {
        TableColumn<ReportRow, String> itemColumn = new TableColumn<>("HOST / PORT");
        itemColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().item()));
        TableColumn<ReportRow, String> nameColumn = new TableColumn<>("HOSTNAME / SERVICE");
        nameColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().name()));
        TableColumn<ReportRow, String> stateColumn = new TableColumn<>("STATE");
        stateColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().state()));
        TableColumn<ReportRow, String> detailColumn = new TableColumn<>("DETAILS");
        detailColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().details()));
        TableColumn<ReportRow, String> latencyColumn = new TableColumn<>("LATENCY");
        latencyColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().latency()));
        detailsTable.getColumns().setAll(itemColumn, nameColumn, stateColumn, detailColumn, latencyColumn);
        detailsTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        detailsTable.setPlaceholder(new Label("Select a saved scan to view detailed results."));
        detailsTable.setPrefHeight(390);
        detailsTable.getStyleClass().add("data-table");
    }

    /** Reloads recent scan summaries and applies the current report filters. */
    public void refreshReports() {
        try {
            allEntries.setAll(repository.findRecent(REPORT_LIST_LIMIT));
            applyFilters();
            if (!filteredEntries.isEmpty()) {
                historyTable.getSelectionModel().selectFirst();
            } else {
                historyTable.getSelectionModel().clearSelection();
                showEmptyDetails();
            }
            showStatus("Loaded " + allEntries.size() + " saved scan(s).", true);
        } catch (SQLException exception) {
            allEntries.clear();
            showEmptyDetails();
            showStatus("Could not load reports: " + exception.getMessage(), false);
        }
    }

    /** Applies operation and target/date filters while keeping row selection consistent. */
    private void applyFilters() {
        String query = searchField.getText() == null
                ? "" : searchField.getText().trim().toLowerCase(Locale.ROOT);
        String selectedType = typeFilter.getValue();
        filteredEntries.setPredicate(entry -> {
            boolean matchesQuery = query.isEmpty()
                    || entry.target().toLowerCase(Locale.ROOT).contains(query)
                    || entry.scannedAt().toLowerCase(Locale.ROOT).contains(query);
            boolean matchesType = selectedType == null
                    || "All scans".equals(selectedType)
                    || ("Host Discovery".equals(selectedType) && entry.isHostDiscovery())
                    || ("TCP Port Scan".equals(selectedType) && !entry.isHostDiscovery());
            return matchesQuery && matchesType;
        });
        ScanHistoryEntry selected = historyTable.getSelectionModel().getSelectedItem();
        if (selected == null || !filteredEntries.contains(selected)) {
            if (!filteredEntries.isEmpty()) {
                historyTable.getSelectionModel().selectFirst();
            } else {
                historyTable.getSelectionModel().clearSelection();
                showEmptyDetails();
            }
        }
    }

    /** Loads the full persisted JSON payload only after the user selects a history entry. */
    private void loadSelectedReport(ScanHistoryEntry entry) {
        selectedReport = null;
        exportHtmlButton.setDisable(true);
        exportCsvButton.setDisable(true);
        if (entry == null) {
            showEmptyDetails();
            return;
        }
        try {
            selectedReport = repository.findReport(entry.id()).orElse(null);
            if (selectedReport == null) {
                showStatus("The selected scan is no longer available in local history.", false);
                showEmptyDetails();
                return;
            }
            renderReport(selectedReport);
            exportHtmlButton.setDisable(false);
            exportCsvButton.setDisable(false);
            showStatus("Report #" + entry.id() + " loaded.", true);
        } catch (SQLException exception) {
            showEmptyDetails();
            showStatus("Could not load report details: " + exception.getMessage(), false);
        }
    }

    /** Maps report metadata and exporter rows into the preview controls. */
    private void renderReport(ScanReport report) {
        ScanHistoryEntry entry = report.entry();
        JsonNode data = report.details();
        detailTitle.setText("Report #" + entry.id() + " · " + entry.typeLabel());
        detailSubtitle.setText(entry.target() + "  |  " + displayDate(entry.scannedAt()));

        metricsRow.getChildren().clear();
        if (entry.isHostDiscovery()) {
            metricsRow.getChildren().addAll(
                    metricCard("HOSTS SCANNED", Long.toString(entry.scannedCount())),
                    metricCard("ACTIVE HOSTS", Long.toString(entry.activeCount())),
                    metricCard("DURATION", formatDuration(data.path("duration_ms")))
            );
            detailsTable.getColumns().get(0).setText("HOST IP");
            detailsTable.getColumns().get(1).setText("HOSTNAME");
            detailsTable.getColumns().get(2).setText("STATUS");
            detailsTable.getColumns().get(3).setText("OPEN PORTS");
            detailsTable.getColumns().get(4).setText("LATENCY");
        } else {
            metricsRow.getChildren().addAll(
                    metricCard("PORTS SCANNED", Long.toString(entry.scannedCount())),
                    metricCard("OPEN PORTS", Long.toString(entry.openCount())),
                    metricCard("SERVICE HINTS", Long.toString(entry.serviceHintCount()))
            );
            detailsTable.getColumns().get(0).setText("TCP PORT");
            detailsTable.getColumns().get(1).setText("SERVICE HINT");
            detailsTable.getColumns().get(2).setText("STATE");
            detailsTable.getColumns().get(3).setText("METHOD");
            detailsTable.getColumns().get(4).setText("LATENCY");
        }
        detailsTable.setItems(FXCollections.observableArrayList(reportExporter.buildRows(report)));
    }

    private static VBox metricCard(String title, String value) {
        VBox card = new VBox(5);
        card.getStyleClass().add("report-metric-card");
        Label caption = new Label(title);
        caption.getStyleClass().add("metric-heading");
        Label amount = new Label(value);
        amount.getStyleClass().add("report-metric-value");
        card.getChildren().addAll(caption, amount);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private void exportHtml() {
        if (selectedReport == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export scan report as HTML");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("HTML report (*.html)", "*.html"));
        chooser.setInitialFileName(defaultFileName("html"));
        Path destination = chooseDestination(chooser, "html");
        if (destination == null) {
            return;
        }
        try {
            reportExporter.writeHtml(selectedReport, destination);
            showStatus("HTML report exported to " + destination, true);
        } catch (IOException exception) {
            showStatus("Could not export HTML report: " + exception.getMessage(), false);
            showError("HTML export failed", exception);
        }
    }

    private void exportCsv() {
        if (selectedReport == null) {
            return;
        }
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export scan details as CSV");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV file (*.csv)", "*.csv"));
        chooser.setInitialFileName(defaultFileName("csv"));
        Path destination = chooseDestination(chooser, "csv");
        if (destination == null) {
            return;
        }
        try {
            reportExporter.writeCsv(selectedReport, destination);
            showStatus("CSV report exported to " + destination, true);
        } catch (IOException exception) {
            showStatus("Could not export CSV report: " + exception.getMessage(), false);
            showError("CSV export failed", exception);
        }
    }

    private Path chooseDestination(FileChooser chooser, String extension) {
        Window window = getScene() == null ? null : getScene().getWindow();
        var file = chooser.showSaveDialog(window);
        if (file == null) {
            return null;
        }
        Path destination = file.toPath();
        String expectedSuffix = "." + extension.toLowerCase(Locale.ROOT);
        if (!destination.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(expectedSuffix)) {
            destination = destination.resolveSibling(destination.getFileName() + expectedSuffix);
        }
        return destination;
    }

    private String defaultFileName(String extension) {
        if (selectedReport == null) {
            return "netscanner-report." + extension;
        }
        return "netscanner-report-" + selectedReport.entry().id() + "-"
                + selectedReport.entry().target().replaceAll("[^A-Za-z0-9._-]", "_")
                + "." + extension;
    }

    private void showEmptyDetails() {
        selectedReport = null;
        detailTitle.setText("Select a scan");
        detailSubtitle.setText("Choose an entry to inspect its saved results.");
        metricsRow.getChildren().clear();
        detailsTable.getItems().clear();
        exportHtmlButton.setDisable(true);
        exportCsvButton.setDisable(true);
    }

    private void showStatus(String message, boolean success) {
        statusMessage.setText(message);
        statusMessage.getStyleClass().removeAll("status-success", "status-error");
        if (message != null && !message.isBlank()) {
            statusMessage.getStyleClass().add(success ? "status-success" : "status-error");
        }
    }

    private static void showError(String title, Exception exception) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(exception.getMessage() == null
                ? exception.getClass().getSimpleName() : exception.getMessage());
        alert.showAndWait();
    }

    private static String displayDate(String value) {
        return value == null ? "—" : value.replace("T", " ").replace("Z", "");
    }

    private static String formatDuration(JsonNode duration) {
        return duration.isNumber() ? String.format(Locale.ROOT, "%.1f ms", duration.asDouble()) : "—";
    }


}
