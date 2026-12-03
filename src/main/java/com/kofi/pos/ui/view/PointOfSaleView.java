package com.kofi.pos.ui.view; // One class per screen.

import com.kofi.pos.model.DiscountType;
import com.kofi.pos.model.Quote;
import com.kofi.pos.model.CartLine;                  // Cart line model.
import com.kofi.pos.model.Product;                   // Product model.
import com.kofi.pos.model.Sale;                      // Completed sale.
import com.kofi.pos.service.PosService;              // Business operations.
import com.kofi.pos.ui.common.ProductTables;         // Icon cell for the cart.
import com.kofi.pos.ui.common.ProductTiles;          // Product picture grid.
import com.kofi.pos.ui.common.Toast;                 // Cart notification cards.
import javafx.animation.PauseTransition;              // Timer used to debounce typing.
import javafx.beans.property.ReadOnlyIntegerWrapper;  // Number cell value.
import javafx.beans.property.ReadOnlyStringWrapper;   // Text cell value.
import javafx.collections.FXCollections;              // Observable lists.
import javafx.geometry.Insets;                        // Padding.
import javafx.geometry.Pos;                           // Alignment.
import javafx.scene.Node;                             // Base visual type.
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;                   // Button.
import javafx.scene.control.Label;                    // Text.
import javafx.scene.control.ScrollPane;               // Scrolling tile area.
import javafx.scene.control.TableCell;                // Custom table cell.
import javafx.scene.control.TableColumn;              // Column.
import javafx.scene.control.TableView;                // Table.
import javafx.scene.control.TextField;                // Input.
import javafx.scene.control.ToggleButton;             // Category chip.
import javafx.scene.control.ToggleGroup;              // One chip selected at a time.
import javafx.scene.layout.FlowPane;                  // Tile grid type.
import javafx.scene.layout.ColumnConstraints;         // Grid column sizing.
import javafx.scene.layout.GridPane;                  // Grid layout.
import javafx.scene.layout.HBox;                      // Horizontal layout.
import javafx.scene.layout.Priority;                  // Grow priority.
import javafx.scene.layout.Region;                    // Preferred-size constant.
import javafx.scene.layout.VBox;                      // Vertical layout.
import javafx.util.Duration;                          // Time span.
import java.io.IOException;                           // Storage failure.
import java.math.BigDecimal;                          // Money.
import java.util.ArrayList;                           // Lists.
import java.util.List;                                // Lists.
import java.util.function.Consumer;                   // Callback.
import static com.kofi.pos.ui.common.UiSupport.*;    // Shared helpers.

/** Owns checkout controls and their temporary JavaFX state. */
public final class PointOfSaleView {
    private final PosService service;          // Business operations (cart lives inside it).
    private final String cashier;              // Signed-in user recorded on each sale.
    private final Consumer<String> notice;     // General confirmation message.
    private final Toast toast;                 // Cart add / remove / clear messages.
    private final Consumer<Sale> showReceipt;  // Opens the receipt dialog.
    // Controls that must be updated from several places (kept as fields):
    private TableView<CartLine> currentCartTable; // The cart table.
    private TextField cartSubtotalField;          // Read-only subtotal.
    private TextField cartTotalField;             // Read-only total.
    private TextField cartChangeField;            // Read-only change.
    private ComboBox<DiscountType> cartDiscountType; // None, Senior Citizen or PWD.
    private TextField cartHolderName;             // Cardholder, when discounted.
    private TextField cartIdNumber;               // Cardholder's ID number.
    private TextField cartVatField;               // Read-only VAT removed.
    private TextField cartDiscountField;          // Read-only discount amount.
    private TextField cartTenderField;            // Editable cash tendered.
    private final List<Button> quickCash = new java.util.ArrayList<>(); // One-tap tender amounts.
    private Label cartTenderError;                // Tender message.
    private Label cartLineError;                  // Quantity / stock message.
    private Button cartCheckoutButton;            // "Complete sale".
    private String invalidCartSku;                // SKU of a cart line that currently has a problem, else null.

    public PointOfSaleView(PosService service, String cashier, Consumer<String> notice, Toast toast, Consumer<Sale> showReceipt) {
        this.service = service;
        this.cashier = cashier;
        this.notice = notice;
        this.toast = toast;
        this.showReceipt = showReceipt;
    }

    /** Creates the screen's visual tree. */
    public Node build() {
        VBox root = page("Point of sale", "Tap a product to add it, review the cart, then take payment. Search by name or SKU to narrow the menu.");

        // ============ LEFT SIDE: search, category chips and the product tiles ============
        TextField search = new TextField();
        search.setPromptText("Search by name or SKU");
        search.setTooltip(new javafx.scene.control.Tooltip("Search (Ctrl+F or /)"));
        search.setTextFormatter(limitFormatter(60));
        trimOnBlur(search);
        Button clear = new Button("×");
        clear.setTooltip(new javafx.scene.control.Tooltip("Clear search"));
        clear.getStyleClass().add("clear-button");
        HBox searchRow = new HBox(8, search, clear);
        HBox.setHgrow(search, Priority.ALWAYS);
        Label searchError = new Label();
        searchError.getStyleClass().add("field-error");
        searchError.managedProperty().bind(searchError.textProperty().isNotEmpty());
        searchError.visibleProperty().bind(searchError.textProperty().isNotEmpty());

        ToggleGroup categories = new ToggleGroup(); // One chip is always selected: All, Coffee, Food ...
        HBox chips = new HBox(8);
        ArrayList<String> names = new ArrayList<>();
        names.add(null); // null stands for "All".
        for (Product product : service.searchProducts("")) if (!names.contains(product.category())) names.add(product.category());
        for (String category : names) {
            ToggleButton chip = new ToggleButton(category == null ? "All" : category);
            chip.setUserData(category);
            chip.setToggleGroup(categories);
            chip.getStyleClass().add("chip");
            chips.getChildren().add(chip);
        }
        categories.selectToggle(categories.getToggles().get(0));
        categories.selectedToggleProperty().addListener((obs, old, now) -> { if (now == null) old.setSelected(true); }); // Cannot untick.

        ScrollPane tileHost = new ScrollPane(); // The tiles scroll when there are many products.
        tileHost.setFitToWidth(true);
        tileHost.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        tileHost.getStyleClass().add("content-scroll");
        tileHost.setPrefHeight(420);
        tileHost.setMinHeight(240);

        Consumer<Product> addProduct = product -> { // Called when a tile or size button is chosen.
            try {
                service.addToCart(product.sku());
                searchError.setText("");
                updateCartTable();
                updateCartTotals();
                toast.added(product.displayName());
            } catch (IllegalArgumentException e) {
                searchError.setText(e.getMessage());
            }
        };
        Runnable showTiles = () -> { // Linear search by text, then keep only the chosen category.
            String category = (String) categories.getSelectedToggle().getUserData();
            ArrayList<Product> shown = new ArrayList<>();
            for (Product product : service.searchProducts(search.getText()))
                if (category == null || product.category().equalsIgnoreCase(category)) shown.add(product);
            if (shown.isEmpty()) {
                Label none = new Label(search.getText().isBlank() ? "No products in this category." : "No products match \"" + search.getText() + "\". Clear the search to see everything.");
                none.getStyleClass().add("muted-text");
                none.setWrapText(true);
                none.setPadding(new Insets(12));
                tileHost.setContent(none);
            } else tileHost.setContent(ProductTiles.grid(shown, addProduct));
        };
        PauseTransition debounce = new PauseTransition(Duration.millis(250)); // Wait 250ms after the last keystroke.
        search.textProperty().addListener((obs, old, value) -> {
            debounce.stop();                                                   // Cancel the previous pending search.
            debounce.setOnFinished(event -> showTiles.run());
            debounce.playFromStart();                                          // Restart the countdown.
        });
        categories.selectedToggleProperty().addListener((obs, old, now) -> showTiles.run());
        clear.setOnAction(event -> { search.clear(); search.requestFocus(); });
        search.setOnAction(event -> { // Enter chooses the first tile, like clicking it.
            debounce.stop();
            showTiles.run();
            if (tileHost.getContent() instanceof FlowPane grid && !grid.getChildren().isEmpty()
                    && grid.getChildren().get(0) instanceof Button first && !first.isDisabled()) first.fire();
            event.consume();
        });
        showTiles.run();
        VBox catalog = new VBox(10, searchRow, chips, searchError, tileHost);
        VBox.setVgrow(tileHost, Priority.ALWAYS);

        // ============ RIGHT SIDE: the cart (a LinkedList inside PosService) ============
        Label cartTitle = new Label("Current sale");
        cartTitle.getStyleClass().add("section-heading");
        Label lineError = new Label();
        lineError.getStyleClass().add("field-error");
        cartLineError = lineError;
        TableView<CartLine> cartTable = new TableView<>();
        currentCartTable = cartTable;
        TableColumn<CartLine, String> item = new TableColumn<>("Item");
        item.setCellValueFactory(c -> new ReadOnlyStringWrapper(c.getValue().product().displayName()));
        item.setCellFactory(column -> ProductTables.iconCell(CartLine::product)); // Icon beside each cart line.
        TableColumn<CartLine, Integer> quantity = new TableColumn<>("Qty");
        quantity.setCellValueFactory(c -> new ReadOnlyIntegerWrapper(c.getValue().quantity()).asObject());
        quantity.setCellFactory(column -> new TableCell<>() { // Each Qty cell is an editable text box.
            private final TextField editor = new TextField();
            { // Instance initialiser: configure the editor once per cell.
                editor.setPrefColumnCount(3);
                editor.setTextFormatter(integerFormatter());
                editor.setOnAction(event -> commit());                                   // Enter commits.
                editor.focusedProperty().addListener((obs, was, focused) -> { if (!focused) commit(); }); // Leaving the box commits.
            }
            /** Sends the typed quantity to the service and shows any stock error. */
            private void commit() {
                CartLine line = getTableRow() == null ? null : getTableRow().getItem();
                if (line == null) return;
                if (editor.getText().isBlank()) {
                    invalidCartSku = line.product().sku();
                    lineError.setText("Quantity is required.");
                    setInvalid(editor, true);
                    updateCartTotals();
                    return;
                }
                try {
                    service.setCartQuantity(line.product().sku(), Integer.parseInt(editor.getText()));
                    if (line.product().sku().equalsIgnoreCase(invalidCartSku)) {
                        invalidCartSku = null;
                        lineError.setText("");
                    } else if (invalidCartSku == null) lineError.setText("");
                    setInvalid(editor, false);
                } catch (IllegalArgumentException e) {
                    invalidCartSku = line.product().sku();
                    lineError.setText(e.getMessage());
                    setInvalid(editor, true);
                }
                updateCartTable();
                updateCartTotals();
            }
            @Override protected void updateItem(Integer value, boolean empty) { // Called by JavaFX when the cell is (re)used.
                super.updateItem(value, empty);
                if (empty || value == null) setGraphic(null);
                else {
                    if (!editor.isFocused()) editor.setText(value.toString());
                    setGraphic(editor);
                }
            }
        });
        TableColumn<CartLine, String> lineTotal = new TableColumn<>("Amount");
        lineTotal.setCellValueFactory(c -> new ReadOnlyStringWrapper(peso(c.getValue().product().sellingPrice().multiply(BigDecimal.valueOf(c.getValue().quantity())))));
        TableColumn<CartLine, Void> remove = new TableColumn<>("");
        remove.setCellFactory(column -> new TableCell<>() { // Each row gets a Remove button.
            private final Button button = new Button("✕");
            {
                button.setTooltip(new javafx.scene.control.Tooltip("Remove"));
                button.setAccessibleText("Remove");
                button.getStyleClass().add("text-button-danger");
                button.setOnAction(event -> {
                    CartLine line = getTableRow().getItem();
                    if (line != null) {
                        service.removeFromCart(line.product().sku()); // Unlink the line from the LinkedList.
                        if (line.product().sku().equalsIgnoreCase(invalidCartSku)) invalidCartSku = null;
                        toast.removed(line.product().displayName());
                    }
                    if (invalidCartSku == null) lineError.setText("");
                    if (service.cart().isEmpty()) resetPaymentFields();
                    updateCartTable();
                    updateCartTotals();
                });
            }
            @Override protected void updateItem(Void value, boolean empty) {
                super.updateItem(value, empty);
                setGraphic(empty ? null : button);
            }
        });
        TableColumn<CartLine, Integer> qualifying = new TableColumn<>("20% qty");
        qualifying.setCellValueFactory(c -> new ReadOnlyIntegerWrapper(c.getValue().qualifying()).asObject());
        qualifying.setCellFactory(column -> new TableCell<>() { // Units the cardholder consumes.
            private final TextField editor = new TextField();
            {
                editor.setPrefColumnCount(2);
                editor.setTextFormatter(integerFormatter());
                editor.setOnAction(event -> { commit(); event.consume(); }); // Enter must not complete the sale.
                editor.focusedProperty().addListener((obs, was, focused) -> { if (!focused) commit(); });
            }
            private void commit() {
                CartLine line = getTableRow() == null ? null : getTableRow().getItem();
                if (line == null) return;
                int value = editor.getText().isBlank() ? 0 : Integer.parseInt(editor.getText());
                if (value == line.qualifying()) return;
                try {
                    service.setQualifyingQuantity(line.product().sku(), value);
                    if (invalidCartSku == null) lineError.setText("");
                } catch (IllegalArgumentException e) {
                    lineError.setText(e.getMessage());
                    editor.setText(Integer.toString(line.qualifying()));
                }
                updateCartTable();
                updateCartTotals();
            }
            @Override protected void updateItem(Integer value, boolean empty) {
                super.updateItem(value, empty);
                if (empty || value == null) setGraphic(null);
                else {
                    if (!editor.isFocused()) editor.setText(value.toString());
                    setGraphic(editor);
                }
            }
        });
        qualifying.setPrefWidth(70);
        qualifying.setVisible(false); // Shown only while a Senior/PWD discount is chosen.
        com.kofi.pos.ui.common.UiSupport.numeric(lineTotal);
        item.setPrefWidth(190);        // Wide enough for names like "Caramel Latte · Hot 12 oz".
        quantity.setPrefWidth(78);
        lineTotal.setPrefWidth(78);
        remove.setMaxWidth(50);
        remove.setMinWidth(50);
        cartTable.getColumns().addAll(List.of(item, quantity, qualifying, lineTotal, remove));
        cartTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        cartTable.setPlaceholder(new Label("Your cart is empty.\nTap a product to add it."));
        cartTable.setPrefHeight(240);
        cartTable.setMinHeight(110);
        VBox.setVgrow(cartTable, Priority.ALWAYS); // Table takes the spare height, so totals and the sale button stay at the bottom.
        cartTable.setItems(FXCollections.observableArrayList(service.cart()));

        // ---- Totals and payment inputs ----
        TextField subtotal = readOnlyField();
        TextField total = readOnlyField();
        TextField change = readOnlyField();
        cartSubtotalField = subtotal;
        cartTotalField = total;
        cartChangeField = change;
        ComboBox<DiscountType> type = new ComboBox<>(FXCollections.observableArrayList(DiscountType.values()));
        type.getSelectionModel().select(DiscountType.NONE);
        type.setMaxWidth(Double.MAX_VALUE);
        cartDiscountType = type;
        TextField holder = new TextField();
        holder.setPromptText("Cardholder name *");
        holder.setTextFormatter(limitFormatter(100));
        cartHolderName = holder;
        TextField idNumber = new TextField();
        idNumber.setPromptText("ID number *");
        idNumber.setTextFormatter(limitFormatter(50));
        cartIdNumber = idNumber;
        HBox cardholder = new HBox(8, holder, idNumber);
        HBox.setHgrow(holder, Priority.ALWAYS);
        cardholder.managedProperty().bind(cardholder.visibleProperty());
        cardholder.setVisible(false);
        TextField vatExempt = readOnlyField();
        cartVatField = vatExempt;
        TextField discount = readOnlyField();
        cartDiscountField = discount;
        TextField tender = new TextField();
        tender.setPromptText("0.00");
        tender.setTextFormatter(moneyFormatter());
        cartTenderField = tender;
        bindPesoBlur(tender);
        Label tenderError = new Label();
        tenderError.getStyleClass().add("field-error");
        cartTenderError = tenderError;
        GridPane totals = new GridPane();
        totals.setHgap(12);
        totals.setVgap(5);
        addPaymentRow(totals, 0, "Subtotal", subtotal, false);
        Label typeLabel = new Label("Discount type");
        typeLabel.getStyleClass().add("payment-label");
        typeLabel.setLabelFor(type);
        totals.addRow(1, typeLabel, type);
        totals.add(cardholder, 0, 2, 2, 1);
        addPaymentRow(totals, 3, "VAT exempt", vatExempt, false);
        addPaymentRow(totals, 4, "Discount", discount, false);
        addPaymentRow(totals, 5, "Total", total, true);
        addPaymentRow(totals, 6, "Cash tendered *", tender, true);
        HBox quickRow = new HBox(8);
        quickCash.clear();
        for (int amount : new int[] {0, 100, 500, 1000}) { // 0 stands for the exact total.
            Button button = new Button(amount == 0 ? "Exact" : "₱" + amount);
            button.getStyleClass().add("secondary-button");
            button.setUserData(amount);
            button.setMaxWidth(Double.MAX_VALUE);
            HBox.setHgrow(button, Priority.ALWAYS);
            button.setOnAction(event -> {
                BigDecimal value = amount == 0 ? service.quote(type.getValue()).total() : BigDecimal.valueOf(amount);
                tender.requestFocus(); // Enter then completes the sale.
                tender.setText(value.setScale(2).toPlainString());
                tender.end();
            });
            quickCash.add(button);
            quickRow.getChildren().add(button);
        }
        totals.add(quickRow, 1, 7);
        addPaymentRow(totals, 8, "Change", change, true);
        showRow(totals, vatExempt, false); // Discount rows appear only when they apply.
        showRow(totals, discount, false);
        type.valueProperty().addListener((obs, old, value) -> {
            boolean special = value != DiscountType.NONE;
            cardholder.setVisible(special);
            qualifying.setVisible(special);
            item.setPrefWidth(special ? 150 : 190); // Makes room for the extra column.
            showRow(totals, discount, special);
            updateCartTotals();
        });
        for (TextField input : List.of(holder, idNumber)) {
            input.textProperty().addListener((obs, old, value) -> updateCartTotals());
            input.setOnAction(event -> event.consume()); // Enter here must not complete the sale.
        }
        ColumnConstraints labelColumn = new ColumnConstraints();
        labelColumn.setMinWidth(160);
        ColumnConstraints valueColumn = new ColumnConstraints();
        valueColumn.setHgrow(Priority.ALWAYS);
        totals.getColumnConstraints().addAll(labelColumn, valueColumn);

        Button checkout = new Button("Complete sale");
        cartCheckoutButton = checkout;
        checkout.getStyleClass().addAll("primary-button", "checkout-button");
        checkout.setMaxWidth(Double.MAX_VALUE);
        checkout.setDefaultButton(true);
        checkout.setTooltip(new javafx.scene.control.Tooltip("Complete sale (Ctrl+Enter)"));
        Button cancel = new Button("Clear cart");
        cancel.getStyleClass().add("quiet-button");
        cancel.setOnAction(event -> clearSale());
        checkout.setOnAction(event -> {
            try {
                Sale sale = service.checkout(cashier, type.getValue(), holder.getText(), idNumber.getText(),
                        parsedMoney(tender.getText())); // Validates, saves, returns the receipt.
                notice.accept("Sale saved · " + sale.receiptNo());
                invalidCartSku = null;
                lineError.setText("");
                resetPaymentFields();
                updateCartTable();
                updateCartTotals();
                showReceipt.accept(sale); // Show the receipt preview.
            } catch (IllegalArgumentException | IOException e) {
                tenderError.setText(e.getMessage());
            }
        });
        tender.textProperty().addListener((obs, old, value) -> updateCartTotals());
        tender.setOnAction(event -> { if (!checkout.isDisabled()) checkout.fire(); event.consume(); }); // Enter in tender completes the sale.
        tenderError.setMaxWidth(Double.MAX_VALUE);
        for (Label message : List.of(lineError, tenderError)) { // Empty message lines take no space.
            message.managedProperty().bind(message.textProperty().isNotEmpty());
            message.visibleProperty().bind(message.textProperty().isNotEmpty());
        }
        cancel.setMinWidth(Region.USE_PREF_SIZE); // "Clear cart" is never cut off.
        HBox actions = new HBox(8, cancel, checkout);  // One row saves height; the sale button takes the rest.
        actions.setAlignment(Pos.CENTER_LEFT);
        HBox.setHgrow(checkout, Priority.ALWAYS);
        VBox cartPanel = new VBox(8, cartTitle, lineError, cartTable, totals, tenderError, actions);
        cartPanel.getStyleClass().addAll("surface-panel", "payment-panel");
        cartPanel.setPadding(new Insets(20));
        HBox body = new HBox(20, catalog, cartPanel);
        cartPanel.setMinWidth(460);
        cartPanel.setMaxWidth(640);
        cartPanel.prefWidthProperty().bind(body.widthProperty().multiply(0.42)); // Cart takes 42% of the width, within 460-640px.
        HBox.setHgrow(catalog, Priority.ALWAYS);
        VBox.setVgrow(body, Priority.ALWAYS);
        root.getChildren().add(body);
        updateCartTotals(); // Initial calculation.
        return root;
    }

    /** Shows or hides a payment row (its field and label) without leaving a gap. */
    private static void showRow(GridPane grid, TextField field, boolean show) {
        for (Node node : grid.getChildren()) {
            if (node == field || (node instanceof Label label && label.getLabelFor() == field)) {
                node.setVisible(show);
                node.setManaged(show);
            }
        }
    }

    /** One payment row: label plus right-aligned amount; key rows (total, cash, change) are larger. */
    private static void addPaymentRow(GridPane grid, int row, String text, TextField field, boolean key) {
        Label label = new Label(text);
        label.getStyleClass().add(key ? "payment-key-label" : "payment-label");
        label.setLabelFor(field); // Screen readers announce the label with the field.
        field.getStyleClass().add(key ? "payment-key-field" : "payment-field");
        if (key) field.setAlignment(Pos.CENTER_RIGHT);
        grid.addRow(row, label, field);
    }

    /** Re-reads the cart from the service into the table. */
    private void updateCartTable() {
        if (currentCartTable != null) currentCartTable.setItems(FXCollections.observableArrayList(service.cart()));
    }

    /** Puts the discount choice, cardholder and tender boxes back to their starting values. */
    private void resetPaymentFields() {
        if (cartDiscountField == null || cartTenderField == null) return;
        cartDiscountType.getSelectionModel().select(DiscountType.NONE);
        cartHolderName.clear();
        cartIdNumber.clear();
        cartTenderField.clear();
    }

    /** Recomputes subtotal/total/change, shows validation messages, and enables or disables checkout. */
    private void updateCartTotals() {
        if (cartSubtotalField == null) return; // Screen not built yet.
        if (invalidCartSku != null && cartLineError != null && cartLineError.getText().isBlank()) {
            for (CartLine line : service.cart()) { // Re-explain why a flagged line is invalid.
                if (line.product().sku().equalsIgnoreCase(invalidCartSku)) {
                    Product current = service.findProduct(invalidCartSku);
                    if (current == null || !current.active()) cartLineError.setText("Product is no longer active. Remove it from the cart.");
                    else if (line.quantity() > current.qtyOnHand()) cartLineError.setText("Only " + current.qtyOnHand() + " in stock");
                    else cartLineError.setText("Review quantity for " + invalidCartSku + " before checkout.");
                    break;
                }
            }
        }
        if (invalidCartSku == null) { // Look for any line that became invalid since the last check.
            for (CartLine line : service.cart()) {
                Product current = service.findProduct(line.product().sku());
                if (current == null || !current.active()) {
                    invalidCartSku = line.product().sku();
                    cartLineError.setText("Product is no longer active. Remove it from the cart.");
                    break;
                }
                if (line.quantity() > current.qtyOnHand()) {
                    invalidCartSku = line.product().sku();
                    cartLineError.setText("Only " + current.qtyOnHand() + " in stock");
                    break;
                }
            }
        }
        DiscountType type = cartDiscountType.getValue();
        Quote quote = service.quote(type);
        BigDecimal tender = parsedMoney(cartTenderField.getText());
        boolean hasCart = !service.cart().isEmpty();
        boolean tenderValid = tender != null && tender.compareTo(quote.total()) >= 0 && hasCart;
        boolean detailsValid = type == DiscountType.NONE || (!cartHolderName.getText().isBlank()
                && !cartIdNumber.getText().isBlank() && service.cart().stream().anyMatch(line -> line.qualifying() > 0));
        cartSubtotalField.setText(peso(quote.subtotal()));
        cartVatField.setText(peso(quote.vatExempt()));
        showRow((GridPane) cartVatField.getParent(), cartVatField, quote.vatExempt().signum() > 0);
        cartDiscountField.setText(peso(quote.discount()));
        cartTotalField.setText(peso(quote.total()));
        for (Button button : quickCash) { // Off for an empty cart or a note that is too small.
            int amount = (int) button.getUserData();
            button.setDisable(!hasCart || amount != 0 && BigDecimal.valueOf(amount).compareTo(quote.total()) < 0);
        }
        cartChangeField.setText(peso(tenderValid ? service.change(type, tender) : BigDecimal.ZERO));
        showFieldError(cartTenderField, cartTenderError, !detailsValid && hasCart
                ? cartHolderName.getText().isBlank() || cartIdNumber.getText().isBlank()
                        ? "Enter the cardholder name and ID number."
                        : "Set 20% qty to at least 1 on one item."
                : tenderValid || !hasCart || cartTenderField.getText().isBlank() ? "" : "Cash tendered must be at least the total."); // No scolding before the cashier types.
        boolean ready = hasCart && detailsValid && tenderValid && invalidCartSku == null; // All conditions must hold.
        cartChangeField.getStyleClass().remove("change-due"); // Remove first so it is never added twice.
        if (ready) cartChangeField.getStyleClass().add("change-due");
        cartCheckoutButton.setDisable(!ready);
    }

    /** Ctrl+Enter: completes the sale when every payment rule is met (same as pressing the button). */
    public void completeSale() {
        if (cartCheckoutButton != null && !cartCheckoutButton.isDisabled()) cartCheckoutButton.fire();
    }

    /** Escape key: clears the search box if focused there, otherwise abandons the whole cart. */
    public void handleEscape(Node focus) {
        if (focus instanceof TextField field && field.getPromptText().contains("name or SKU")) field.clear();
        else clearSale();
    }

    /** Empties the cart and payment boxes; says so only if there was something to remove. */
    private void clearSale() {
        int items = service.cart().stream().mapToInt(CartLine::quantity).sum();
        service.clearCart();
        invalidCartSku = null;
        if (cartLineError != null) cartLineError.setText("");
        resetPaymentFields();
        updateCartTable();
        updateCartTotals();
        if (items > 0) toast.cleared(items);
    }
}
