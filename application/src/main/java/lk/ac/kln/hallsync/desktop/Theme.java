package lk.ac.kln.hallsync.desktop;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.border.AbstractBorder;
import javax.swing.plaf.ColorUIResource;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

import static lk.ac.kln.hallsync.desktop.Forms.*;

final class Theme {
    private static final Map<String, BufferedImage> IMAGES = new HashMap<>();
    final boolean dark;
    final String paper, surface, ink, muted, line, field, nav, navSoft, accent, hover, onAccent, tint, gold, rose;
    Theme(boolean dark) {
        this.dark = dark;
        paper = dark ? "#0e1c24" : "#f4f6f2"; surface = dark ? "#172b35" : "#ffffff";
        ink = dark ? "#edf4f1" : "#172f32"; muted = dark ? "#b0c3c2" : "#4d6566";
        line = dark ? "#344d55" : "#ccdad4"; field = dark ? "#10232d" : "#fbfcfa";
        nav = dark ? "#0b1921" : "#122c32"; navSoft = dark ? "#21403f" : "#254741";
        accent = dark ? "#79d9b8" : "#1c7059"; hover = dark ? "#96e4c9" : "#155a48";
        onAccent = dark ? "#0a3027" : "#ffffff"; tint = dark ? "#204138" : "#e3f1e9";
        gold = dark ? "#f1d494" : "#79530d"; rose = dark ? "#ffb6a9" : "#944237";
    }
    static Color color(String hex) { return Color.decode(hex); }
    static String sans() { return fontFamily("Segoe UI", "Inter", "SansSerif"); }
    static String serif() { return fontFamily("Georgia", "DejaVu Serif", "Serif"); }
    private static String fontFamily(String... choices) {
        var installed = java.util.List.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String family : choices) if (installed.contains(family)) return family;
        return choices[choices.length - 1];
    }
    void install() {
        put("Panel.background", paper); put("Label.foreground", ink);
        put("control", surface); put("text", ink); put("nimbusBase", surface);
        put("nimbusLightBackground", field); put("nimbusFocus", accent);
        put("nimbusSelectionBackground", tint); put("nimbusSelectedText", ink);
        for (String control : java.util.List.of("TextField", "PasswordField", "TextArea", "ComboBox", "Table",
                "TableHeader", "List", "Button", "ToggleButton", "CheckBox", "MenuItem", "PopupMenu", "ScrollPane", "Viewport")) {
            put(control + ".background", field);
            put(control + ".foreground", ink);
            UIManager.put(control + ".font", new javax.swing.plaf.FontUIResource(sans(), Font.PLAIN, 13));
        }
        put("Table.alternateRowColor", surface);
        put("Table.selectionBackground", tint); put("Table.selectionForeground", ink);
    }
    private void put(String key, String hex) { UIManager.put(key, new ColorUIResource(color(hex))); }
    JLabel label(String text, int size, String color, boolean bold) {
        var label = new JLabel(text);
        label.setFont(new Font(sans(), bold ? Font.BOLD : Font.PLAIN, size));
        label.setForeground(color(color));
        return label;
    }
    JTextArea paragraph(String text) {
        var note = new JTextArea(text);
        note.setUI(new javax.swing.plaf.basic.BasicTextAreaUI());
        note.setEditable(false); note.setFocusable(false); note.setOpaque(false);
        note.setLineWrap(true); note.setWrapStyleWord(true);
        note.setFont(new Font(sans(), Font.PLAIN, 14));
        note.setForeground(color(muted));
        note.setBorder(null);
        return note;
    }
    JLabel title(String text) { return label(text, 29, ink, true); }
    JLabel eyebrow(String text) { return label(text, 11, accent, true); }
    JButton button(String label, boolean primary, Runnable action) {
        return styledButton(label, primary ? accent : surface, primary ? hover : tint,
                primary ? onAccent : ink, primary ? accent : line, action);
    }
    JButton link(String label, Runnable action) { return styledButton(label, surface, tint, accent, line, action); }
    JButton nav(String text, Icon icon, boolean active, Runnable action) {
        var button = styledButton(text, active ? navSoft : nav, navSoft, "#ecf5f0", active ? "#72bc9d" : nav, action);
        button.putClientProperty("hallsync.fillWidth", true);
        button.setIcon(icon);
        button.setIconTextGap(10);
        button.setHorizontalAlignment(SwingConstants.LEADING);
        return button;
    }
    private JButton styledButton(String label, String fill, String hot, String foreground, String edge, Runnable action) {
        var button = new JButton(label) {
            @Override protected void paintComponent(Graphics graphics) {
                Graphics2D g = (Graphics2D) graphics.create();
                smooth(g);
                g.setColor(color(getModel().isRollover() ? hot : fill));
                g.fillRoundRect(1, 1, getWidth() - 2, getHeight() - 2, 10, 10);
                g.setColor(color(isFocusOwner() ? accent : edge));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setFont(new Font(sans(), Font.BOLD, 13));
        button.setForeground(color(foreground));
        pad(button, 9, 13, 9, 13);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        button.addActionListener(e -> action.run());
        return button;
    }
    JPanel card(Component... content) {
        var card = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                smooth(g);
                g.setColor(color(dark ? "#0a151b" : "#e9efeb"));
                g.fillRoundRect(0, 2, getWidth() - 1, getHeight() - 2, 18, 18);
                g.setColor(color(surface));
                g.fillRoundRect(0, 0, getWidth() - 1, getHeight() - 3, 18, 18);
                g.setColor(color(line));
                g.drawRoundRect(0, 0, getWidth() - 1, getHeight() - 3, 18, 18);
                g.dispose();
            }
        };
        card.setOpaque(false);
        pad(card, 16);
        card.add(column(9, content));
        return card;
    }
    JLabel badge(String status) {
        String text = switch (status) {
            case "Approved", "Active", "Available", "Resolved", "Configured" -> accent;
            case "Rejected", "Inactive" -> rose;
            case "Pending", "Open", "Maintenance" -> gold;
            default -> muted;
        };
        String background = switch (status) {
            case "Rejected", "Inactive" -> dark ? "#452e31" : "#fae7e2";
            case "Pending", "Open", "Maintenance" -> dark ? "#453922" : "#fbefd1";
            default -> tint;
        };
        var chip = new JLabel(status) {
            @Override protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                smooth(g); g.setColor(color(background));
                g.fillRoundRect(0, 0, getWidth(), getHeight(), 15, 15);
                g.dispose();
                super.paintComponent(graphics);
            }
        };
        chip.setFont(new Font(sans(), Font.BOLD, 11));
        chip.setForeground(color(text)); pad(chip, 4, 9, 4, 9);
        return chip;
    }
    static BufferedImage photo(String name) {
        return IMAGES.computeIfAbsent(name, key -> {
            try (var stream = Theme.class.getResourceAsStream("/images/" + key)) {
                if (stream == null) throw new IOException("Missing campus image " + key);
                return ImageIO.read(stream);
            } catch (IOException e) { throw new IllegalStateException(e); }
        });
    }
    static JPanel photoCard(String name, Component content, int height) {
        var panel = photoPanel(name, content, true);
        panel.setPreferredSize(new Dimension(250, height));
        return panel;
    }
    static JPanel photoPanel(String name, Component content, boolean rounded) {
        var image = photo(name);
        var panel = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                smooth(g);
                int w = getWidth(), h = getHeight();
                if (rounded) g.clip(new RoundRectangle2D.Double(0, 0, w, h, 20, 20));
                double scale = Math.max((double) w / image.getWidth(), (double) h / image.getHeight());
                int iw = (int)Math.ceil(image.getWidth() * scale), ih = (int)Math.ceil(image.getHeight() * scale);
                g.drawImage(image, (w - iw)/2, (h - ih)/2, iw, ih, null);
                g.setPaint(new GradientPaint(0, 0, new Color(7,24,32,211), w, h, new Color(8,30,34,113)));
                g.fillRect(0, 0, w, h);
                g.dispose();
            }
        };
        panel.setOpaque(false);
        panel.add(content);
        return panel;
    }
    static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
    }
    static Icon icon(String kind, String hex) {
        return new Icon() {
            public int getIconWidth() { return 20; }
            public int getIconHeight() { return 20; }
            public void paintIcon(Component c, Graphics graphics, int x, int y) {
                var g = (Graphics2D)graphics.create();
                g.translate(x, y); smooth(g); g.setColor(color(hex)); g.setStroke(new BasicStroke(1.5f));
                switch (kind) {
                    case "Find a hall" -> { g.drawOval(2, 2, 11, 11); g.drawLine(12, 12, 18, 18); }
                    case "Schedule" -> { g.drawRoundRect(2, 4, 16, 14, 3, 3); g.drawLine(3, 8, 17, 8); g.drawLine(6, 2, 6, 6); g.drawLine(14, 2, 14, 6); }
                    case "Booking approvals", "Account approvals" -> { g.drawRoundRect(2, 2, 16, 16, 4, 4); g.drawLine(5, 10, 9, 14); g.drawLine(9, 14, 15, 6); }
                    case "Reports" -> { g.drawLine(2, 18, 18, 18); g.drawLine(5, 15, 5, 10); g.drawLine(10, 15, 10, 6); g.drawLine(15, 15, 15, 2); }
                    case "People" -> { g.drawOval(7, 2, 6, 6); g.drawArc(3, 10, 14, 13, 0, 180); }
                    case "Sign out" -> { g.drawRect(2, 3, 9, 14); g.drawLine(7, 10, 18, 10); g.drawLine(14, 6, 18, 10); g.drawLine(14, 14, 18, 10); }
                    case "Campus manager", "Mark" -> { g.drawPolygon(new int[]{2,10,18,18,2}, new int[]{8,2,8,18,18}, 5); g.drawRect(8, 10, 4, 8); }
                    default -> { g.drawRoundRect(3, 2, 14, 16, 3, 3); for (int y1 = 6; y1 <= 14; y1 += 4) g.drawLine(6, y1, 14, y1); }
                }
                g.dispose();
            }
        };
    }
    static JLabel mark() {
        var mark = new JLabel(icon("Mark", "#234a40"), SwingConstants.CENTER);
        mark.setOpaque(true); mark.setBackground(color("#d5dfc1"));
        mark.setPreferredSize(new Dimension(36, 36));
        return mark;
    }
}
