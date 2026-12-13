package com.netscanner.ui;

import com.netscanner.model.ScanComparison;
import com.netscanner.model.ScanHistoryEntry;
import com.netscanner.model.ScanReport;
import com.netscanner.persistence.ScanHistoryRepository;

import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Separator;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.util.StringConverter;

import java.sql.SQLException;
import java.util.List;

/** Workspace for comparing two saved scans of the same operation and target. */
public final class CompareScansView extends BorderPane {
    private static final int HISTORY_LIMIT = 100;

    private final ScanHistoryRepository repository;
    private final ObservableList<ScanHistoryEntry> allEntries = FXCollections.observableArrayList();
    private final ObservableList<ScanComparison.Change> changeRows = FXCollections.observableArrayList();

    private final ComboBox<ScanHistoryEntry> baselineBox = new ComboBox<>();
    private final ComboBox<ScanHistoryEntry> currentBox = new ComboBox<>();
    private final Button compareButton = new Button("Compare scans");
    private final Button refreshButton = new Button("Refresh history");
    private final Label comparisonTitle = new Label("No comparison selected");
    private final Label comparisonSubtitle = new Label("Choose two saved scans to inspect the differences.");
    private final HBox summaryRow = new HBox(10);
    private final TableView<ScanComparison.Change> changesTable = new TableView<>();
    private final Label statusMessage = new Label("Comparisons use saved results from local SQLite history.");

    private boolean updatingSelections;

    public CompareScansView(ScanHistoryRepository repository) {
        this.repository = repository;
        setCenter(buildContent());
        configureSelectors();
        refreshComparisons();
    }

    private Parent buildContent() {
        VBox content = new VBox(18);
        content.getStyleClass().add("dashboard-content");
        content.setPadding(new Insets(30, 34, 34, 34));

        HBox heading = new HBox(18);
        heading.setAlignment(Pos.CENTER_LEFT);
        VBox titleBlock = new VBox(5);
        Label title = new Label("Compare Scans");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label(
                "Compare saved Host Discovery or TCP Port Scan results for the same target.");
        subtitle.getStyleClass().add("page-subtitle");
        titleBlock.getChildren().addAll(title, subtitle);
        Region headingSpacer = new Region();
        HBox.setHgrow(headingSpacer, Priority.ALWAYS);
        refreshButton.getStyleClass().add("secondary-button");
        refreshButton.setOnAction(event -> refreshComparisons());
        heading.getChildren().addAll(titleBlock, headingSpacer, refreshButton);

        VBox selectionPanel = new VBox(14);
        selectionPanel.getStyleClass().add("panel");
        Label selectionTitle = new Label("Select saved scans");
        selectionTitle.getStyleClass().add("section-title");
        Label selectionHint = new Label(
                "Choose an earlier baseline and compare it with a newer scan from the same operation and exact target.");
        selectionHint.getStyleClass().add("muted-text");
        selectionHint.setWrapText(true);

        HBox selectors = new HBox(12);
        selectors.setAlignment(Pos.BOTTOM_LEFT);
        VBox baselineControl = labeledControl("BASELINE SCAN", baselineBox);
        VBox currentControl = labeledControl("COMPARE WITH", currentBox);
        HBox.setHgrow(baselineControl, Priority.ALWAYS);
        HBox.setHgrow(currentControl, Priority.ALWAYS);
        compareButton.getStyleClass().add("primary-button");
        compareButton.setMinWidth(155);
        compareButton.setPrefWidth(165);
        compareButton.setMaxWidth(165);
        compareButton.setDisable(true);
        compareButton.setOnAction(event -> runComparison());
        selectors.getChildren().addAll(baselineControl, currentControl, compareButton);
        Label scopeHint = new Label(
                "Only saved scans with matching operation and target are eligible. Latency changes are intentionally excluded.");
        scopeHint.getStyleClass().add("profile-hint");
        scopeHint.setWrapText(true);
        selectionPanel.getChildren().addAll(selectionTitle, selectionHint, selectors, scopeHint);

        VBox resultsPanel = new VBox(14);
        resultsPanel.getStyleClass().add("panel");
        HBox resultsHeading = new HBox(12);
        resultsHeading.setAlignment(Pos.CENTER_LEFT);
        VBox titleGroup = new VBox(5);
        comparisonTitle.getStyleClass().add("section-title");
        comparisonSubtitle.getStyleClass().add("muted-text");
        comparisonSubtitle.setWrapText(true);
        titleGroup.getChildren().addAll(comparisonTitle, comparisonSubtitle);
        Region resultsSpacer = new Region();
        HBox.setHgrow(resultsSpacer, Priority.ALWAYS);
        Label badge = new Label("COMPARISON");
        badge.getStyleClass().add("subtle-badge");
        resultsHeading.getChildren().addAll(titleGroup, resultsSpacer, badge);

        summaryRow.getStyleClass().add("comparison-summary");
        configureChangesTable();
        VBox.setVgrow(changesTable, Priority.ALWAYS);

        resultsPanel.getChildren().addAll(resultsHeading, summaryRow, new Separator(), changesTable);
        statusMessage.getStyleClass().add("status-message");

        content.getChildren().addAll(heading, selectionPanel, resultsPanel, statusMessage);
        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("dashboard-scroll");
        return scrollPane;
    }

    // Keep selector formatting and candidate filtering consistent for both comparison sides.
    private void configureSelectors() {
        StringConverter<ScanHistoryEntry> converter = new StringConverter<>() {
            @Override
            public String toString(ScanHistoryEntry entry) {
                return entry == null ? "" : describeEntry(entry);
            }

            @Override
            public ScanHistoryEntry fromString(String value) {
                return null;
            }
        };
        baselineBox.setConverter(converter);
        currentBox.setConverter(converter);
        baselineBox.setMaxWidth(Double.MAX_VALUE);
        currentBox.setMaxWidth(Double.MAX_VALUE);
        baselineBox.getStyleClass().addAll("field-control", "compare-scan-selector");
        currentBox.getStyleClass().addAll("field-control", "compare-scan-selector");
        baselineBox.setPromptText("Select an earlier scan");
        currentBox.setPromptText("Select a comparable scan");
        baselineBox.setCellFactory(list -> entryCell());
        currentBox.setCellFactory(list -> entryCell());
        baselineBox.setButtonCell(entryCell());
        currentBox.setButtonCell(entryCell());

        baselineBox.valueProperty().addListener((observable, previous, selected) -> {
            if (!updatingSelections) {
                updateCurrentCandidates(true);
                clearComparison();
            }
        });
        currentBox.valueProperty().addListener((observable, previous, selected) -> {
            if (!updatingSelections) {
                compareButton.setDisable(selected == null || baselineBox.getValue() == null);
                clearComparison();
            }
        });
    }

    private static ListCell<ScanHistoryEntry> entryCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(ScanHistoryEntry entry, boolean empty) {
                super.updateItem(entry, empty);
                setText(empty || entry == null ? null : describeEntry(entry));
                setTextFill(Color.WHITE);
            }
        };
    }

    private static String describeEntry(ScanHistoryEntry entry) {
        return "#" + entry.id() + " · " + entry.typeLabel()
                + " · " + entry.target() + " · " + displayDate(entry.scannedAt());
    }

    private VBox labeledControl(String captionText, ComboBox<ScanHistoryEntry> control) {
        VBox field = new VBox(6);
        Label caption = new Label(captionText);
        caption.getStyleClass().add("field-caption");
        field.getChildren().addAll(caption, control);
        return field;
    }

    private void configureChangesTable() {
        TableColumn<ScanComparison.Change, String> itemColumn = new TableColumn<>("HOST / PORT");
        itemColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().item()));
        itemColumn.setPrefWidth(130);

        TableColumn<ScanComparison.Change, String> changeColumn = new TableColumn<>("CHANGE");
        changeColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().type()));
        changeColumn.setPrefWidth(190);

        TableColumn<ScanComparison.Change, String> previousColumn = new TableColumn<>("BASELINE");
        previousColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().previous()));

        TableColumn<ScanComparison.Change, String> currentColumn = new TableColumn<>("COMPARISON");
        currentColumn.setCellValueFactory(cell -> new javafx.beans.property.ReadOnlyStringWrapper(
                cell.getValue().current()));

        changesTable.getColumns().setAll(itemColumn, changeColumn, previousColumn, currentColumn);
        changesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        changesTable.setItems(changeRows);
        changesTable.setPlaceholder(new Label("Run a comparison to view differences."));
        changesTable.setPrefHeight(420);
        changesTable.getStyleClass().add("data-table");
    }

    /** Reloads local history and restores only selections that remain compatible. */
    public void refreshComparisons() {
        try {
            Long previousBaselineId = baselineBox.getValue() == null ? null : baselineBox.getValue().id();
            Long previousCurrentId = currentBox.getValue() == null ? null : currentBox.getValue().id();
            allEntries.setAll(repository.findRecent(HISTORY_LIMIT));

            updatingSelections = true;
            baselineBox.setItems(FXCollections.observableArrayList(allEntries));
            ScanHistoryEntry baseline = findById(previousBaselineId);
            if (baseline == null && !allEntries.isEmpty()) {
                baseline = allEntries.get(allEntries.size() - 1);
            }
            baselineBox.setValue(baseline);
            updatingSelections = false;
            updateCurrentCandidates(false);

            ScanHistoryEntry current = findById(previousCurrentId);
            if (current != null && currentBox.getItems().contains(current)) {
                currentBox.setValue(current);
            } else if (!currentBox.getItems().isEmpty()) {
                currentBox.setValue(currentBox.getItems().get(0));
            }

            compareButton.setDisable(baselineBox.getValue() == null || currentBox.getValue() == null);
            clearComparison();
            showStatus("Loaded " + allEntries.size() + " saved scan(s) from local history.", true);
        } catch (SQLException exception) {
            allEntries.clear();
            baselineBox.getItems().clear();
            currentBox.getItems().clear();
            compareButton.setDisable(true);
            clearComparison();
            showStatus("Could not load scans for comparison: " + exception.getMessage(), false);
        }
    }

    private ScanHistoryEntry findById(Long id) {
        if (id == null) {
            return null;
        }
        return allEntries.stream().filter(entry -> entry.id() == id).findFirst().orElse(null);
    }

    /** Limits the comparison selector to newer scans of the same operation and exact target. */
    private void updateCurrentCandidates(boolean preserveSelection) {
        ScanHistoryEntry baseline = baselineBox.getValue();
        ScanHistoryEntry previousCurrent = currentBox.getValue();
        List<ScanHistoryEntry> candidates = baseline == null
                ? List.of()
                : allEntries.stream()
                    .filter(entry -> entry.id() > baseline.id())
                    .filter(entry -> entry.scanType().equals(baseline.scanType()))
                    .filter(entry -> entry.target().equals(baseline.target()))
                    .toList();

        updatingSelections = true;
        currentBox.setItems(FXCollections.observableArrayList(candidates));
        if (preserveSelection && previousCurrent != null && candidates.contains(previousCurrent)) {
            currentBox.setValue(previousCurrent);
        } else if (!candidates.isEmpty()) {
            currentBox.setValue(candidates.get(0));
        } else {
            currentBox.setValue(null);
        }
        updatingSelections = false;
        compareButton.setDisable(baseline == null || currentBox.getValue() == null);
        if (baseline != null && candidates.isEmpty()) {
            showStatus("No newer scan has the same operation and exact target as baseline #" + baseline.id() + ".", false);
        }
    }

    /** Loads the selected persisted details and delegates comparison to the domain model. */
    private void runComparison() {
        ScanHistoryEntry baselineEntry = baselineBox.getValue();
        ScanHistoryEntry currentEntry = currentBox.getValue();
        if (baselineEntry == null || currentEntry == null) {
            showStatus("Choose two eligible scans before comparing.", false);
            return;
        }
        try {
            ScanReport baseline = repository.findReport(baselineEntry.id()).orElse(null);
            ScanReport current = repository.findReport(currentEntry.id()).orElse(null);
            if (baseline == null || current == null) {
                showStatus("One of the selected scans is no longer available in local history. Refresh and try again.", false);
                return;
            }
            ScanComparison comparison = ScanComparison.compare(baseline, current);
            renderComparison(comparison);
            ScanComparison.Summary summary = comparison.summary();
            showStatus("Comparison completed: " + summary.added() + " new/opened, "
                    + summary.removed() + " no longer present/open, "
                    + summary.changed() + " other change(s), "
                    + summary.unchanged() + " unchanged.", true);
        } catch (SQLException exception) {
            showStatus("Could not load scan details: " + exception.getMessage(), false);
        } catch (IllegalArgumentException exception) {
            showStatus(exception.getMessage(), false);
        }
    }

    /** Renders aggregate counts and difference rows without changing comparison data. */
    private void renderComparison(ScanComparison comparison) {
        ScanHistoryEntry baseline = comparison.baseline().entry();
        ScanHistoryEntry current = comparison.current().entry();
        ScanComparison.Summary summary = comparison.summary();
        comparisonTitle.setText(baseline.typeLabel() + " · " + baseline.target());
        comparisonSubtitle.setText("Baseline #" + baseline.id() + " (" + displayDate(baseline.scannedAt())
                + ")  →  Comparison #" + current.id() + " (" + displayDate(current.scannedAt()) + ")");

        summaryRow.getChildren().setAll(
                metricCard("BASELINE ITEMS", Long.toString(summary.baselineItems())),
                metricCard("COMPARISON ITEMS", Long.toString(summary.currentItems())),
                metricCard("NEW / OPENED", Integer.toString(summary.added())),
                metricCard("NO LONGER PRESENT / OPEN", Integer.toString(summary.removed())),
                metricCard("OTHER CHANGES", Integer.toString(summary.changed())),
                metricCard("UNCHANGED", Integer.toString(summary.unchanged()))
        );
        changeRows.setAll(comparison.changes());
        if (comparison.changes().isEmpty()) {
            changesTable.setPlaceholder(new Label("No meaningful differences were detected between these scans."));
        } else {
            changesTable.setPlaceholder(new Label("No differences."));
        }
    }

    private static VBox metricCard(String captionText, String valueText) {
        VBox card = new VBox(5);
        card.getStyleClass().add("comparison-summary-card");
        Label caption = new Label(captionText);
        caption.getStyleClass().add("metric-heading");
        caption.setWrapText(true);
        caption.setMinHeight(24);
        Label value = new Label(valueText);
        value.getStyleClass().add("comparison-summary-value");
        card.getChildren().addAll(caption, value);
        HBox.setHgrow(card, Priority.ALWAYS);
        return card;
    }

    private void clearComparison() {
        comparisonTitle.setText("No comparison selected");
        comparisonSubtitle.setText("Choose two saved scans to inspect the differences.");
        summaryRow.getChildren().clear();
        changeRows.clear();
        changesTable.setPlaceholder(new Label("Run a comparison to view differences."));
    }

    private void showStatus(String message, boolean success) {
        statusMessage.setText(message);
        statusMessage.getStyleClass().removeAll("status-success", "status-error");
        statusMessage.getStyleClass().add(success ? "status-success" : "status-error");
    }

    private static String displayDate(String value) {
        return value == null ? "—" : value.replace("T", " ").replace("Z", "");
    }
}
