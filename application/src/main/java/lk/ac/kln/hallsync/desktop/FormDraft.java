package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Keeps ordinary text and selections across theme changes. Password and recovery fields are excluded. */
final class FormDraft {
    private final String view;
    private final Map<String, Object> values = new HashMap<>();

    private FormDraft(String view) { this.view = view; }

    static FormDraft capture(String view, Container contents) {
        var draft = new FormDraft(view);
        visit(contents, control -> {
            String name = control.getAccessibleContext().getAccessibleName();
            if (name == null) return;
            if (control instanceof JTextField text && !(text instanceof JPasswordField) && text.isEditable())
                draft.values.put(name, text.getText());
            if (control instanceof JComboBox<?> box) draft.values.put(name, box.getSelectedItem());
        });
        return draft;
    }

    void restore(String currentView, Container contents) {
        if (!view.equals(currentView)) return;
        visit(contents, control -> {
            String name = control.getAccessibleContext().getAccessibleName();
            if (!values.containsKey(name)) return;
            if (control instanceof JTextField text && !(text instanceof JPasswordField) && text.isEditable())
                text.setText((String) values.get(name));
            if (control instanceof JComboBox<?> box) box.setSelectedItem(values.get(name));
        });
    }

    private static void visit(Container parent, Consumer<JComponent> action) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JTextField || child instanceof JComboBox<?>) action.accept((JComponent) child);
            else if (child instanceof Container nested) visit(nested, action);
        }
    }

    static int scrollValue(Container parent, String name) {
        for (Component child : parent.getComponents()) {
            if (child instanceof JScrollPane pane && name.equals(pane.getName())) return pane.getVerticalScrollBar().getValue();
            if (child instanceof Container nested) {
                int position = scrollValue(nested, name);
                if (position >= 0) return position;
            }
        }
        return -1;
    }
}
