package com.emergence.ui;

import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Control;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.VBox;
import javafx.util.Duration;

import java.util.function.Consumer;

/**
 * Shared JavaFX UI factory helpers for consistent dark-theme styling, tooltips, KPI cards, and alerts.
 */
public final class UiHelpers {

    private UiHelpers() {
    }

    public static Button styledButton(String text, String bgHex, String tooltipText) {
        Button btn = new Button(text);
        btn.setStyle("-fx-background-color: " + bgHex + "; -fx-text-fill: white; -fx-font-weight: bold; -fx-cursor: hand; -fx-border-color: transparent;");
        if (tooltipText != null && !tooltipText.isBlank()) {
            attachTooltip(btn, tooltipText);
        }
        return btn;
    }

    public static Label styledLabel(String text) {
        Label lbl = new Label(text);
        lbl.setStyle("-fx-text-fill: #c9d1d9; -fx-font-size: 12px;");
        return lbl;
    }

    public static Label sectionHeader(String text) {
        Label lbl = new Label(text);
        lbl.getStyleClass().add("section-header");
        return lbl;
    }

    public static CheckBox layerCheck(String text, boolean initial, String tooltipText, Consumer<Boolean> onToggle) {
        CheckBox cb = new CheckBox(text);
        cb.setSelected(initial);
        cb.selectedProperty().addListener((obs, o, n) -> onToggle.accept(n));
        if (tooltipText != null && !tooltipText.isBlank()) {
            attachTooltip(cb, tooltipText);
        }
        return cb;
    }

    public static TextField darkField(String initialText, double width, String tooltipText) {
        TextField tf = new TextField(initialText);
        tf.setPrefWidth(width);
        if (tooltipText != null && !tooltipText.isBlank()) {
            attachTooltip(tf, tooltipText);
        }
        return tf;
    }

    public static void attachTooltip(Control control, String text) {
        Tooltip tooltip = new Tooltip(text);
        tooltip.setShowDelay(Duration.millis(250));
        tooltip.setWrapText(true);
        tooltip.setMaxWidth(280);
        control.setTooltip(tooltip);
    }

    public static VBox kpiCard(String title, Label valueLabel) {
        Label titleLbl = new Label(title);
        titleLbl.getStyleClass().add("kpi-title");
        valueLabel.getStyleClass().add("kpi-value");
        VBox box = new VBox(2, titleLbl, valueLabel);
        box.getStyleClass().add("kpi-card");
        box.setMinWidth(135);
        return box;
    }

    public static void showError(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }

    public static void showInfo(String title, String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        alert.setTitle(title);
        alert.setHeaderText(title);
        alert.setContentText(message);
        alert.showAndWait();
    }
}
