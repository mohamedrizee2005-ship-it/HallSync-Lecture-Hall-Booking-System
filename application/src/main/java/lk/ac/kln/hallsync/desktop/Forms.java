package lk.ac.kln.hallsync.desktop;

import javafx.beans.binding.Bindings;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.util.StringConverter;
import lk.ac.kln.hallsync.model.LookupOption;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.function.Function;

final class Forms {
    private Forms() { }

    static VBox field(String name, Control input) {
        var label = new Label(name);
        label.setStyle("-fx-font-weight:bold;-fx-text-fill:-hs-ink;");
        label.setLabelFor(input);
        input.setAccessibleText(name);
        input.setMaxWidth(Double.MAX_VALUE);
        if (input instanceof TextField || input instanceof TextArea || input instanceof ComboBoxBase<?>) styleInput(input);
        return new VBox(5, label, input);
    }

    private static void styleInput(Control input) {
        input.setMinHeight(36);
        input.styleProperty().bind(Bindings.createStringBinding(() ->
                "-fx-background-color:-hs-field;-fx-background-radius:7;-fx-border-radius:7;"
                        + "-fx-border-width:1.25;-fx-border-color:" + (input.isFocused() ? "-hs-accent" : "-hs-line")
                        + ";-fx-prompt-text-fill:-hs-muted;" + (input instanceof TextField ? "-fx-padding:6 10;" : ""),
                input.focusedProperty()));
    }

    static TextField text(String value) { return new TextField(value == null ? "" : value); }

    static TextArea area(String value) {
        var area = new TextArea(value == null ? "" : value);
        area.setPrefRowCount(3);
        area.setWrapText(true);
        return area;
    }

    static VBox password(String labelText, PasswordField secret) {
        var visible = new TextField();
        visible.setAccessibleText(labelText);
        styleInput(secret);
        styleInput(visible);
        visible.textProperty().bindBidirectional(secret.textProperty());
        var reveal = new ToggleButton("Show");
        reveal.setAccessibleText("Show " + labelText.toLowerCase(java.util.Locale.ROOT));
        reveal.setMinHeight(36);
        reveal.setMinWidth(57);
        reveal.setStyle("-fx-background-radius:7;-fx-border-radius:7;-fx-cursor:hand;");
        var caption = new Label(labelText);
        caption.setStyle("-fx-font-weight:bold;-fx-text-fill:-hs-ink;");
        secret.setAccessibleText(labelText);
        caption.setLabelFor(secret);
        var entry = new StackPane(secret, visible);
        HBox.setHgrow(entry, Priority.ALWAYS);
        visible.visibleProperty().bind(reveal.selectedProperty());
        visible.managedProperty().bind(visible.visibleProperty());
        secret.visibleProperty().bind(reveal.selectedProperty().not());
        secret.managedProperty().bind(secret.visibleProperty());
        reveal.selectedProperty().addListener((obs, old, selected) -> {
            var input = selected ? visible : secret;
            reveal.setText(selected ? "Hide" : "Show");
            reveal.setAccessibleText(reveal.getText() + " " + labelText.toLowerCase(java.util.Locale.ROOT));
            caption.setLabelFor(input);
            input.requestFocus();
            input.positionCaret(input.getLength());
        });
        return new VBox(5, caption, row(entry, reveal));
    }

    static <T> ComboBox<T> choice(List<T> values, T initial, Function<T, String> label) {
        var box = new ComboBox<>(FXCollections.observableArrayList(values));
        box.setMaxWidth(Double.MAX_VALUE);
        box.setConverter(new StringConverter<>() {
            @Override public String toString(T value) { return value == null ? "" : label.apply(value); }
            @Override public T fromString(String text) { throw new UnsupportedOperationException("Select an item."); }
        });
        box.setValue(initial);
        return box;
    }

    static <T> ComboBox<T> choice(List<T> values, T initial) { return choice(values, initial, Object::toString); }

    static ComboBox<LookupOption> lookup(List<LookupOption> options, Integer selected, boolean optional) {
        var box = choice(options, null, LookupOption::label);
        if (optional) box.getItems().add(0, new LookupOption(0, "Not selected"));
        if (selected != null) box.setValue(options.stream().filter(o -> o.id() == selected).findFirst().orElse(null));
        return box;
    }

    static Integer optional(ComboBox<LookupOption> box) {
        return box.getValue() == null || box.getValue().id() == 0 ? null : box.getValue().id();
    }

    static int required(ComboBox<LookupOption> box, String label) {
        var id = optional(box);
        if (id == null) throw new IllegalArgumentException("Choose " + label + ".");
        return id;
    }

    static int integer(TextField input, String label) {
        try { return Integer.parseInt(input.getText().strip()); }
        catch (NumberFormatException e) { throw new IllegalArgumentException(label + " must be a whole number."); }
    }

    static LocalTime time(TextField input) {
        try { return LocalTime.parse(input.getText().strip()); }
        catch (java.time.format.DateTimeParseException e) { throw new IllegalArgumentException("Enter a time such as 09:00 or 14:30."); }
    }

    static LocalDate date(DatePicker input) {
        // JavaFX fills the editor when its skin is installed. Reports also load before the first layout.
        if (input.getSkin() == null && input.getEditor().getText().isBlank() && input.getValue() != null) return input.getValue();
        if (input.getEditor().getText().isBlank()) throw new IllegalArgumentException("Choose a date.");
        try { input.commitValue(); }
        catch (java.time.DateTimeException ex) { throw new IllegalArgumentException("Choose a valid date from the calendar."); }
        if (input.getValue() == null) throw new IllegalArgumentException("Choose a date.");
        return input.getValue();
    }

    static HBox row(Node... content) {
        var row = new HBox(9, content);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
