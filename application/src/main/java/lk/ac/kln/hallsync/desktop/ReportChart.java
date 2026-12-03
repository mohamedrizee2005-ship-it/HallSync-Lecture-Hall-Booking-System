package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.*;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Paints report values as supplied, with keyboard and pointer access to each data point. */
final class ReportChart extends JPanel {
    record Point(String label, double value) { }
    private record Hit(Shape area, Point point) { }
    private static final Map<String, String> STATUS_COLORS = Map.of(
            "Approved", "#449a78", "Pending", "#d5ab52", "Completed", "#658cbd",
            "Cancelled", "#8798a2", "Rejected", "#bf7468");
    private final Theme theme;
    private final String title;
    private final List<Point> points;
    private final boolean donut;
    private final double total, maximum;
    private final NumberFormat number = NumberFormat.getNumberInstance(Locale.ENGLISH);
    private final List<Hit> targets = new ArrayList<>();
    private double reveal = 1;
    private int active = -1;
    private final Motion animation = new Motion(this, value -> { reveal = value; repaint(); });

    ReportChart(Theme theme, String title, List<Point> points, boolean donut) {
        this.theme = theme;
        this.title = title;
        this.points = List.copyOf(points);
        this.donut = donut;
        total = points.stream().mapToDouble(Point::value).sum();
        maximum = points.stream().mapToDouble(Point::value).max().orElse(0);
        number.setMaximumFractionDigits(2);
        setOpaque(false);
        setFocusable(true);
        int height = donut ? Math.max(226, 94 + points.size() * 23) : Math.max(156, 86 + points.size() * 26);
        setPreferredSize(new Dimension(donut ? 340 : 368, height));
        getAccessibleContext().setAccessibleName(title);
        getAccessibleContext().setAccessibleDescription(points.isEmpty() ? "No data for this period."
                : "Use the left and right arrow keys to review chart values.");
        bind(KeyEvent.VK_LEFT, "previous-point", -1);
        bind(KeyEvent.VK_RIGHT, "next-point", 1);
        addHierarchyListener(e -> {
            if ((e.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0 && isShowing()) animation.play(0, 1, Motion.DATA);
        });
        addFocusListener(new FocusAdapter() {
            @Override public void focusGained(FocusEvent e) { selectPoint(active < 0 ? 0 : active); }
            @Override public void focusLost(FocusEvent e) { repaint(); }
        });
        ToolTipManager.sharedInstance().registerComponent(this);
    }

    private void bind(int key, String name, int direction) {
        getInputMap().put(KeyStroke.getKeyStroke(key, 0), name);
        getActionMap().put(name, new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { selectPoint(active + direction); }
        });
    }

    private void selectPoint(int position) {
        if (points.isEmpty()) return;
        active = Math.floorMod(position, points.size());
        getAccessibleContext().setAccessibleDescription(describe(points.get(active)));
        repaint();
    }

    private String describe(Point point) { return point.label() + " · " + number.format(point.value()); }

    @Override public String getToolTipText(MouseEvent e) {
        return targets.stream().filter(hit -> hit.area().contains(e.getPoint())).findFirst()
                .map(hit -> describe(hit.point())).orElse(null);
    }

    @Override protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        var g = (Graphics2D) graphics.create();
        try {
            Theme.smooth(g);
            targets.clear();
            g.setColor(Theme.color(theme.ink));
            g.setFont(new Font(Theme.sans(), Font.BOLD, 16));
            g.drawString(fit(g.getFontMetrics(), title, getWidth() - 16), 8, 24);
            g.setFont(new Font(Theme.sans(), Font.PLAIN, 12));
            if (total <= 0 || getWidth() < 100) {
                g.setColor(Theme.color(theme.muted));
                g.drawString(fit(g.getFontMetrics(), "No data for this period.", getWidth() - 16), 8, 54);
            } else if (donut) paintDonut(g);
            else paintBars(g);
            if (hasFocus()) {
                g.setColor(Theme.color(theme.accent));
                g.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 14, 14);
                if (active >= 0) {
                    g.setColor(Theme.color(theme.ink));
                    g.drawString(fit(g.getFontMetrics(), describe(points.get(active)), getWidth() - 16), 8, getHeight() - 11);
                }
            }
        } finally { g.dispose(); }
    }

    private void paintDonut(Graphics2D g) {
        int diameter = Math.min(156, getWidth() * 42 / 100);
        int top = 46;
        var outside = new Ellipse2D.Double(8, top, diameter, diameter);
        var inside = new Ellipse2D.Double(8 + diameter * .205, top + diameter * .205, diameter * .59, diameter * .59);
        var ring = new Area(outside);
        ring.subtract(new Area(inside));
        g.setColor(Theme.color(theme.line));
        g.fill(ring);
        var originalClip = g.getClip();
        g.clip(ring);
        double angle = 90;
        for (Point point : points) {
            double span = 360 * point.value() / total;
            var sector = new Arc2D.Double(8, top, diameter, diameter, angle, -span * reveal, Arc2D.PIE);
            g.setColor(statusColor(point));
            g.fill(sector);
            var target = new Area(sector);
            target.intersect(ring);
            targets.add(new Hit(target, point));
            angle -= span;
        }
        g.setClip(originalClip);
        int center = 8 + diameter / 2;
        g.setColor(Theme.color(theme.ink));
        g.setFont(g.getFont().deriveFont(Font.BOLD, 19f));
        String count = fit(g.getFontMetrics(), number.format(total), (int)(diameter * .52));
        g.drawString(count, center - g.getFontMetrics().stringWidth(count) / 2, top + diameter / 2 + 6);
        g.setFont(g.getFont().deriveFont(Font.PLAIN, 12f));
        int x = diameter + 25, y = 58;
        for (Point point : points) {
            g.setColor(statusColor(point));
            g.fillOval(x, y - 9, 9, 9);
            g.setColor(Theme.color(theme.ink));
            g.drawString(fit(g.getFontMetrics(), describe(point), getWidth() - x - 22), x + 15, y);
            targets.add(new Hit(new Rectangle(x, y - 13, Math.max(0, getWidth() - x), 19), point));
            y += 23;
        }
    }

    private Color statusColor(Point point) { return Theme.color(STATUS_COLORS.getOrDefault(point.label(), theme.accent)); }

    private void paintBars(Graphics2D g) {
        int width = getWidth(), labelWidth = Math.min(96, width / 3), y = 49;
        int valueWidth = points.stream().mapToInt(point -> g.getFontMetrics().stringWidth(number.format(point.value()))).max().orElse(0);
        int track = Math.max(0, width - labelWidth - valueWidth - 26);
        for (Point point : points) {
            g.setColor(Theme.color(theme.line));
            g.fillRoundRect(labelWidth, y, track, 10, 10, 10);
            if (point.value() > 0) {
                g.setColor(Theme.color(theme.accent));
                g.fillRoundRect(labelWidth, y, (int) Math.round(track * point.value() / maximum * reveal), 10, 10, 10);
            }
            g.setColor(Theme.color(theme.ink));
            g.drawString(fit(g.getFontMetrics(), point.label(), labelWidth - 15), 8, y + 10);
            String value = number.format(point.value());
            g.drawString(value, width - g.getFontMetrics().stringWidth(value) - 8, y + 10);
            targets.add(new Hit(new Rectangle(6, y - 6, width - 12, 23), point));
            y += 26;
        }
    }

    static String fit(FontMetrics metrics, String text, int width) {
        if (metrics.stringWidth(text) <= width) return text;
        if (metrics.stringWidth("…") > width) return "";
        int end = text.length();
        while (metrics.stringWidth(text.substring(0, end) + "…") > width)
            end = text.offsetByCodePoints(end, -1);
        return text.substring(0, end) + "…";
    }
}
