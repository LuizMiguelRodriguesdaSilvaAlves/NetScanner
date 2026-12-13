package com.netscanner.ui;

import com.netscanner.model.ScanProfile;
import com.netscanner.persistence.ScanProfileRepository;

import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.event.ActionEvent;

import java.sql.SQLException;
import java.util.Optional;
import java.util.function.Consumer;

/** JavaFX screen for creating, managing and applying reusable scan profiles. */
public final class ScanProfilesView extends javafx.scene.layout.BorderPane {
    private final ScanProfileRepository repository;
    private final Consumer<ScanProfile> onUseProfile;
    private final TableView<ScanProfile> profilesTable = new TableView<>();
    private final Button useButton = new Button("Use profile");
    private final Button editButton = new Button("Edit");
    private final Button deleteButton = new Button("Delete");
    private final Label statusMessage = new Label();

    public ScanProfilesView(ScanProfileRepository repository, Consumer<ScanProfile> onUseProfile) {
        this.repository = repository;
        this.onUseProfile = onUseProfile;
        setCenter(buildContent());
        refreshProfiles();
    }

    private Parent buildContent() {
        VBox content = new VBox(20);
        content.getStyleClass().add("dashboard-content");
        content.setPadding(new Insets(30, 34, 34, 34));

        HBox heading = new HBox(18);
        heading.setAlignment(Pos.CENTER_LEFT);
        VBox titleBlock = new VBox(5);
        Label title = new Label("Scan Profiles");
        title.getStyleClass().add("page-title");
        Label subtitle = new Label("Save reusable configurations for your network scans.");
        subtitle.getStyleClass().add("page-subtitle");
        titleBlock.getChildren().addAll(title, subtitle);

        Region headingSpacer = new Region();
        HBox.setHgrow(headingSpacer, Priority.ALWAYS);
        Button createButton = new Button("Create profile");
        createButton.getStyleClass().add("primary-button");
        createButton.setOnAction(event -> openEditor(null));
        heading.getChildren().addAll(titleBlock, headingSpacer, createButton);

        VBox profilePanel = new VBox(14);
        profilePanel.getStyleClass().add("panel");
        HBox panelHeading = new HBox(12);
        panelHeading.setAlignment(Pos.CENTER_LEFT);
        Label panelTitle = new Label("Saved profiles");
        panelTitle.getStyleClass().add("section-title");
        Region panelSpacer = new Region();
        HBox.setHgrow(panelSpacer, Priority.ALWAYS);
        Label localStorage = new Label("LOCAL SQLITE");
        localStorage.getStyleClass().add("subtle-badge");
        panelHeading.getChildren().addAll(panelTitle, panelSpacer, localStorage);

        configureTable();

        HBox actions = new HBox(9);
        actions.setAlignment(Pos.CENTER_RIGHT);
        useButton.getStyleClass().add("primary-button");
        editButton.getStyleClass().add("secondary-button");
        deleteButton.getStyleClass().add("danger-button");
        useButton.setDisable(true);
        editButton.setDisable(true);
        deleteButton.setDisable(true);
        useButton.setOnAction(event -> useSelectedProfile());
        editButton.setOnAction(event -> {
            ScanProfile selected = profilesTable.getSelectionModel().getSelectedItem();
            if (selected != null) {
                openEditor(selected);
            }
        });
        deleteButton.setOnAction(event -> deleteSelectedProfile());
        actions.getChildren().addAll(useButton, editButton, deleteButton);

        statusMessage.getStyleClass().add("status-message");
        Label hint = new Label(
                "Using a profile only fills the matching dashboard form. You must start the scan yourself."
        );
        hint.getStyleClass().add("profile-hint");
        profilePanel.getChildren().addAll(panelHeading, profilesTable, actions, statusMessage, hint);
        content.getChildren().addAll(heading, profilePanel);

        ScrollPane scrollPane = new ScrollPane(content);
        scrollPane.setFitToWidth(true);
        scrollPane.getStyleClass().add("dashboard-scroll");
        return scrollPane;
    }

    private void configureTable() {
        TableColumn<ScanProfile, String> nameColumn = new TableColumn<>("PROFILE");
        nameColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().name()));
        TableColumn<ScanProfile, String> operationColumn = new TableColumn<>("OPERATION");
        operationColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().operationLabel()));
        TableColumn<ScanProfile, String> targetColumn = new TableColumn<>("TARGET");
        targetColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().target()));
        TableColumn<ScanProfile, String> settingsColumn = new TableColumn<>("CONFIGURATION");
        settingsColumn.setCellValueFactory(cell ->
                new javafx.beans.property.ReadOnlyStringWrapper(cell.getValue().settingsSummary()));

        profilesTable.getColumns().setAll(nameColumn, operationColumn, targetColumn, settingsColumn);
        profilesTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        profilesTable.setItems(FXCollections.observableArrayList());
        profilesTable.setPlaceholder(new Label("No profiles saved yet. Create one to reuse a scan configuration."));
        profilesTable.setPrefHeight(430);
        profilesTable.getStyleClass().add("data-table");
        profilesTable.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, selected) -> {
                    boolean hasSelection = selected != null;
                    useButton.setDisable(!hasSelection);
                    editButton.setDisable(!hasSelection);
                    deleteButton.setDisable(!hasSelection);
                }
        );
        profilesTable.setOnMouseClicked(event -> {
            if (event.getClickCount() == 2 && profilesTable.getSelectionModel().getSelectedItem() != null) {
                useSelectedProfile();
            }
        });
    }

    private void refreshProfiles() {
        try {
            profilesTable.setItems(FXCollections.observableArrayList(repository.findAll()));
        } catch (SQLException exception) {
            showStatus("Could not load scan profiles: " + exception.getMessage(), false);
        }
    }

    /** Builds the create/edit dialog; persistence validation remains in the repository. */
    private void openEditor(ScanProfile existing) {
        boolean editing = existing != null;
        Dialog<ProfileDraft> dialog = new Dialog<>();
        dialog.setTitle(editing ? "Edit scan profile" : "Create scan profile");
        dialog.setHeaderText(editing ? "Update the reusable scan configuration." : "Choose an operation and save its settings.");

        var stylesheet = getClass().getResource("/styles/dashboard.css");
        if (stylesheet != null) {
            dialog.getDialogPane().getStylesheets().add(stylesheet.toExternalForm());
        }
        dialog.getDialogPane().getStyleClass().add("profile-dialog");
        dialog.getDialogPane().setPrefWidth(460);

        TextField nameField = new TextField(editing ? existing.name() : "");
        nameField.setPromptText("e.g. Local workstation");
        ComboBox<String> operationField = new ComboBox<>(
                FXCollections.observableArrayList("Host Discovery", "TCP Port Scan")
        );
        operationField.setMaxWidth(Double.MAX_VALUE);
        operationField.setValue(editing && !existing.isHostDiscovery() ? "TCP Port Scan" : "Host Discovery");

        TextField targetField = new TextField(editing
                ? existing.target()
                : "127.0.0.1/32");
        targetField.setPromptText("127.0.0.1/32");
        TextField portsField = new TextField(editing && existing.ports() != null
                ? existing.ports()
                : "22,80,443,8080");
        portsField.setPromptText("22,80,443,8080");

        Spinner<Integer> timeoutField = new Spinner<>(100, 3000, editing ? existing.timeoutMs() : 500, 50);
        Spinner<Integer> workersField = new Spinner<>(1, 128, editing ? existing.maxWorkers() : 64, 1);
        timeoutField.setEditable(false);
        workersField.setEditable(false);

        VBox targetControl = labeledControl("IPV4 CIDR", targetField);
        VBox portsControl = labeledControl("TCP PORTS", portsField);
        HBox tuningControls = new HBox(12,
                grow(labeledControl("TIMEOUT (MS)", timeoutField)),
                grow(labeledControl("MAX WORKERS", workersField))
        );
        Label validationMessage = new Label();
        validationMessage.getStyleClass().add("form-error");

        Runnable updateOperationFields = () -> {
            boolean tcpScan = "TCP Port Scan".equals(operationField.getValue());
            String currentTarget = targetField.getText() == null ? "" : targetField.getText().trim();
            if (tcpScan && "127.0.0.1/32".equals(currentTarget)) {
                targetField.setText("127.0.0.1");
            } else if (!tcpScan && "127.0.0.1".equals(currentTarget)) {
                targetField.setText("127.0.0.1/32");
            }
            portsControl.setVisible(tcpScan);
            portsControl.setManaged(tcpScan);
            ((Label) targetControl.getChildren().get(0)).setText(tcpScan ? "TARGET IPV4" : "IPV4 CIDR");
            targetField.setPromptText(tcpScan ? "127.0.0.1" : "127.0.0.1/32");
        };
        operationField.valueProperty().addListener((observable, previous, selected) -> updateOperationFields.run());
        updateOperationFields.run();

        VBox form = new VBox(12,
                labeledControl("PROFILE NAME", nameField),
                labeledControl("OPERATION", operationField),
                targetControl,
                portsControl,
                tuningControls,
                validationMessage
        );
        // Keep the dialog action bar visible even when an operation adds more fields.
        // The form can scroll independently while Save profile and Cancel remain fixed.
        ScrollPane formScroll = new ScrollPane(form);
        formScroll.setFitToWidth(true);
        formScroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        formScroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        formScroll.setPrefViewportHeight(320);
        formScroll.setMaxHeight(320);
        formScroll.getStyleClass().add("dashboard-scroll");
        dialog.getDialogPane().setContent(formScroll);

        ButtonType saveButtonType = new ButtonType("Save profile", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(saveButtonType, ButtonType.CANCEL);
        Node saveButton = dialog.getDialogPane().lookupButton(saveButtonType);
        saveButton.addEventFilter(ActionEvent.ACTION, event -> {
            String name = nameField.getText() == null ? "" : nameField.getText().trim();
            String target = targetField.getText() == null ? "" : targetField.getText().trim();
            String operation = operationField.getValue();
            String ports = portsField.getText() == null ? "" : portsField.getText().trim();
            String validationError = null;
            if (name.isEmpty() || name.length() > 64) {
                validationError = "Profile name must contain between 1 and 64 characters.";
            } else if (target.isEmpty()) {
                validationError = "Enter a target before saving the profile.";
            } else if ("TCP Port Scan".equals(operation) && ports.isEmpty()) {
                validationError = "Enter at least one TCP port or range.";
            }
            if (validationError != null) {
                validationMessage.setText(validationError);
                event.consume();
            }
        });

        dialog.setResultConverter(button -> {
            if (button != saveButtonType) {
                return null;
            }
            String scanType = "Host Discovery".equals(operationField.getValue())
                    ? "HOST_DISCOVERY" : "TCP_PORT_SCAN";
            return new ProfileDraft(
                    nameField.getText(),
                    scanType,
                    targetField.getText(),
                    portsField.getText(),
                    timeoutField.getValue(),
                    workersField.getValue()
            );
        });

        Optional<ProfileDraft> result = dialog.showAndWait();
        result.ifPresent(draft -> saveDraft(existing, draft));
    }

    /** Persists a dialog draft and refreshes the saved-profile table. */
    private void saveDraft(ScanProfile existing, ProfileDraft draft) {
        try {
            if (existing == null) {
                repository.createProfile(
                        draft.name(), draft.scanType(), draft.target(), draft.ports(),
                        draft.timeoutMs(), draft.maxWorkers()
                );
            } else {
                repository.updateProfile(
                        existing.id(), draft.name(), draft.scanType(), draft.target(), draft.ports(),
                        draft.timeoutMs(), draft.maxWorkers()
                );
            }
            refreshProfiles();
            showStatus(existing == null ? "Profile created successfully." : "Profile updated successfully.", true);
        } catch (SQLException | IllegalArgumentException exception) {
            showStatus("Could not save profile: " + exception.getMessage(), false);
        }
    }

    private void useSelectedProfile() {
        ScanProfile selected = profilesTable.getSelectionModel().getSelectedItem();
        if (selected != null) {
            onUseProfile.accept(selected);
        }
    }

    /** Confirms deletion before removing only the selected saved profile. */
    private void deleteSelectedProfile() {
        ScanProfile selected = profilesTable.getSelectionModel().getSelectedItem();
        if (selected == null) {
            return;
        }
        Alert confirmation = new Alert(Alert.AlertType.CONFIRMATION);
        confirmation.setTitle("Delete scan profile");
        confirmation.setHeaderText("Delete \"" + selected.name() + "\"?");
        confirmation.setContentText("This removes the saved profile. Existing scan history is not affected.");
        Optional<ButtonType> answer = confirmation.showAndWait();
        if (answer.isEmpty() || answer.get() != ButtonType.OK) {
            return;
        }
        try {
            repository.deleteProfile(selected.id());
            refreshProfiles();
            showStatus("Profile deleted.", true);
        } catch (SQLException | IllegalArgumentException exception) {
            showStatus("Could not delete profile: " + exception.getMessage(), false);
        }
    }

    private void showStatus(String message, boolean success) {
        statusMessage.setText(message);
        statusMessage.getStyleClass().removeAll("status-success", "status-error");
        if (!message.isBlank()) {
            statusMessage.getStyleClass().add(success ? "status-success" : "status-error");
        }
    }

    private static VBox labeledControl(String title, Node control) {
        VBox container = new VBox(6);
        Label caption = new Label(title);
        caption.getStyleClass().add("field-caption");
        control.getStyleClass().add("field-control");
        container.getChildren().addAll(caption, control);
        VBox.setVgrow(control, Priority.NEVER);
        return container;
    }

    private static VBox grow(VBox box) {
        HBox.setHgrow(box, Priority.ALWAYS);
        return box;
    }

    private record ProfileDraft(
            String name,
            String scanType,
            String target,
            String ports,
            int timeoutMs,
            int maxWorkers
    ) {
    }
}
