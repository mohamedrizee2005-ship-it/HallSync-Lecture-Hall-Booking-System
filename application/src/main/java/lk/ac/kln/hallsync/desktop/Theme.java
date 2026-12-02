package lk.ac.kln.hallsync.desktop;

import javafx.beans.binding.Bindings;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.OverrunStyle;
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

/** Native controls inherit this palette from their scene, including during a theme change. */
final class Theme {
    private static final Map<String, Image> IMAGES = new HashMap<>();
    final boolean dark;
    static final String paper = "-hs-paper", surface = "-hs-surface", ink = "-hs-ink", muted = "-hs-muted",
            line = "-hs-line", nav = "-hs-nav", navSoft = "-hs-nav-soft", accent = "-hs-accent",
            tint = "-hs-tint", gold = "-hs-gold", rose = "-hs-rose";

    Theme(boolean dark) { this.dark = dark; }

    void root(Region node) {
        String palette = dark ? """
                -hs-paper:#0e1c24; -hs-surface:#172b35; -hs-ink:#edf4f1; -hs-muted:#b0c3c2;
                -hs-line:#344d55; -hs-field:#10232d; -hs-nav:#0b1921; -hs-nav-soft:#21403f;
                -hs-accent:#79d9b8; -hs-hover:#96e4c9; -hs-on-accent:#0a3027; -hs-tint:#204138;
                -hs-gold:#f1d494; -hs-gold-bg:#453922; -hs-rose:#ffb6a9; -hs-rose-bg:#452e31;
                -hs-info:#b5d6ef; -hs-info-bg:#263b4b;
                """ : """
                -hs-paper:#f4f6f2; -hs-surface:#ffffff; -hs-ink:#172f32; -hs-muted:#4d6566;
                -hs-line:#ccdad4; -hs-field:#fbfcfa; -hs-nav:#122c32; -hs-nav-soft:#254741;
                -hs-accent:#1c7059; -hs-hover:#155a48; -hs-on-accent:#ffffff; -hs-tint:#e3f1e9;
                -hs-gold:#79530d; -hs-gold-bg:#fbefd1; -hs-rose:#944237; -hs-rose-bg:#fae7e2;
                -hs-info:#315a76; -hs-info-bg:#e4eff7;
                """;
        node.setStyle(palette + """
                -fx-base:-hs-surface; -fx-background:-hs-paper; -fx-background-color:-hs-paper;
                -fx-control-inner-background:-hs-field; -fx-control-inner-background-alt:-hs-surface;
                -fx-text-background-color:-hs-ink; -fx-text-inner-color:-hs-ink; -fx-accent:-hs-accent;
                -fx-text-box-border:-hs-line; -fx-focus-color:-hs-accent; -fx-faint-focus-color:transparent;
                -fx-font-family:'Segoe UI'; -fx-font-size:13px;
                """);
    }

    Label label(String text, double size, String color, boolean bold) {
        var label = new Label(text);
        label.setTextOverrun(OverrunStyle.ELLIPSIS);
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
        button.setMinHeight(36);
        button.styleProperty().bind(Bindings.createStringBinding(() -> {
            boolean hot = button.isHover() || button.isPressed();
            String fill = primary ? (hot ? "-hs-hover" : accent) : (hot ? tint : surface);
            String border = button.isFocused() ? accent : primary ? fill : line;
            return "-fx-background-color:" + fill + ";-fx-text-fill:" + (primary ? "-hs-on-accent" : ink)
                    + ";-fx-border-color:" + border + ";-fx-border-width:1.5;-fx-background-radius:9;"
                    + "-fx-border-radius:9;-fx-padding:7 14;-fx-font-weight:bold;-fx-cursor:hand;";
        }, button.hoverProperty(), button.pressedProperty(), button.focusedProperty()));
        button.setOnAction(event -> action.run());
        return button;
    }

    Button nav(String text, Node icon, boolean active, Runnable action) {
        var button = new Button(text, icon);
        button.setMaxWidth(Double.MAX_VALUE);
        button.setAlignment(Pos.CENTER_LEFT);
        button.setAccessibleHelp(active ? "Current page" : "Open " + text);
        button.styleProperty().bind(Bindings.createStringBinding(() -> {
            String fill = active || button.isHover() || button.isFocused() ? navSoft : "transparent";
            String edge = button.isFocused() ? "#a6e6cf" : active ? "#72bc9d" : "transparent";
            return "-fx-background-radius:8;-fx-border-radius:8;-fx-border-width:0 0 0 3;"
                    + "-fx-border-color:" + edge + ";-fx-background-color:" + fill + ";-fx-text-fill:#ecf5f0;"
                    + "-fx-padding:7 11;-fx-graphic-text-gap:12;-fx-cursor:hand;"
                    + (active ? "-fx-font-weight:bold;" : "");
        }, button.hoverProperty(), button.focusedProperty()));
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
        String[] colors = switch (status) {
            case "Approved", "Active", "Available", "Resolved", "Configured" -> new String[]{accent, tint};
            case "Rejected", "Inactive" -> new String[]{rose, "-hs-rose-bg"};
            case "Pending", "Open", "Maintenance" -> new String[]{gold, "-hs-gold-bg"};
            case "Completed" -> new String[]{"-hs-info", "-hs-info-bg"};
            default -> new String[]{muted, paper};
        };
        var chip = label(status, 11, colors[0], true);
        chip.setMinWidth(Region.USE_PREF_SIZE);
        chip.setPadding(new Insets(3, 9, 3, 9));
        chip.setStyle("-fx-text-fill:" + colors[0] + ";-fx-background-color:" + colors[1] + ";-fx-background-radius:14;");
        return chip;
    }

    static Image photo(String name) {
        return IMAGES.computeIfAbsent(name, k -> new Image(
                Objects.requireNonNull(Theme.class.getResource("/images/" + k)).toExternalForm(),
                1250, 900, true, true));
    }

    static StackPane photoPanel(String name, Node content) {
        var panel = new StackPane();
        var clip = new javafx.scene.shape.Rectangle();
        panel.setClip(clip);
        var photo = new ImageView(photo(name));
        photo.setManaged(false);
        var shade = new Region();
        shade.setStyle("-fx-background-color:linear-gradient(to bottom right, rgba(7,24,32,0.84), rgba(8,30,34,0.50));");
        panel.getChildren().addAll(photo, shade, content);
        panel.widthProperty().addListener((obs, old, value) -> cover(panel, photo));
        panel.heightProperty().addListener((obs, old, value) -> cover(panel, photo));
        return panel;
    }

    static StackPane photoCard(String name, Node content) {
        var panel = photoPanel(name, content);
        var clip = (javafx.scene.shape.Rectangle) panel.getClip();
        clip.setArcWidth(23);
        clip.setArcHeight(23);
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
        var clip = (javafx.scene.shape.Rectangle) panel.getClip();
        clip.setWidth(w);
        clip.setHeight(h);
    }

    static StackPane mark() {
        var mark = new StackPane(icon("M10 28V13l10-5 10 5v15 M15 28V17l5-2.5 5 2.5v11 M8 30h24 M20 16v14", "#234a40"));
        mark.setMinSize(36, 36);
        mark.setMaxSize(36, 36);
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
