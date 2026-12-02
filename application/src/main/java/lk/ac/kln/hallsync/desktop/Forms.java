package lk.ac.kln.hallsync.desktop;

import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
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
        label.setStyle("-fx-font-weight:bold;");
        label.setLabelFor(input);
        input.setAccessibleText(name);
        input.setMaxWidth(Double.MAX_VALUE);
        return new VBox(5, label, input);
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
        visible.textProperty().bindBidirectional(secret.textProperty());
        var reveal = new CheckBox("Show password");
        reveal.selectedProperty().addListener((obs, old, selected) -> {
            secret.setVisible(!selected);
            secret.setManaged(!selected);
            visible.setVisible(selected);
            visible.setManaged(selected);
            (selected ? visible : secret).requestFocus();
        });
        visible.setVisible(false);
        visible.setManaged(false);
        return new VBox(4, field(labelText, secret), visible, reveal);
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
        if (!input.getEditor().getText().isBlank()) input.commitValue();
        if (input.getValue() == null) throw new IllegalArgumentException("Choose a date.");
        return input.getValue();
    }

    static HBox row(Node... content) {
        var row = new HBox(9, content);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }
}
