package com.kofi.pos.ui.common; // Shared UI helpers.

import javafx.animation.FadeTransition;   // Fade in and out.
import javafx.animation.ParallelTransition; // Slide and fade together.
import javafx.animation.PauseTransition;  // Timer before auto-dismiss.
import javafx.animation.TranslateTransition; // Slide-in.
import javafx.geometry.Insets;            // Padding.
import javafx.geometry.Pos;               // Alignment.
import javafx.scene.Node;                 // Overlay node handed to the shell.
import javafx.scene.control.Label;        // Text pieces.
import javafx.scene.layout.HBox;          // One card.
import javafx.scene.layout.Priority;      // Text takes the spare width.
import javafx.scene.layout.Region;        // Preferred-size constant.
import javafx.scene.layout.StackPane;     // Alignment inside the overlay.
import javafx.scene.layout.VBox;          // Stack of toasts.
import javafx.util.Duration;              // Time lengths.

/** Notification cards shown top-right over the app. Confirmations fade by themselves; errors stay until clicked. */
public final class Toast {
    private static final int MAX_VISIBLE = 3; // Oldest card is dropped beyond this.
    private static final double WIDTH = 320;  // Every card has the same width.
    private final VBox stack = new VBox(8);   // Cards, newest at the top.
    private Node cartCard;                    // The one visible cart card, or null.
    private String cartKey;                   // What it says, to count repeats.
    private int cartRepeats;                  // How many times in a row.

    public Toast() {
        stack.setAlignment(Pos.TOP_RIGHT);
        stack.setPadding(new Insets(20));
        stack.setMaxSize(VBox.USE_PREF_SIZE, VBox.USE_PREF_SIZE); // Only as big as its cards, so clicks elsewhere pass through.
        StackPane.setAlignment(stack, Pos.TOP_RIGHT);
        stack.setPickOnBounds(false);
    }

    /** The node to place on top of the app layout (inside a StackPane). */
    public Node node() { return stack; }

    /** Shows a confirmation that fades after about three seconds. */
    public void success(String message) { push(card("toast-success", "✓", message, null)); }

    /** Shows a problem that stays until the user clicks it. */
    public void error(String message) { push(card("toast-error", "!", message, null)); }

    /** A product went into the cart. */
    public void added(String product) { cart("toast-success", "✓", "Added to cart", product); }

    /** A product left the cart (not an error, so it is not red). */
    public void removed(String product) { cart("toast-removed", "−", "Removed from cart", product); }

    /** The whole cart was emptied. */
    public void cleared(int items) { cart("toast-removed", "−", "Cart cleared", items + (items == 1 ? " item removed" : " items removed")); }

    /** Cart messages replace each other; the same one again shows a count instead of piling up. */
    private void cart(String style, String symbol, String title, String detail) {
        String key = title + "|" + detail;
        boolean showing = cartCard != null && stack.getChildren().contains(cartCard);
        cartRepeats = showing && key.equals(cartKey) ? cartRepeats + 1 : 1;
        cartKey = key;
        if (showing) stack.getChildren().remove(cartCard);
        cartCard = card(style, symbol, title, cartRepeats > 1 ? detail + "  × " + cartRepeats : detail);
        if (showing) { stack.getChildren().add(0, cartCard); expire(cartCard); } // Update in place, no second slide.
        else push(cartCard);
    }

    private Node card(String style, String symbol, String title, String detail) {
        Label mark = new Label(symbol);                      // A symbol too, so colour is not the only cue.
        mark.getStyleClass().add("toast-mark");
        mark.setMinSize(Region.USE_PREF_SIZE, Region.USE_PREF_SIZE);
        Label heading = new Label(title);
        heading.getStyleClass().add("toast-title");
        heading.setWrapText(true);
        VBox words = new VBox(2, heading);
        if (detail != null) {
            Label more = new Label(detail);
            more.getStyleClass().add("toast-detail");
            more.setWrapText(true);
            words.getChildren().add(more);
        }
        HBox.setHgrow(words, Priority.ALWAYS);
        HBox card = new HBox(12, mark, words);
        card.setAlignment(Pos.CENTER_LEFT);
        card.getStyleClass().addAll("toast", style);
        card.setMinWidth(WIDTH);
        card.setPrefWidth(WIDTH);
        card.setMaxWidth(WIDTH);
        card.setAccessibleText((style.equals("toast-error") ? "Error: " : "") + title + (detail == null ? "" : ", " + detail));
        card.setOnMouseClicked(event -> dismiss(card));      // Click to close.
        return card;
    }

    /** Adds a new card at the top, sliding it in from the right. */
    private void push(Node card) {
        stack.getChildren().add(0, card);
        while (stack.getChildren().size() > MAX_VISIBLE) stack.getChildren().remove(stack.getChildren().size() - 1);
        TranslateTransition slide = new TranslateTransition(Duration.millis(180), card);
        slide.setFromX(40);
        slide.setToX(0);
        FadeTransition appear = new FadeTransition(Duration.millis(180), card);
        appear.setFromValue(0);
        appear.setToValue(1);
        new ParallelTransition(slide, appear).play();
        expire(card);
    }

    private void expire(Node card) {
        if (card.getStyleClass().contains("toast-error")) return; // Errors wait for the user.
        PauseTransition wait = new PauseTransition(Duration.seconds(3));
        wait.setOnFinished(event -> dismiss(card));
        wait.play();
    }

    private void dismiss(Node card) {
        if (!stack.getChildren().contains(card)) return;     // Already gone.
        FadeTransition fade = new FadeTransition(Duration.millis(220), card);
        fade.setToValue(0);
        fade.setOnFinished(event -> stack.getChildren().remove(card));
        fade.play();
    }
}
