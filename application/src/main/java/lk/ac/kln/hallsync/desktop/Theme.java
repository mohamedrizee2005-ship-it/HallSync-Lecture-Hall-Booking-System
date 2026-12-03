package lk.ac.kln.hallsync.desktop;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.Painter;
import javax.swing.plaf.ColorUIResource;
import javax.swing.plaf.basic.BasicButtonUI;
import javax.swing.plaf.basic.BasicCheckBoxUI;
import javax.swing.plaf.basic.BasicScrollBarUI;
import javax.swing.plaf.nimbus.NimbusLookAndFeel;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static lk.ac.kln.hallsync.desktop.Forms.*;

final class Theme {
    private static final Map<String, Color> COLORS = new ConcurrentHashMap<>();
    static final int CONTROL_RADIUS = 14;
    static final int CARD_RADIUS = 24;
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
    private static Color blend(Color left, Color right, float amount) {
        return new Color((int)(left.getRed()*(1-amount)+right.getRed()*amount),
                (int)(left.getGreen()*(1-amount)+right.getGreen()*amount),
                (int)(left.getBlue()*(1-amount)+right.getBlue()*amount));
    }
    static Color color(String hex) { return COLORS.computeIfAbsent(hex, Color::decode); }
    static Theme current() { return (Theme) UIManager.get("HallSync.theme"); }
    private static final String SANS = fontFamily("Segoe UI", "Inter", "SansSerif");
    private static final String SERIF = fontFamily("Georgia", "DejaVu Serif", "Serif");
    static String sans() { return SANS; }
    static String serif() { return SERIF; }
    private static String fontFamily(String... choices) {
        var installed = java.util.List.of(GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames());
        for (String family : choices) if (installed.contains(family)) return family;
        return choices[choices.length - 1];
    }
    void install() {
        // Nimbus caches component painters and their derived colors for each look and feel.
        try { UIManager.setLookAndFeel(new NimbusLookAndFeel()); }
        catch (UnsupportedLookAndFeelException ignored) { }
        UIManager.put("HallSync.theme", this);
        put("Panel.background", paper); put("Label.foreground", ink);
        put("control", surface); put("text", ink); put("nimbusBase", surface);
        put("nimbusLightBackground", field); put("nimbusFocus", accent);
        put("nimbusSelectionBackground", tint); put("nimbusSelectedText", ink);
        for (String control : java.util.List.of("TextField", "PasswordField", "TextArea", "ComboBox", "Table",
                "TableHeader", "List", "Button", "ToggleButton", "CheckBox", "MenuItem", "PopupMenu", "ScrollPane",
                "Viewport", "ToolTip")) {
            put(control + ".background", field);
            put(control + ".foreground", ink);
            UIManager.put(control + ".font", new javax.swing.plaf.FontUIResource(sans(), Font.PLAIN, 13));
        }
        put("Table.alternateRowColor", surface);
        put("Table.selectionBackground", tint); put("Table.selectionForeground", ink);
        put("HallSync.border", line); put("HallSync.accent", accent);
        put("List.selectionBackground", dark ? "#285a50" : "#cde9de"); put("List.selectionForeground", ink);
        put("List[Selected].textBackground", dark ? "#285a50" : "#cde9de");
        put("List[Selected].textForeground", ink);
        put("ToolTip[Enabled].textForeground", ink);
        put("MenuItem[MouseOver].textForeground", ink);
        UIManager.put("ToolTip[Enabled].backgroundPainter", fieldPainter(surface, line));
        UIManager.put("MenuItem[MouseOver].backgroundPainter", fieldPainter(tint, tint));
        for (String name : java.util.List.of("TextField", "PasswordField")) {
            UIManager.put(name + "[Enabled].backgroundPainter", fieldPainter(field, line));
            UIManager.put(name + "[Focused].backgroundPainter", fieldPainter(field, accent));
            UIManager.put(name + "[Disabled].backgroundPainter", fieldPainter(surface, line));
            put(name + ".caretForeground", ink);
            put(name + ".selectionForeground", ink);
            put(name + ".selectionBackground", tint);
        }
    }
    private Painter<JComponent> fieldPainter(String fill, String border) {
        return (g, component, w, h) -> {
            var paint = (Graphics2D) g.create();
            try {
                smooth(paint);
                paint.setColor(color(fill));
                paint.fillRoundRect(1, 1, w-2, h-2, CONTROL_RADIUS, CONTROL_RADIUS);
                paint.setColor(color(border));
                paint.setStroke(new BasicStroke(component.hasFocus() ? 1.4f : 1f));
                paint.drawRoundRect(1, 1, w-3, h-3, CONTROL_RADIUS, CONTROL_RADIUS);
                if (component.getClientProperty("hallsync.focusGlow") instanceof Double glow && glow > 0) {
                    paint.setComposite(AlphaComposite.SrcOver.derive((float)(glow * .23)));
                    paint.setColor(color(accent));
                    paint.setStroke(new BasicStroke(2f));
                    paint.drawRoundRect(3, 3, w-7, h-7, CONTROL_RADIUS - 3, CONTROL_RADIUS - 3);
                }
            } finally { paint.dispose(); }
        };
    }

    void paintBackdrop(Graphics context, int width, int height) {
        if (width < 1 || height < 1) return;
        var g = (Graphics2D) context.create();
        try {
            smooth(g);
            g.setPaint(new GradientPaint(0, 0, color(paper), width, height, color(dark ? "#183431" : "#e4efec")));
            g.fillRect(0, 0, width, height);
            g.setColor(dark ? new Color(121,217,184,18) : new Color(28,112,89,21));
            g.setStroke(new BasicStroke(1.2f));
            for (int ring = 0; ring < 7; ring++) {
                int diameter = 150 + ring * 38;
                g.drawOval(width - diameter / 2, 42 - diameter / 2, diameter, diameter);
            }
        } finally { g.dispose(); }
    }

    private void put(String key, String hex) { UIManager.put(key, new ColorUIResource(color(hex))); }
    JLabel label(String text, int size, String color, boolean bold) {
        var label = new JLabel(text);
        label.putClientProperty("html.disable", true);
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
        var button = new JButton(text);
        styleButton(button, active ? navSoft : nav, navSoft, "#ecf5f0", nav, active, false);
        button.addActionListener(e -> action.run());
        button.putClientProperty("hallsync.fillWidth", true);
        button.setIcon(icon);
        button.setIconTextGap(10);
        button.setHorizontalAlignment(SwingConstants.LEADING);
        return button;
    }
    private JButton styledButton(String label, String fill, String hot, String foreground, String edge, Runnable action) {
        var button = new JButton(label);
        styleButton(button, fill, hot, foreground, edge, false, false);
        button.addActionListener(e -> action.run());
        return button;
    }
    void compactButton(AbstractButton button) {
        styleButton(button, surface, tint, ink, line, false, true);
    }
    private void styleButton(AbstractButton button, String fill, String hot, String foreground, String edge,
                             boolean currentPage, boolean compact) {
        var state = new double[3];
        var hoverMotion = new Motion(button, value -> { state[0] = value; button.repaint(); });
        var pressMotion = new Motion(button, value -> { state[1] = value; button.repaint(); });
        button.setUI(new BasicButtonUI() {
            @Override public void paint(Graphics context, JComponent control) {
                var g = (Graphics2D) context.create();
                int width = control.getWidth(), height = control.getHeight();
                try {
                    smooth(g);
                    var model = button.getModel();
                    Color base = model.isSelected() ? color(tint) : blend(color(fill), color(hot), (float) state[0]);
                    if (!button.isEnabled()) base = blend(color(fill), color(surface), .75f);
                    int offset = (int) Math.round(state[1]);
                    g.setColor(new Color(0, 0, 0, dark ? 48 : 20));
                    g.fillRoundRect(1, 3, width - 2, height - 3, CONTROL_RADIUS, CONTROL_RADIUS);
                    g.setPaint(new GradientPaint(0, 1, base, 0, Math.max(2, height - 3),
                            blend(base, Color.BLACK, (float) (.045 + state[1] * .1))));
                    g.fillRoundRect(1, 1 + offset, width - 2, height - 4 - offset, CONTROL_RADIUS, CONTROL_RADIUS);
                    g.setColor(color(button.hasFocus() || model.isSelected() ? accent : edge));
                    g.setStroke(new BasicStroke(button.hasFocus() ? 2f : 1f));
                    g.drawRoundRect(1, 1 + offset, width - 3, height - 5 - offset, CONTROL_RADIUS, CONTROL_RADIUS);
                    if (currentPage) {
                        g.setColor(color("#79d9b8"));
                        int marker = (int) Math.round(Math.max(0, height - 19) * state[2]);
                        g.fillRoundRect(4, (height - marker) / 2, 3, marker, 3, 3);
                    }
                } finally { g.dispose(); }
                super.paint(context, control);
            }
        });
        button.putClientProperty("html.disable", true);
        button.setOpaque(false);
        button.setContentAreaFilled(false);
        button.setFocusPainted(false);
        button.setRolloverEnabled(true);
        if (currentPage) {
            var indicator = new Motion(button, value -> { state[2] = value; button.repaint(); });
            button.addHierarchyListener(e -> {
                if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && button.isShowing())
                    indicator.play(0, 1, Motion.PAGE);
            });
        }
        button.addChangeListener(e -> {
            var model = button.getModel();
            if (button.isShowing()) {
                hoverMotion.play(state[0], model.isRollover() && button.isEnabled() ? 1 : 0, Motion.CONTROL);
                pressMotion.play(state[1], model.isArmed() && model.isPressed() ? 1 : 0, Motion.CONTROL);
            }
        });
        button.setFont(new Font(sans(), Font.BOLD, 13));
        button.setForeground(color(foreground));
        pad(button, compact ? 6 : 9, compact ? 9 : 13, compact ? 6 : 9, compact ? 9 : 13);
        button.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    }
    JCheckBox checkBox(String label) {
        var check = new JCheckBox(label);
        check.setUI(new BasicCheckBoxUI());
        check.putClientProperty("html.disable", true);
        check.setOpaque(false);
        check.setForeground(color(ink));
        check.setFont(new Font(sans(), Font.PLAIN, 13));
        var mark = new Icon() {
            public int getIconWidth() { return 19; }
            public int getIconHeight() { return 19; }
            public void paintIcon(Component component, Graphics context, int x, int y) {
                var g = (Graphics2D) context.create();
                try {
                    smooth(g);
                    boolean selected = check.isSelected();
                    g.setColor(color(selected ? accent : field));
                    g.fillRoundRect(x + 1, y + 1, 17, 17, 6, 6);
                    g.setColor(color(check.hasFocus() || check.getModel().isRollover() ? accent : line));
                    g.setStroke(new BasicStroke(check.hasFocus() ? 2f : 1f));
                    g.drawRoundRect(x + 1, y + 1, 17, 17, 6, 6);
                    if (selected) {
                        g.setColor(color(onAccent));
                        g.setStroke(new BasicStroke(2, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                        g.drawPolyline(new int[]{x + 5, x + 8, x + 14}, new int[]{y + 9, y + 13, y + 6}, 3);
                    }
                } finally { g.dispose(); }
            }
        };
        check.setIcon(mark);
        check.setSelectedIcon(mark);
        check.setIconTextGap(7);
        check.setRolloverEnabled(true);
        return check;
    }
    void styleScroll(JScrollPane pane) {
        for (var bar : new JScrollBar[]{pane.getVerticalScrollBar(), pane.getHorizontalScrollBar()}) {
            if (bar == null) continue;
            bar.setUI(new BasicScrollBarUI() {
                @Override protected JButton createDecreaseButton(int orientation) { return spacer(); }
                @Override protected JButton createIncreaseButton(int orientation) { return spacer(); }
                private JButton spacer() {
                    var button = new JButton();
                    button.setPreferredSize(new Dimension());
                    button.setFocusable(false);
                    return button;
                }
                @Override protected void paintTrack(Graphics g, JComponent c, Rectangle bounds) { }
                @Override protected void paintThumb(Graphics context, JComponent c, Rectangle bounds) {
                    if (!c.isEnabled() || bounds.isEmpty()) return;
                    var g = (Graphics2D) context.create();
                    try {
                        smooth(g);
                        g.setColor(color(isThumbRollover() ? accent : dark ? "#55746e" : "#9aafa6"));
                        g.fillRoundRect(bounds.x + 3, bounds.y + 3, bounds.width - 6, bounds.height - 6, 8, 8);
                    } finally { g.dispose(); }
                }
            });
            bar.setOpaque(false);
            bar.setPreferredSize(bar.getOrientation() == JScrollBar.VERTICAL ? new Dimension(12, 0) : new Dimension(0, 12));
        }
    }
    JPanel card(Component... content) {
        var card = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics graphics) {
                var g = (Graphics2D) graphics.create();
                smooth(g);
                int w = getWidth(), h = getHeight();
                if (w < 4 || h < 8) { g.dispose(); return; }
                for (int i = 5; i >= 1; i--) {
                    g.setColor(new Color(0,0,0,dark ? 24 : 10));
                    g.fillRoundRect(i-1, i, w-i*2+1, h-i, CARD_RADIUS, CARD_RADIUS);
                }
                Color top = color(dark ? "#203942" : "#ffffff");
                g.setPaint(new GradientPaint(0,0,top,w,h,color(surface)));
                g.fillRoundRect(0, 0, w-1, h-5, CARD_RADIUS, CARD_RADIUS);
                g.setColor(color(line));
                g.drawRoundRect(0, 0, w-1, h-6, CARD_RADIUS, CARD_RADIUS);
                g.setColor(dark ? new Color(121,217,184,80) : new Color(28,112,89,51));
                g.drawLine(20,1,Math.min(w-20,110),1);
                g.dispose();
            }
        };
        card.setOpaque(false);
        pad(card, 16);
        card.add(column(9, content));
        return card;
    }
    JComponent skeleton(String label) {
        var bars = new JPanel() {
            private float appear = 1;
            private final Motion enter = new Motion(this, value -> { appear = (float) value; repaint(); });
            {
                setOpaque(false);
                setPreferredSize(new Dimension(200, 67));
                addHierarchyListener(e -> {
                    if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) enter.play(.35, 1, Motion.PAGE);
                });
            }
            @Override protected void paintComponent(Graphics context) {
                var g = (Graphics2D) context.create();
                try {
                    smooth(g);
                    g.setComposite(AlphaComposite.SrcOver.derive(appear));
                    g.setColor(color(tint));
                    g.fillRoundRect(0, 5, Math.min(getWidth(), 212), 13, 10, 10);
                    g.setColor(color(line));
                    g.fillRoundRect(0, 28, Math.min(getWidth(), 365), 8, 7, 7);
                    g.fillRoundRect(0, 47, Math.min(getWidth(), 274), 8, 7, 7);
                } finally { g.dispose(); }
            }
        };
        return card(paragraph(label), bars);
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
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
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
                    case "Menu" -> { for (int y1 = 5; y1 < 18; y1 += 5) g.drawLine(3, y1, 17, y1); }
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
