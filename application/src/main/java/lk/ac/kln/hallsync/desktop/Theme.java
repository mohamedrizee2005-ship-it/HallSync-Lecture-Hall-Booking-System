package lk.ac.kln.hallsync.desktop;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.shape.SVGPath;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

/** The browser palette and campus photography, rendered as JavaFX nodes. */
final class Theme {
    private static final Map<String, Image> IMAGES = new HashMap<>();
    final boolean dark;
    final String paper, surface, ink, muted, line, nav, navSoft, accent, tint, gold, rose;

    Theme(boolean dark) {
        this.dark = dark;
        paper = dark ? "#0e1b23" : "#f5f5f0";
        surface = dark ? "#162832" : "#ffffff";
        ink = dark ? "#edf3f1" : "#192d32";
        muted = dark ? "#a6b8b8" : "#536767";
        line = dark ? "#2d424b" : "#e2e8e2";
        nav = dark ? "#09161d" : "#122a31";
        navSoft = dark ? "#19313a" : "#1c3940";
        accent = dark ? "#67cbae" : "#287c68";
        tint = dark ? "#183b33" : "#e9f3ed";
        gold = dark ? "#dbbc83" : "#caa871";
        rose = dark ? "#efaaa0" : "#a9534b";
    }

    void root(Region node) {
        node.setStyle("-fx-base:" + surface + ";-fx-background:" + paper + ";-fx-control-inner-background:"
                + surface + ";-fx-control-inner-background-alt:" + paper + ";-fx-text-background-color:" + ink
                + ";-fx-text-inner-color:" + ink + ";-fx-accent:" + accent + ";-fx-focus-color:" + accent
                + ";-fx-faint-focus-color:transparent;-fx-font-family:'Segoe UI';-fx-font-size:13px;");
    }

    Label label(String text, double size, String color, boolean bold) {
        var label = new Label(text);
        label.setFont(Font.font("Segoe UI", bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        label.setStyle("-fx-text-fill:" + color + ";");
        return label;
    }

    Label paragraph(String text) {
        var label = label(text, 14, muted, false);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }

    Label title(String text) {
        var label = label(text, 30, ink, true);
        label.setWrapText(true);
        return label;
    }

    Label eyebrow(String text) { return label(text, 11, accent, true); }

    Button button(String label, boolean primary, Runnable action) {
        var button = new Button(label);
        button.setWrapText(true);
        button.setStyle("-fx-background-color:" + (primary ? accent : surface)
                + ";-fx-text-fill:" + (primary ? (dark ? nav : "#ffffff") : ink)
                + ";-fx-border-color:" + (primary ? "transparent" : line)
                + ";-fx-background-radius:10;-fx-border-radius:10;-fx-padding:9 14;-fx-font-weight:bold;-fx-cursor:hand;");
        button.focusedProperty().addListener((obs, old, focused) ->
                button.setEffect(focused ? new javafx.scene.effect.DropShadow(7, Color.web(accent)) : null));
        button.setOnAction(event -> action.run());
        return button;
    }

    Button nav(String text, Node icon, boolean active, Runnable action) {
        var button = new Button(text, icon);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setStyle("-fx-background-radius:9;-fx-background-color:" + (active ? navSoft : "transparent")
                + ";-fx-text-fill:#e7f2ee;-fx-padding:9 12;-fx-graphic-text-gap:10;-fx-cursor:hand;");
        button.hoverProperty().addListener((obs, old, hover) -> button.setStyle(
                "-fx-background-radius:9;-fx-background-color:" + (hover || active ? navSoft : "transparent")
                + ";-fx-text-fill:#e7f2ee;-fx-padding:9 12;-fx-graphic-text-gap:10;-fx-cursor:hand;"));
        button.setOnAction(event -> action.run());
        return button;
    }

    VBox card(Node... content) {
        var card = new VBox(10, content);
        card.setPadding(new Insets(17));
        card.setStyle("-fx-background-color:" + surface + ";-fx-background-radius:17;-fx-border-radius:17;-fx-border-color:" + line + ";");
        return card;
    }

    Label badge(String status) {
        String color = switch (status) {
            case "Approved", "Active", "Available", "Resolved" -> accent;
            case "Rejected", "Cancelled" -> rose;
            case "Pending", "Open" -> dark ? gold : "#856322";
            default -> muted;
        };
        var label = label(status, 11, color, true);
        label.setPadding(new Insets(4, 9, 4, 9));
        label.setStyle("-fx-background-color:" + tint + ";-fx-background-radius:14;");
        return label;
    }

    static Image photo(String name) {
        return IMAGES.computeIfAbsent(name, k -> new Image(
                Objects.requireNonNull(Theme.class.getResource("/images/" + k)).toExternalForm(),
                1250, 900, true, true));
    }

    static StackPane photoPanel(String name, Node content) {
        var panel = new StackPane();
        var photo = new ImageView(photo(name));
        photo.setManaged(false);
        var shade = new Region();
        shade.setStyle("-fx-background-color:linear-gradient(to bottom right, rgba(7,24,32,0.84), rgba(8,30,34,0.50));");
        panel.getChildren().addAll(photo, shade, content);
        panel.widthProperty().addListener((obs, old, value) -> cover(panel, photo));
        panel.heightProperty().addListener((obs, old, value) -> cover(panel, photo));
        return panel;
    }

    private static void cover(StackPane panel, ImageView photo) {
        double w = panel.getWidth(), h = panel.getHeight();
        Image image = photo.getImage();
        double scale = Math.max(w / image.getWidth(), h / image.getHeight());
        double width = Math.ceil(image.getWidth() * scale), height = Math.ceil(image.getHeight() * scale);
        photo.setFitWidth(width);
        photo.setFitHeight(height);
        photo.relocate((w-width)/2, (h-height)/2);
        panel.setClip(new javafx.scene.shape.Rectangle(w, h));
    }

    static StackPane mark() {
        var mark = new StackPane(icon("M10 28V13l10-5 10 5v15 M15 28V17l5-2.5 5 2.5v11 M8 30h24 M20 16v14", "#234a40"));
        mark.setMinSize(36, 36);
        mark.setStyle("-fx-background-color:#d5dfc1;-fx-background-radius:10;");
        return mark;
    }

    static String serif() {
        for (String family : java.util.List.of("Georgia", "DejaVu Serif", "Times New Roman")) {
            if (Font.getFamilies().contains(family)) return family;
        }
        return "Serif";
    }

    static Node icon(String path, String color) {
        var shape = new SVGPath();
        shape.setContent(path);
        shape.setFill(Color.TRANSPARENT);
        shape.setStroke(Color.web(color));
        shape.setStrokeWidth(1.5);
        var box = new StackPane(shape);
        box.setMinSize(22, 22);
        return box;
    }
}
