package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Draws the existing status and hall-usage summaries with Java2D. */
final class ReportChart extends JComponent {
    record Point(String label, double value) { }
    private record Hit(Shape shape, Point point) { }
    private static final Map<String, String> STATUS_COLORS = Map.of(
            "Approved", "#459b7a", "Pending", "#d8b36b", "Completed", "#648ec0",
            "Cancelled", "#a0aeb3", "Rejected", "#bd786c");
    private final Theme theme;
    private final String title;
    private final List<Point> points;
    private final boolean pie;
    private final List<Hit> targets = new ArrayList<>();

    ReportChart(Theme theme, String title, List<Point> points, boolean pie) {
        this.theme = theme;
        this.title = title;
        this.points = points;
        this.pie = pie;
        setPreferredSize(new Dimension(pie ? 328 : 365, 245));
        ToolTipManager.sharedInstance().registerComponent(this);
    }

    @Override public String getToolTipText(MouseEvent e) {
        return targets.stream().filter(hit -> hit.shape().contains(e.getPoint())).findFirst()
                .map(hit -> hit.point().label() + " · " + String.format(Locale.ROOT, "%.2f", hit.point().value())).orElse(null);
    }

    @Override protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            Theme.smooth(g);
            targets.clear();
            g.setColor(Theme.color(theme.ink));
            g.setFont(new Font(Theme.sans(), Font.BOLD, 15));
            g.drawString(title, 9, 22);
            g.setFont(new Font(Theme.sans(), Font.PLAIN, 11));
            if (pie) paintPie(g);
            else paintBars(g);
        } finally { g.dispose(); }
    }

    private void paintPie(Graphics2D g) {
        double total = points.stream().mapToDouble(Point::value).sum();
        if (total <= 0) return;
        int diameter = Math.min(161, getWidth() / 2);
        double angle = 90;
        int y = 59;
        for (Point point : points) {
            double extent = 360 * point.value() / total;
            var sector = new Arc2D.Double(8, 42, diameter, diameter, angle, -extent, Arc2D.PIE);
            g.setColor(Theme.color(STATUS_COLORS.getOrDefault(point.label(), "#a0aeb3")));
            g.fill(sector);
            g.fillRoundRect(diameter + 22, y - 10, 11, 11, 3, 3);
            g.setColor(Theme.color(theme.ink));
            g.drawString(point.label() + " · " + (long) point.value(), diameter + 40, y);
            targets.add(new Hit(sector, point));
            angle -= extent;
            y += 23;
        }
    }

    private void paintBars(Graphics2D g) {
        double max = points.stream().mapToDouble(Point::value).max().orElse(1);
        int y = 44;
        for (Point point : points) {
            var bar = new Rectangle(90, y, Math.max(2, (int)((getWidth() - 128) * point.value() / max)), 13);
            g.setColor(Theme.color(theme.accent));
            g.fillRoundRect(bar.x, bar.y, bar.width, bar.height, 5, 5);
            g.setColor(Theme.color(theme.ink));
            String label = point.label().length() > 12 ? point.label().substring(0, 11) + "…" : point.label();
            g.drawString(label, 3, y + 11);
            g.drawString(String.format(Locale.ROOT, "%.1f", point.value()), bar.x + bar.width + 4, y + 11);
            targets.add(new Hit(bar, point));
            y += 23;
        }
    }
}
