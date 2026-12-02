package lk.ac.kln.hallsync.desktop;

import lk.ac.kln.hallsync.model.ReportTable;
import java.awt.*;
import java.awt.print.PageFormat;
import java.awt.print.Printable;

/** Paginate wide reports to fit the printer paper, using both row and column breaks. */
final class ReportPrint implements Printable {
    private final String title;
    private final String caption;
    private final ReportTable report;

    ReportPrint(String title, String caption, ReportTable report) {
        this.title = title;
        this.caption = caption;
        this.report = report;
    }

    @Override public int print(Graphics context, PageFormat page, int index) {
        int width = (int) page.getImageableWidth(), height = (int) page.getImageableHeight();
        if (width < 110 || height < 135 || index < 0 || report.columns().isEmpty()) return NO_SUCH_PAGE;
        int columnsPerPage = Math.max(1, width / 92), rowsPerPage = Math.max(1, (height - 83) / 35);
        int rowPages = Math.max(1, (report.rows().size() + rowsPerPage - 1) / rowsPerPage);
        int firstColumn = index / rowPages * columnsPerPage;
        if (firstColumn >= report.columns().size()) return NO_SUCH_PAGE;
        int firstRow = index % rowPages * rowsPerPage;
        int columns = Math.min(columnsPerPage, report.columns().size() - firstColumn);
        int cellWidth = width / columns;
        var g = (Graphics2D) context.create();
        try {
            g.translate(page.getImageableX(), page.getImageableY());
            g.setColor(Color.BLACK);
            g.setFont(new Font(Theme.sans(), Font.BOLD, 13));
            g.drawString(title, 0, 17);
            g.setFont(new Font(Theme.sans(), Font.PLAIN, 9));
            g.drawString(caption + "  ·  Page " + (index + 1), 0, 36);
            for (int col = 0; col < columns; col++) {
                int position = firstColumn + col;
                cell(g, report.columns().get(position), col * cellWidth, 47, cellWidth, true);
                for (int row = 0; row < rowsPerPage && firstRow + row < report.rows().size(); row++)
                    cell(g, report.rows().get(firstRow + row).get(position), col * cellWidth, 82 + row * 35, cellWidth, false);
            }
        } finally { g.dispose(); }
        return PAGE_EXISTS;
    }

    private void cell(Graphics2D g, String value, int x, int y, int width, boolean header) {
        if (header) {
            g.setColor(Theme.color("#e4efec"));
            g.fillRect(x, y, width, 35);
        }
        g.setColor(Theme.color("#c7d4ce"));
        g.drawRect(x, y, width, 35);
        g.setFont(new Font(Theme.sans(), header ? Font.BOLD : Font.PLAIN, 9));
        g.setColor(Color.BLACK);
        var metrics = g.getFontMetrics();
        String remaining = value == null ? "—" : value.strip();
        for (int line = 0; line < 3 && !remaining.isEmpty(); line++) {
            int fit = remaining.length();
            while (fit > 1 && metrics.stringWidth(remaining.substring(0, fit)) > width - 7) fit--;
            if (fit < remaining.length() && line < 2) {
                int space = remaining.lastIndexOf(' ', fit - 1);
                if (space > 0) fit = space;
            }
            String part = remaining.substring(0, fit);
            if (line == 2 && fit < remaining.length()) {
                while (!part.isEmpty() && metrics.stringWidth(part + "…") > width - 7) part = part.substring(0, part.length() - 1);
                part += "…";
            }
            g.drawString(part, x + 4, y + 10 + 10 * line);
            remaining = remaining.substring(fit).stripLeading();
        }
    }
}
