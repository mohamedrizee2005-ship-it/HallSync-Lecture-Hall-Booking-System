package lk.ac.kln.hallsync.desktop;

import lk.ac.kln.hallsync.model.LookupOption;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.plaf.basic.BasicLabelUI;
import javax.swing.text.JTextComponent;
import java.awt.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;

final class Forms {
    private Forms() { }

    static JPanel column(int gap, Component... controls) {
        var panel = new JPanel();
        panel.setOpaque(false);
        panel.setLayout(new ColumnLayout(gap));
        append(panel, controls);
        return panel;
    }

    static JPanel row(Component... controls) { return wrap(9, 7, controls); }

    static JPanel inline(Component... controls) {
        var panel = new JPanel(new FlowLayout(FlowLayout.LEADING, 8, 2));
        panel.setOpaque(false);
        append(panel, controls);
        return panel;
    }

    static JPanel wrap(int horizontal, int vertical, Component... controls) {
        var panel = new JPanel(new FlowLayout(FlowLayout.LEADING, horizontal, vertical) {
            @Override public Dimension preferredLayoutSize(Container c) {
                int width = c.getWidth();
                if (width == 0 && c.getParent() != null) width = c.getParent().getWidth();
                if (width <= 0) return super.preferredLayoutSize(c);
                var limits = c.getInsets();
                int max = width - limits.left - limits.right - horizontal;
                int used = 0, height = vertical, line = 0;
                for (Component child : c.getComponents()) {
                    if (!child.isVisible()) continue;
                    Dimension size = child.getPreferredSize();
                    if (used > 0 && used + horizontal + size.width > max) {
                        height += line + vertical;
                        used = 0;
                        line = 0;
                    }
                    used += horizontal + size.width;
                    line = Math.max(line, size.height);
                }
                return new Dimension(width, height + line + vertical + limits.top + limits.bottom);
            }
        });
        panel.setOpaque(false);
        append(panel, controls);
        return panel;
    }

    private static final class ColumnLayout implements LayoutManager {
        private final int gap;
        ColumnLayout(int gap) { this.gap = gap; }
        @Override public void addLayoutComponent(String name, Component child) { }
        @Override public void removeLayoutComponent(Component child) { }
        @Override public Dimension minimumLayoutSize(Container parent) { return new Dimension(0, preferredLayoutSize(parent).height); }
        @Override public Dimension preferredLayoutSize(Container parent) {
            var insets = parent.getInsets();
            int available = parent.getWidth() - insets.left - insets.right;
            int height = insets.top + insets.bottom, width = 0;
            for (Component child : parent.getComponents()) if (child.isVisible()) {
                if (available > 0 && (child instanceof JPanel || child instanceof JTextArea) && child.getWidth() != available) child.setSize(available, child.getHeight());
                var size = child.getPreferredSize();
                height += size.height + gap;
                width = Math.max(width, size.width);
            }
            return new Dimension(width + insets.left + insets.right, height);
        }
        @Override public void layoutContainer(Container parent) {
            var insets = parent.getInsets();
            int width = Math.max(0, parent.getWidth() - insets.left - insets.right);
            int y = insets.top;
            for (Component child : parent.getComponents()) if (child.isVisible()) {
                if ((child instanceof JPanel || child instanceof JTextArea) && child.getWidth() != width) child.setSize(width, child.getHeight());
                var size = child.getPreferredSize();
                int actual = (child instanceof AbstractButton && !Boolean.TRUE.equals(((JComponent) child).getClientProperty("hallsync.fillWidth"))) || child instanceof JLabel ? Math.min(width, size.width) : width;
                child.setBounds(insets.left, y, actual, size.height);
                y += size.height + gap;
            }
        }
    }

    static void pad(JComponent c, int all) { pad(c, all, all, all, all); }
    static void pad(JComponent c, int top, int left, int bottom, int right) {
        c.setBorder(BorderFactory.createEmptyBorder(top, left, bottom, right));
    }
    static void append(Container c, Component... controls) {
        for (Component control : controls) c.add(control);
        c.revalidate();
        c.repaint();
    }
    static void replace(Container c, Component... controls) {
        c.removeAll();
        append(c, controls);
    }

    static JPanel field(String name, JComponent input) {
        var label = new JLabel(name);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 12f));
        label.setLabelFor(input instanceof DateField date ? date.editor() : input);
        input.getAccessibleContext().setAccessibleName(name);
        if (input instanceof JTextField entry) styleEntry(entry);
        if (input instanceof JTextArea area) {
            var scroll = new JScrollPane(area);
            scroll.setBorder(BorderFactory.createLineBorder(Theme.color(Theme.current().line)));
            Theme.current().styleScroll(scroll);
            return column(5, label, scroll);
        }
        return column(5, label, input);
    }
    private static void styleEntry(JTextField entry) {
        pad(entry, 8, 11, 8, 11);
        entry.setCaretColor(UIManager.getColor("TextField.foreground"));
        entry.setSelectionColor(UIManager.getColor("List.selectionBackground"));
        entry.setSelectedTextColor(UIManager.getColor("List.selectionForeground"));
        if (entry.getClientProperty("hallsync.focusGlow") != null) return;
        entry.putClientProperty("hallsync.focusGlow", 0.0);
        var focus = new Motion(entry, value -> { entry.putClientProperty("hallsync.focusGlow", value); entry.repaint(); });
        entry.addFocusListener(new java.awt.event.FocusAdapter() {
            @Override public void focusGained(java.awt.event.FocusEvent e) { push(1); }
            @Override public void focusLost(java.awt.event.FocusEvent e) { push(0); }
            private void push(double value) {
                focus.play((Double) entry.getClientProperty("hallsync.focusGlow"), value, Motion.CONTROL);
            }
        });
    }
    static JTextField text(String value) { return new JTextField(value == null ? "" : value, 13); }
    static JTextArea area(String value) {
        var area = new JTextArea(value == null ? "" : value, 3, 22);
        area.setLineWrap(true);
        area.setWrapStyleWord(true);
        return area;
    }
    static JPanel password(String label, JPasswordField secret) {
        var reveal = new JToggleButton("Show");
        Theme.current().compactButton(reveal);
        styleEntry(secret);
        char mask = secret.getEchoChar();
        reveal.getAccessibleContext().setAccessibleName("Show " + label);
        reveal.addActionListener(event -> {
            secret.setEchoChar(reveal.isSelected() ? (char) 0 : mask);
            reveal.setText(reveal.isSelected() ? "Hide" : "Show");
            reveal.getAccessibleContext().setAccessibleName(reveal.getText() + " " + label);
        });
        var line = new JPanel(new BorderLayout(7, 0));
        line.setOpaque(false);
        line.add(secret);
        line.add(reveal, BorderLayout.LINE_END);
        var caption = new JLabel(label);
        caption.setFont(caption.getFont().deriveFont(Font.BOLD, 12f));
        caption.setLabelFor(secret);
        secret.getAccessibleContext().setAccessibleName(label);
        return column(4, caption, line);
    }
    static <T> JComboBox<T> choice(List<T> values, T initial, Function<T, String> label) {
        var box = new JComboBox<T>();
        values.forEach(box::addItem);
        box.setSelectedItem(initial);
        box.setMaximumRowCount(12);
        box.setOpaque(false);
        box.setUI(new ThemedComboBoxUI());
        box.setBorder(BorderFactory.createEmptyBorder(2, 5, 2, 5));
        var cell = new JLabel();
        cell.putClientProperty("html.disable", true);
        cell.setUI(new BasicLabelUI());
        cell.setBorder(BorderFactory.createEmptyBorder(5, 8, 5, 7));
        Color field = UIManager.getColor("ComboBox.background");
        Color ink = UIManager.getColor("ComboBox.foreground");
        Color selectedFill = UIManager.getColor("List.selectionBackground");
        Color selectedInk = UIManager.getColor("List.selectionForeground");
        box.setRenderer((list, item, i, selected, focus) -> {
            cell.setText(item == null ? "" : label.apply(item));
            cell.setFont(list.getFont());
            cell.setEnabled(list.isEnabled());
            cell.setOpaque(i >= 0);
            cell.setBackground(selected ? selectedFill : field);
            cell.setForeground(selected ? selectedInk : ink);
            return cell;
        });
        return box;
    }
    static <T> JComboBox<T> choice(List<T> values, T initial) { return choice(values, initial, Object::toString); }
    static <T> T selected(JComboBox<T> box) {
        int index = box.getSelectedIndex();
        return index < 0 ? null : box.getItemAt(index);
    }
    static JComboBox<LookupOption> lookup(List<LookupOption> options, Integer selected, boolean optional) {
        var box = choice(options, null, LookupOption::label);
        if (optional) box.insertItemAt(new LookupOption(0, "Not selected"), 0);
        box.setSelectedItem(selected == null ? null : options.stream().filter(o -> o.id() == selected).findFirst().orElse(null));
        return box;
    }
    static Integer optional(JComboBox<LookupOption> box) {
        var item = selected(box);
        return item == null || item.id() == 0 ? null : item.id();
    }
    static int required(JComboBox<LookupOption> box, String name) {
        var id = optional(box);
        if (id == null) throw new IllegalArgumentException("Choose " + name + ".");
        return id;
    }
    static int integer(JTextField input, String label) {
        try { return Integer.parseInt(input.getText().strip()); }
        catch (NumberFormatException e) { throw new IllegalArgumentException(label + " must be a whole number."); }
    }
    static LocalTime time(JTextField input) {
        try { return LocalTime.parse(input.getText().strip()); }
        catch (DateTimeException e) { throw new IllegalArgumentException("Enter a time such as 09:00 or 14:30."); }
    }
    static LocalDate date(DateField field) { return field.value(); }
    static void onText(JTextComponent field, Runnable update) {
        field.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { update.run(); }
            public void removeUpdate(DocumentEvent e) { update.run(); }
            public void changedUpdate(DocumentEvent e) { update.run(); }
        });
    }

    /** Date entry plus a keyboard-accessible month picker, with Sri Lankan date formatting. */
    static final class DateField extends JPanel {
        private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("uuuu-MM-dd");
        private final JTextField editor = new JTextField(10);
        DateField(LocalDate initial) {
            super(new BorderLayout(4, 0));
            setOpaque(false);
            styleEntry(editor);
            editor.setToolTipText("Date in YYYY-MM-DD format");
            editor.getAccessibleContext().setAccessibleName("Date, year month day");
            add(editor);
            var choose = new JButton("Calendar");
            Theme.current().compactButton(choose);
            choose.setIcon(Theme.icon("Schedule", Theme.current().accent));
            choose.addActionListener(e -> showCalendar(choose));
            add(choose, BorderLayout.LINE_END);
            setValue(initial);
        }
        JTextField editor() { return editor; }
        void setValue(LocalDate day) { editor.setText(day == null ? "" : FORMAT.format(day)); }
        LocalDate value() {
            try { return LocalDate.parse(editor.getText().strip(), DateTimeFormatter.ISO_LOCAL_DATE); }
            catch (DateTimeException ex) { throw new IllegalArgumentException("Choose a valid date (YYYY-MM-DD)."); }
        }
        void onCommit(Runnable action) { editor.addActionListener(e -> action.run()); }
        private void showCalendar(JButton anchor) {
            YearMonth month;
            try { month = YearMonth.from(value()); }
            catch (IllegalArgumentException ex) { month = YearMonth.from(Workspace.today()); }
            var popup = new JPopupMenu();
            drawMonth(popup, month);
            popup.show(anchor, 0, anchor.getHeight());
        }
        private void drawMonth(JPopupMenu popup, YearMonth month) {
            var theme = Theme.current();
            var previous = new JButton("‹");
            var next = new JButton("›");
            theme.compactButton(previous);
            theme.compactButton(next);
            previous.setToolTipText("Previous month");
            next.setToolTipText("Next month");
            previous.getAccessibleContext().setAccessibleName("Previous month");
            next.getAccessibleContext().setAccessibleName("Next month");
            previous.addActionListener(e -> drawMonth(popup, month.minusMonths(1)));
            next.addActionListener(e -> drawMonth(popup, month.plusMonths(1)));
            var grid = new JPanel(new GridLayout(0, 7, 2, 2));
            grid.setOpaque(false);
            for (String day : List.of("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")) {
                var weekday = theme.label(day, 11, theme.muted, true);
                weekday.setHorizontalAlignment(SwingConstants.CENTER);
                grid.add(weekday);
            }
            for (int i = 1; i < month.atDay(1).getDayOfWeek().getValue(); i++) grid.add(new JLabel());
            JButton focus = null;
            for (int day = 1; day <= month.lengthOfMonth(); day++) {
                var date = month.atDay(day);
                boolean chosen = FORMAT.format(date).equals(editor.getText().strip());
                var cell = new JButton(Integer.toString(day));
                theme.compactButton(cell);
                cell.setSelected(chosen);
                pad(cell, 5, 6, 5, 6);
                cell.setToolTipText(date.equals(Workspace.today()) ? "Today · " + date : date.toString());
                cell.getAccessibleContext().setAccessibleName(date.toString());
                cell.addActionListener(e -> {
                    setValue(date);
                    popup.setVisible(false);
                    editor.requestFocusInWindow();
                    editor.postActionEvent();
                });
                if (focus == null || chosen) focus = cell;
                grid.add(cell);
            }
            popup.removeAll();
            var monthName = theme.label(month.format(DateTimeFormatter.ofPattern("MMMM uuuu", java.util.Locale.ENGLISH)),
                    14, theme.ink, true);
            monthName.setHorizontalAlignment(SwingConstants.CENTER);
            var heading = new JPanel(new BorderLayout(8, 0));
            heading.setOpaque(false);
            heading.add(previous, BorderLayout.WEST);
            heading.add(monthName);
            heading.add(next, BorderLayout.EAST);
            var calendar = column(8, heading, grid);
            calendar.setOpaque(true);
            calendar.setBackground(Theme.color(theme.surface));
            pad(calendar, 10);
            var content = new Transition(calendar, Theme.color(theme.surface));
            popup.setBorder(BorderFactory.createLineBorder(Theme.color(theme.line)));
            popup.add(content);
            popup.pack();
            content.play();
            var selectedDay = focus;
            if (selectedDay != null) SwingUtilities.invokeLater(selectedDay::requestFocusInWindow);
        }
    }
}
