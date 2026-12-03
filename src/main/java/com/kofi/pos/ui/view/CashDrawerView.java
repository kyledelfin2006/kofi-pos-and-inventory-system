package com.kofi.pos.ui.view; // One class per screen.

import com.kofi.pos.model.CashSession;
import com.kofi.pos.service.PosService;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;

import static com.kofi.pos.ui.common.UiSupport.*;

/** End-of-day cash drawer: open with a float, then count and close. */
public final class CashDrawerView {
    private final PosService service;
    private final Stage stage;
    private final Consumer<String> notice;
    private final Runnable reload; // Redraws this screen after a change.

    public CashDrawerView(PosService service, Stage stage, Consumer<String> notice, Runnable reload) {
        this.service = service;
        this.stage = stage;
        this.notice = notice;
        this.reload = reload;
    }

    public Node build() {
        VBox root = page("Cash drawer", "Open the drawer before selling, then count it at the end of the shift.");
        root.getChildren().addAll(service.openCashSession().map(this::closePanel).orElseGet(this::openPanel), history());
        return root;
    }

    private VBox openPanel() {
        TextField amount = moneyInput();
        Label error = errorLabel();
        Button open = new Button("Open drawer");
        open.getStyleClass().add("primary-button");
        open.setDefaultButton(true);
        open.setOnAction(event -> {
            BigDecimal value = parsedMoney(amount.getText());
            if (value == null) { showFieldError(amount, error, "Enter the opening cash (0 if the drawer is empty)."); return; }
            try {
                service.openDrawer(value);
                notice.accept("Cash drawer opened");
                reload.run();
            } catch (IllegalArgumentException | IOException e) { error.setText(e.getMessage()); }
        });
        Label hint = new Label("Sales made while the drawer is closed are not counted in any shift.");
        hint.getStyleClass().add("muted-text");
        hint.setWrapText(true);
        VBox box = panel("Drawer is closed", hint, field("Opening cash *", amount), error, open);
        box.setMaxWidth(520);
        return box;
    }

    private VBox closePanel(CashSession session) {
        boolean owner = service.isOwner(); // Cashiers count blind: no sales, expected cash or live difference.
        BigDecimal sales = owner ? service.openSessionSales() : BigDecimal.ZERO;
        BigDecimal expected = session.openingFloat().add(sales).subtract(session.refunds());
        GridPane figures = new GridPane();
        figures.setHgap(24);
        figures.setVgap(8);
        figures.addRow(0, new Label("Opened"), new Label(session.openedAt().format(DATE_TIME) + " by " + session.openedBy()));
        figures.addRow(1, new Label("Opening cash"), new Label(peso(session.openingFloat())));
        if (owner) {
            figures.addRow(2, new Label("Cash sales"), new Label(peso(sales)));
            figures.addRow(3, new Label("Refunds for earlier sales"), new Label(peso(session.refunds())));
            figures.addRow(4, new Label("Expected in drawer"), new Label(peso(expected)));
        }

        TextField counted = moneyInput();
        Label difference = new Label("Difference: enter the counted cash");
        difference.setVisible(owner);
        difference.setManaged(owner);
        counted.textProperty().addListener((obs, old, value) -> {
            BigDecimal amount = parsedMoney(value);
            difference.setText(amount == null ? "Difference: enter the counted cash" : describe(amount.subtract(expected)));
        });
        Label error = errorLabel();
        Button close = new Button("Close drawer");
        close.getStyleClass().add("primary-button");
        close.setOnAction(event -> {
            BigDecimal amount = parsedMoney(counted.getText());
            if (amount == null) { showFieldError(counted, error, "Count the drawer and enter the amount."); return; }
            if (!com.kofi.pos.ui.common.Dialogs.confirm(stage, "Close the cash drawer?",
                    (owner ? describe(amount.subtract(expected)) : "Counted " + peso(amount)) + ". A closed shift cannot be edited.",
                    "Close drawer", false)) return;
            try {
                CashSession closed = service.closeDrawer(amount);
                notice.accept("Drawer closed · " + describe(closed.difference()));
                reload.run();
            } catch (IllegalArgumentException | IOException e) { error.setText(e.getMessage()); }
        });
        counted.setOnAction(event -> { close.fire(); event.consume(); });
        VBox box = panel("Drawer is open", figures, field("Counted cash *", counted), difference, error, close);
        box.setMaxWidth(520);
        return box;
    }

    private VBox history() {
        TableView<CashSession> table = new TableView<>();
        table.getColumns().addAll(List.of(
                column("Closed", s -> s.closedAt().format(DATE_TIME)),
                column("By", CashSession::closedBy),
                money("Opening", CashSession::openingFloat),
                money("Sales", CashSession::cashSales),
                money("Refunds", CashSession::refunds),
                money("Expected", CashSession::expectedCash),
                money("Counted", CashSession::countedCash),
                column("Result", s -> describe(s.difference()))));
        table.setItems(FXCollections.observableArrayList(
                service.cashSessions().stream().filter(s -> !s.isOpen()).toList()));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPlaceholder(new Label("Closed shifts will appear here."));
        table.setPrefHeight(300);
        return panel("Closed shifts", table);
    }

    private static TextField moneyInput() {
        TextField field = new TextField();
        field.setPromptText("0.00");
        field.setTextFormatter(moneyFormatter());
        return field;
    }

    private static String describe(BigDecimal difference) {
        if (difference.signum() == 0) return "Balanced";
        return (difference.signum() < 0 ? "Short " : "Over ") + peso(difference.abs());
    }

    private static TableColumn<CashSession, String> column(String title, Function<CashSession, String> value) {
        TableColumn<CashSession, String> column = new TableColumn<>(title);
        column.setCellValueFactory(c -> new ReadOnlyStringWrapper(value.apply(c.getValue())));
        column.setSortable(false);
        return column;
    }

    private static TableColumn<CashSession, String> money(String title, Function<CashSession, BigDecimal> value) {
        TableColumn<CashSession, String> column = column(title, s -> peso(value.apply(s)));
        numeric(column);
        return column;
    }
}
