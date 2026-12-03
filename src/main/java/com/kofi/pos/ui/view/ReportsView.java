package com.kofi.pos.ui.view; // One class per screen.

import com.kofi.pos.model.DailySummary;
import com.kofi.pos.model.ProductPerformance;
import java.math.BigDecimal;
import java.util.function.Function;
import javafx.scene.control.ComboBox;
import com.kofi.pos.model.Sale;                      // Row type.
import com.kofi.pos.service.PosService;              // Business operations.
import javafx.beans.property.ReadOnlyStringWrapper;   // Text cell value.
import javafx.collections.FXCollections;              // Observable lists.
import javafx.geometry.Pos;                           // Alignment constants.
import javafx.scene.Node;                             // Base visual type.
import javafx.scene.control.Button;                   // Button.
import javafx.scene.control.Label;                    // Text.
import javafx.scene.control.TableColumn;              // Column.
import javafx.scene.control.TableView;                // Table.
import javafx.scene.control.TextField;                // Input.
import javafx.scene.input.KeyCode;                    // Keys.
import javafx.scene.layout.GridPane;                  // Grid layout.
import javafx.scene.layout.HBox;                      // Horizontal layout.
import javafx.scene.layout.VBox;                      // Vertical layout.
import java.time.LocalDate;                           // Dates.
import java.time.format.DateTimeParseException;       // Bad date text.
import java.util.ArrayList;                           // Lists.
import java.util.List;                                // List.of.
import static com.kofi.pos.ui.common.UiSupport.*;    // Shared helpers.

/** Builds date-filtered sales totals and current stock valuation. */
public final class ReportsView {
    private final PosService service; // Business operations.

    public ReportsView(PosService service) {
        this.service = service;
    }

    private static TableColumn<ProductPerformance, String> performanceColumn(String title,
            Function<ProductPerformance, String> value, boolean number) {
        TableColumn<ProductPerformance, String> column = new TableColumn<>(title);
        column.setCellValueFactory(c -> new ReadOnlyStringWrapper(value.apply(c.getValue())));
        column.setSortable(false); // The hand-written sorts decide the order.
        if (number) com.kofi.pos.ui.common.UiSupport.numeric(column);
        return column;
    }

    /** Owner's end-of-day figures for one date, with sales per cashier. */
    private Node dailySummary() {
        TextField day = new TextField(LocalDate.now().toString());
        day.setPromptText("YYYY-MM-DD");
        day.setTextFormatter(dateFormatter());
        Label error = errorLabel();
        GridPane figures = new GridPane();
        figures.setHgap(14);
        figures.setVgap(10);
        List<String> names = List.of("Completed receipts", "Gross sales", "Senior/PWD and other discounts",
                "VAT exempt", "Net sales", "Voided receipts");
        List<TextField> values = new ArrayList<>();
        for (int i = 0; i < names.size(); i++) {
            values.add(readOnlyField());
            figures.addRow(i, new Label(names.get(i)), values.get(i));
        }
        TableView<DailySummary.CashierTotal> cashiers = new TableView<>();
        TableColumn<DailySummary.CashierTotal, String> name = new TableColumn<>("Cashier");
        name.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().cashier()));
        TableColumn<DailySummary.CashierTotal, String> receipts = new TableColumn<>("Receipts");
        receipts.setCellValueFactory(c -> new ReadOnlyStringWrapper(Integer.toString(c.getValue().receipts())));
        TableColumn<DailySummary.CashierTotal, String> net = new TableColumn<>("Net sales");
        net.setCellValueFactory(c -> new ReadOnlyStringWrapper(peso(c.getValue().netSales())));
        com.kofi.pos.ui.common.UiSupport.numeric(receipts);
        com.kofi.pos.ui.common.UiSupport.numeric(net);
        cashiers.getColumns().addAll(List.of(name, receipts, net));
        cashiers.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        cashiers.setPrefHeight(160);
        cashiers.setPlaceholder(new Label("No completed sales on this date."));

        Runnable show = () -> { // Refreshes as soon as a full, valid date is typed.
            DailySummary summary = null;
            try {
                LocalDate date = LocalDate.parse(day.getText());
                if (date.isAfter(LocalDate.now())) showFieldError(day, error, "Future dates are not allowed.");
                else summary = service.dailySummary(date);
            } catch (DateTimeParseException e) { showFieldError(day, error, "Use YYYY-MM-DD."); }
            if (summary == null) { // Never leave another day's figures beside a bad date.
                values.forEach(TextField::clear);
                cashiers.getItems().clear();
                return;
            }
            showFieldError(day, error, "");
            List<String> text = List.of(Integer.toString(summary.receipts()), peso(summary.grossSales()),
                    peso(summary.discounts()), peso(summary.vatExempt()), peso(summary.netSales()),
                    summary.voidedReceipts() + " · " + peso(summary.voidedTotal()));
            for (int i = 0; i < text.size(); i++) values.get(i).setText(text.get(i));
            cashiers.setItems(FXCollections.observableArrayList(summary.cashiers()));
        };
        day.textProperty().addListener((obs, old, value) -> show.run());
        show.run();
        return panel("Daily sales summary", field("Date", day), error, figures, cashiers);
    }

    /** Creates the screen's visual tree. */
    public Node build() {
        VBox root = page("Reports", "Review completed sales and stock valuation for a date range.");
        String today = LocalDate.now().toString(); // yyyy-MM-dd, default for both filters.
        TextField from = new TextField(today);
        from.setPromptText("YYYY-MM-DD");
        from.setTextFormatter(dateFormatter());    // Auto-inserts dashes.
        trimOnBlur(from);
        TextField to = new TextField(today);
        to.setPromptText("YYYY-MM-DD");
        to.setTextFormatter(dateFormatter());
        trimOnBlur(to);
        Label error = errorLabel();
        TextField salesAmount = readOnlyField();   // Result fields (read-only).
        TextField count = readOnlyField();
        TextField stockValue = readOnlyField();
        Button apply = new Button("Run report");
        apply.getStyleClass().add("primary-button");
        HBox filters = new HBox(12, field("Date from *", from), field("Date to *", to), apply);
        filters.setAlignment(Pos.BOTTOM_LEFT);
        Label salesTitle = new Label("Sales in range");
        salesTitle.getStyleClass().add("section-heading");
        GridPane totals = new GridPane();          // Label/value rows.
        totals.setHgap(14);
        totals.setVgap(10);
        totals.addRow(0, new Label("Net completed sales"), salesAmount);
        totals.addRow(1, new Label("Completed receipts"), count);
        totals.addRow(2, new Label("Current inventory at cost"), stockValue);

        TextField profit = readOnlyField();
        totals.addRow(3, new Label("Gross profit"), profit);
        Label uncosted = new Label();
        uncosted.setWrapText(true);
        uncosted.getStyleClass().add("muted-small");

        ComboBox<String> order = new ComboBox<>(FXCollections.observableArrayList("Best sellers · insertion sort", "Most profitable · selection sort"));
        order.getSelectionModel().selectFirst();
        TableView<ProductPerformance> products = new TableView<>();
        products.getColumns().addAll(List.of(
                performanceColumn("Product", p -> p.productName(), false),
                performanceColumn("Units sold", p -> Integer.toString(p.quantity()), true),
                performanceColumn("Net sales", p -> peso(p.netSales()), true),
                performanceColumn("Cost", p -> p.uncostedQuantity() == p.quantity() ? "Unknown" : peso(p.cost()), true),
                performanceColumn("Gross profit", p -> p.uncostedQuantity() == p.quantity() ? "Unknown" : peso(p.profit()), true)));
        products.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        products.setPrefHeight(360);
        products.setPlaceholder(new Label("No products sold in this date range."));

        TableView<Sale> table = new TableView<>();
        TableColumn<Sale, String> receipt = new TableColumn<>("Receipt no.");
        receipt.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().receiptNo()));
        TableColumn<Sale, String> date = new TableColumn<>("Sale date / time");
        date.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().soldAt().format(DATE_TIME)));
        TableColumn<Sale, String> total = new TableColumn<>("Total");
        total.setCellValueFactory(c -> new ReadOnlyStringWrapper(peso(c.getValue().total())));
        com.kofi.pos.ui.common.UiSupport.numeric(total);
        table.getColumns().addAll(List.of(receipt, date, total));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setPrefHeight(440);
        table.setPlaceholder(new Label("No completed receipts in this date range.\nTry a wider range or clear the dates."));

        Runnable run = () -> { // Runs the report with the dates currently typed.
            try {
                LocalDate first = LocalDate.parse(from.getText()); // Throws DateTimeParseException if malformed.
                LocalDate last = LocalDate.parse(to.getText());
                if (first.isAfter(LocalDate.now()) || last.isAfter(LocalDate.now())) throw new IllegalArgumentException("Future dates are not allowed.");
                if (first.isAfter(last)) throw new IllegalArgumentException("Date from must be on or before date to.");
                ArrayList<Sale> filtered = new ArrayList<>();
                for (Sale sale : service.sortSalesByDate()) if (sale.status().equals("COMPLETED") // Newest first (insertion sort).
                        && !sale.soldAt().toLocalDate().isBefore(first) && !sale.soldAt().toLocalDate().isAfter(last)) filtered.add(sale);
                table.setItems(FXCollections.observableArrayList(filtered)); // Show matching receipts.
                salesAmount.setText(peso(service.salesTotal(first, last)));
                count.setText(Integer.toString(service.salesCount(first, last)));
                stockValue.setText(peso(service.inventoryCostValue()));      // Recursive total.
                List<ProductPerformance> performance = order.getSelectionModel().getSelectedIndex() == 0
                        ? service.bestSellers(first, last) : service.mostProfitable(first, last);
                products.setItems(FXCollections.observableArrayList(performance));
                BigDecimal totalProfit = BigDecimal.ZERO;
                int unknown = 0;
                for (ProductPerformance item : performance) {
                    totalProfit = totalProfit.add(item.profit());
                    unknown += item.uncostedQuantity();
                }
                profit.setText(peso(totalProfit));
                uncosted.setText(unknown == 0 ? "" : unknown + " unit(s) sold before costs were recorded are left out of gross profit.");
                error.setText("");
                setInvalid(from, false);
                setInvalid(to, false);
                apply.setDisable(false);
            } catch (DateTimeParseException e) { error.setText("Use YYYY-MM-DD for both dates."); }
            catch (IllegalArgumentException e) { error.setText(e.getMessage()); }
        };
        apply.setOnAction(event -> run.run());
        apply.setDefaultButton(true);
        order.valueProperty().addListener((obs, old, value) -> run.run());

        Runnable validateDates = () -> { // Live validation while typing; disables the button when invalid.
            try {
                LocalDate first = LocalDate.parse(from.getText());
                LocalDate last = LocalDate.parse(to.getText());
                if (first.isAfter(LocalDate.now()) || last.isAfter(LocalDate.now())) throw new IllegalArgumentException("Future dates are not allowed.");
                if (first.isAfter(last)) throw new IllegalArgumentException("Date from must be on or before date to.");
                error.setText("");
                setInvalid(from, false);
                setInvalid(to, false);
                apply.setDisable(false);
            } catch (DateTimeParseException e) {
                showFieldError(from, error, "Use YYYY-MM-DD for both dates.");
                setInvalid(to, true);
                apply.setDisable(true);
            } catch (IllegalArgumentException e) {
                showFieldError(from, error, e.getMessage());
                setInvalid(to, true);
                apply.setDisable(true);
            }
        };
        from.textProperty().addListener((obs, old, value) -> validateDates.run());
        to.textProperty().addListener((obs, old, value) -> validateDates.run());
        from.focusedProperty().addListener((obs, was, focused) -> { if (!focused) from.setText(from.getText().trim()); });
        to.focusedProperty().addListener((obs, was, focused) -> { if (!focused) to.setText(to.getText().trim()); });
        root.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ESCAPE) { // Esc resets both dates to today and re-runs.
                from.setText(today);
                to.setText(today);
                run.run();
            }
        });
        VBox summary = panel("Report summary", salesTitle, totals, uncosted, error);
        root.getChildren().addAll(dailySummary(), filters, summary, panel("Product performance", order, products), panel("Receipts", table));
        validateDates.run(); // Initial validation.
        run.run();           // Initial report for today.
        return root;
    }
}
