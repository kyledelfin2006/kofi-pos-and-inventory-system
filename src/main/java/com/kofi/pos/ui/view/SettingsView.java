package com.kofi.pos.ui.view; // One class per screen.

import com.kofi.pos.model.Role;              // Account type.
import com.kofi.pos.model.Settings;          // Store settings record.
import com.kofi.pos.model.User;              // Account record.
import com.kofi.pos.service.PosService;      // Business operations.
import javafx.geometry.Insets;                // Padding.
import javafx.scene.Node;                     // Base visual type.
import javafx.collections.FXCollections;
import javafx.scene.control.Button;           // Button.
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.PasswordField;
import javafx.stage.FileChooser;
import javafx.scene.control.Label;            // Text.
import javafx.scene.control.TextArea;         // Multi-line input.
import javafx.scene.control.TextField;        // Single-line input.
import javafx.scene.input.KeyCode;            // Keyboard keys.
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;              // Vertical layout.
import javafx.stage.Stage;                    // Parent window for the confirmation dialog.
import java.io.File;
import java.io.IOException;                   // Storage failure.
import java.time.LocalDate;
import java.util.function.Consumer;           // One-argument callback.
import static com.kofi.pos.ui.common.UiSupport.*; // Shared UI helpers.

/** Builds the store settings editor and the "reset data to default" control. */
public final class SettingsView {
    private final PosService service;          // Business operations.
    private final Stage stage;                 // Owner of the confirmation dialog.
    private final Consumer<String> notice;     // Shows a message in the top bar.
    private final Consumer<String> navigate;   // Opens another module by name.
    private final Runnable settingsSaved;      // Refreshes title/sidebar after data changes.

    private final Runnable signOut;            // Returns to the sign-in screen.

    public SettingsView(PosService service, Stage stage, Consumer<String> notice,
                        Consumer<String> navigate, Runnable settingsSaved, Runnable signOut) {
        this.signOut = signOut;
        this.service = service;
        this.stage = stage;
        this.notice = notice;
        this.navigate = navigate;
        this.settingsSaved = settingsSaved;
    }

    /** Creates the screen's visual tree. */
    public Node build() {
        if (!service.isOwner()) { // Cashiers only manage their own password.
            VBox root = page("Settings", "Change the password you sign in with.");
            root.getChildren().add(passwordPanel());
            return root;
        }
        VBox root = page("Store settings", "Store details, accounts and backups.");
        root.getChildren().addAll(settingsForm(), passwordPanel(), accountsPanel(), backupPanel(), resetPanel());
        return root;
    }

    private VBox passwordPanel() {
        PasswordField current = passwordInput();
        PasswordField next = passwordInput();
        PasswordField repeat = passwordInput();
        Label error = errorLabel();
        Button change = new Button("Change password");
        change.getStyleClass().add("secondary-button");
        change.setOnAction(event -> {
            if (!next.getText().equals(repeat.getText())) { error.setText("The new passwords do not match."); return; }
            try {
                service.changeOwnPassword(current.getText(), next.getText());
                current.clear(); next.clear(); repeat.clear(); error.setText("");
                notice.accept("Password changed");
            } catch (IllegalArgumentException | IOException e) { error.setText(e.getMessage()); }
        });
        for (PasswordField input : new PasswordField[]{current, next, repeat}) {
            input.setOnAction(event -> { change.fire(); event.consume(); }); // Enter must not save store settings.
        }
        VBox box = panel("My password", field("Current password *", current), field("New password (6 or more) *", next),
                field("Repeat new password *", repeat), error, change);
        box.setMaxWidth(680);
        return box;
    }

    private VBox accountsPanel() {
        ComboBox<String> accounts = new ComboBox<>();
        for (User user : service.users()) accounts.getItems().add(user.username() + "  ·  " + user.role());
        accounts.setPromptText("Choose an account");
        PasswordField replacement = passwordInput();
        Label manageError = errorLabel();
        Button reset = new Button("Set password");
        reset.getStyleClass().add("secondary-button");
        reset.setOnAction(event -> {
            String name = selectedName(accounts);
            if (name == null) { manageError.setText("Choose an account."); return; }
            try {
                service.resetPassword(name, replacement.getText());
                notice.accept("Password set for " + name);
                navigate.accept("Settings");
            } catch (IllegalArgumentException | IOException e) { manageError.setText(e.getMessage()); }
        });
        Button remove = new Button("Remove account");
        remove.getStyleClass().add("danger-button");
        remove.setOnAction(event -> {
            String name = selectedName(accounts);
            if (name == null) { manageError.setText("Choose an account."); return; }
            if (!com.kofi.pos.ui.common.Dialogs.confirm(stage, "Remove " + name + "?",
                    "They will no longer be able to sign in. Their past sales are kept.", "Remove account", true)) return;
            try {
                service.removeUser(name);
                notice.accept("Account removed");
                navigate.accept("Settings");
            } catch (IllegalArgumentException | IOException e) { manageError.setText(e.getMessage()); }
        });

        TextField username = new TextField();
        username.setTextFormatter(limitFormatter(30));
        PasswordField password = passwordInput();
        ComboBox<Role> role = new ComboBox<>(FXCollections.observableArrayList(Role.values()));
        role.getSelectionModel().select(Role.CASHIER);
        Label addError = errorLabel();
        Button add = new Button("Add account");
        add.getStyleClass().add("primary-button");
        add.setOnAction(event -> {
            try {
                service.addUser(username.getText(), password.getText(), role.getValue());
                notice.accept("Account added");
                navigate.accept("Settings");
            } catch (IllegalArgumentException | IOException e) { addError.setText(e.getMessage()); }
        });
        replacement.setOnAction(event -> { reset.fire(); event.consume(); });
        username.setOnAction(event -> { add.fire(); event.consume(); });
        password.setOnAction(event -> { add.fire(); event.consume(); });
        VBox box = panel("Accounts", field("Account", accounts), field("Replacement password", replacement),
                manageError, new HBox(10, reset, remove), field("New username *", username),
                field("New account password *", password), field("Role *", role), addError, add);
        box.setMaxWidth(680);
        return box;
    }

    private static String selectedName(ComboBox<String> accounts) {
        int index = accounts.getSelectionModel().getSelectedIndex();
        return index < 0 ? null : accounts.getValue().substring(0, accounts.getValue().lastIndexOf("  ·  "));
    }

    private static PasswordField passwordInput() {
        PasswordField field = new PasswordField();
        field.setTextFormatter(limitFormatter(128));
        return field;
    }

    private VBox backupPanel() {
        Label description = new Label("Save a copy of all records to a file, for example on a USB drive. "
                + "Restoring replaces the current records and signs you out; the replaced data is first copied to "
                + "data/kofi-pos-before-restore.db. Backups include account password hashes, so keep them safe.");
        description.setWrapText(true);
        description.getStyleClass().add("muted-text");
        Label error = errorLabel();
        Button backup = new Button("Back up now");
        backup.getStyleClass().add("primary-button");
        backup.setOnAction(event -> {
            FileChooser chooser = databaseChooser("Save backup");
            chooser.setInitialFileName("kofi-backup-" + LocalDate.now() + ".db");
            File file = chooser.showSaveDialog(stage);
            if (file == null) return;
            try {
                service.backup(file.toPath());
                error.setText("");
                notice.accept("Backup saved");
            } catch (IllegalArgumentException | IOException e) { error.setText("Could not back up: " + e.getMessage()); }
        });
        Button restore = new Button("Restore from backup");
        restore.getStyleClass().add("danger-button");
        restore.setOnAction(event -> {
            File file = databaseChooser("Choose a backup").showOpenDialog(stage);
            if (file == null) return;
            if (!com.kofi.pos.ui.common.Dialogs.confirm(stage, "Restore this backup?",
                    "Current records will be replaced by " + file.getName() + " and you will be signed out.", "Restore backup", true)) return;
            try {
                service.restore(file.toPath());
                signOut.run();
            } catch (IllegalArgumentException | IOException e) { error.setText("Could not restore: " + e.getMessage()); }
        });
        VBox box = panel("Backup and restore", description, error, new HBox(10, backup, restore));
        box.setMaxWidth(680);
        return box;
    }

    private static FileChooser databaseChooser(String title) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("Kofi backup (*.db)", "*.db"));
        return chooser;
    }

    /** The store-name / address / footer editor. */
    private VBox settingsForm() {
        Settings existing = service.settings(); // Current values to prefill.
        TextField name = new TextField(existing.storeName());
        name.setTextFormatter(limitFormatter(80));          // Max 80 characters.
        TextField address = new TextField(existing.storeAddress());
        address.setTextFormatter(limitFormatter(150));
        TextArea footer = new TextArea(existing.receiptFooter());
        footer.setWrapText(true);
        footer.setPrefRowCount(5);
        footer.setTextFormatter(limitFormatter(200));
        Label count = counter(footer, 200);                 // "n / 200" counter.
        CheckBox vat = new CheckBox("VAT-registered: remove 12% VAT before the Senior/PWD discount");
        vat.setWrapText(true);
        vat.setSelected(existing.vatRegistered());
        Label error = errorLabel();
        Button save = new Button("Save settings");
        save.getStyleClass().add("primary-button");
        save.setDefaultButton(true);                        // Enter key presses it.
        VBox form = new VBox(12, field("Store name *", name), field("Store address", address),
                field("Receipt footer", footer), count, vat, error, save);
        form.getStyleClass().add("surface-panel");
        form.setPadding(new Insets(22));
        form.setMaxWidth(680);
        Runnable validate = () -> {                         // Re-checks the form after each edit.
            boolean valid = !name.getText().trim().isEmpty();
            showFieldError(name, error, valid ? "" : "Store name is required.");
            save.setDisable(!valid);                        // Cannot save without a store name.
        };
        name.textProperty().addListener((obs, old, value) -> validate.run());
        name.focusedProperty().addListener((obs, was, focused) -> { if (!focused) name.setText(name.getText().trim()); });
        address.focusedProperty().addListener((obs, was, focused) -> { if (!focused) address.setText(address.getText().trim()); });
        footer.focusedProperty().addListener((obs, was, focused) -> { if (!focused) footer.setText(footer.getText().trim()); });
        save.setOnAction(event -> {
            try {
                service.updateSettings(new Settings(name.getText(), address.getText(), footer.getText(), vat.isSelected())); // Validate + save.
                notice.accept("Store settings saved");
                settingsSaved.run();                         // Refresh title and sidebar.
            } catch (IllegalArgumentException | IOException e) { error.setText(e.getMessage()); } // Show the problem.
        });
        form.setOnKeyPressed(event -> { if (event.getCode() == KeyCode.ESCAPE) navigate.accept("Settings"); }); // Esc = reload screen.
        validate.run();
        return form;
    }

    /** The danger-zone card with the reset button. */
    private VBox resetPanel() {
        Label description = new Label("Restore the original sample data (products, users, store settings) "
                + "from the default database seed. All sales, receipts, stock movements, cash shifts, accounts and edits are erased.");
        description.setWrapText(true);
        description.getStyleClass().add("muted-text");
        Label error = errorLabel();
        Button reset = new Button("Reset data to default");
        reset.getStyleClass().add("danger-button");
        reset.setOnAction(event -> {
            if (!com.kofi.pos.ui.common.Dialogs.confirm(stage, "Reset all data to default?",
                    "This permanently erases the current data and restores the default data. Continue?", "Reset data", true)) return; // User backed out.
            try {
                service.resetToDefaults();                  // Restore defaults and reload memory.
                notice.accept("Data reset to default");
                if (service.currentUser() == null) { signOut.run(); return; } // This account no longer exists.
                settingsSaved.run();                        // Refresh sidebar, title and this screen.
            } catch (IOException e) { error.setText("Could not reset data: " + e.getMessage()); }
        });
        VBox panel = panel("Reset data", description, error, reset);
        panel.setMaxWidth(680);
        return panel;
    }
}
