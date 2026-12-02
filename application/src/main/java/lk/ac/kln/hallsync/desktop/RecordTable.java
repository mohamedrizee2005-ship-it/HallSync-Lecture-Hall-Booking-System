package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.*;
import java.awt.event.*;
import java.util.List;
import java.util.function.Function;

/** A sortable table with a typed row behind each displayed record. */
final class RecordTable<T> extends JPanel {
    private final JTable table;
    private final JScrollPane scroll;
    private final List<T> records;

    RecordTable(Theme theme, List<T> values, List<String> headings, Function<T, List<String>> cells) {
        super(new BorderLayout());
        records = List.copyOf(values);
        List<List<String>> data = values.stream().map(cells).toList();
        table = new JTable(new AbstractTableModel() {
            @Override public int getRowCount() { return data.size(); }
            @Override public int getColumnCount() { return headings.size(); }
            @Override public String getColumnName(int column) { return headings.get(column); }
            @Override public Object getValueAt(int row, int column) { return data.get(row).get(column); }
        });
        table.setFillsViewportHeight(true);
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(35);
        table.setShowGrid(false);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_ALL_COLUMNS);
        table.setBackground(Theme.color(theme.field));
        table.getTableHeader().setReorderingAllowed(false);
        table.getTableHeader().setDefaultRenderer((source, value, selected, focus, row, column) -> {
            var label = theme.label(String.valueOf(value), 12, theme.ink, true);
            label.setOpaque(true);
            label.setBackground(Theme.color(theme.surface));
            label.setBorder(BorderFactory.createMatteBorder(0, 0, 1, 1, Theme.color(theme.line)));
            label.setHorizontalAlignment(SwingConstants.CENTER);
            return label;
        });
        table.getTableHeader().setPreferredSize(new Dimension(0, 34));
        table.getAccessibleContext().setAccessibleDescription("Select a row and press Enter to open its details.");
        for (int i = 0; i < headings.size(); i++) {
            var column = table.getColumnModel().getColumn(i);
            column.setMinWidth(52);
            boolean status = headings.get(i).equals("Status");
            column.setCellRenderer(new DefaultTableCellRenderer() {
                @Override public Component getTableCellRendererComponent(JTable source, Object value, boolean selected,
                                                                         boolean focus, int row, int index) {
                    super.getTableCellRendererComponent(source, value, selected, focus, row, index);
                    String text = String.valueOf(value);
                    setToolTipText(text);
                    if (status && !selected) {
                        var badge = theme.badge(text);
                        badge.setToolTipText(text);
                        var cell = new JPanel(new FlowLayout(FlowLayout.LEADING, 7, 5));
                        cell.setBackground(Theme.color(row % 2 == 0 ? theme.surface : theme.field));
                        cell.add(badge);
                        return cell;
                    }
                    setBackground(Theme.color(selected ? theme.tint : row % 2 == 0 ? theme.surface : theme.field));
                    setForeground(Theme.color(theme.ink));
                    Forms.pad(this, 0, 8, 0, 8);
                    return this;
                }
            });
        }
        scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.color(theme.line)));
        scroll.getViewport().setBackground(Theme.color(theme.field));
        scroll.setPreferredSize(new Dimension(400, Math.min(375, Math.max(110, 40 + values.size() * 35))));
        add(scroll);
        if (records.isEmpty()) setPlaceholder(theme.paragraph("No matching records."));
    }

    void setPlaceholder(JComponent message) {
        if (!records.isEmpty()) return;
        Forms.pad(message, 10);
        setPreferredSize(new Dimension(400, 105));
        add(message, BorderLayout.SOUTH);
    }

    void wideColumns() {
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        for (int i = 0; i < table.getColumnCount(); i++) {
            var column = table.getColumnModel().getColumn(i);
            column.setPreferredWidth(Math.max(115, table.getColumnName(i).length() * 9));
        }
    }
    JTable component() { return table; }
    T selected() {
        int index = table.getSelectedRow();
        return index < 0 ? null : records.get(table.convertRowIndexToModel(index));
    }
    void onSelect(Runnable action) { table.getSelectionModel().addListSelectionListener(e -> action.run()); }
    void onOpen(Runnable action) {
        table.getInputMap().put(KeyStroke.getKeyStroke(KeyEvent.VK_ENTER, 0), "details");
        table.getActionMap().put("details", new AbstractAction() {
            @Override public void actionPerformed(ActionEvent e) { if (selected() != null) action.run(); }
        });
        table.addMouseListener(new MouseAdapter() {
            @Override public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && SwingUtilities.isLeftMouseButton(e) && table.rowAtPoint(e.getPoint()) >= 0)
                    action.run();
            }
        });
    }
}
