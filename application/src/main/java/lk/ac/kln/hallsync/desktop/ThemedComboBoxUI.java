package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import javax.swing.plaf.basic.BasicComboBoxUI;
import javax.swing.plaf.basic.BasicComboPopup;
import javax.swing.plaf.basic.BasicListUI;
import javax.swing.plaf.basic.ComboPopup;
import java.awt.*;

/** Paint the field and popup with the same palette even when the host theme changes. */
final class ThemedComboBoxUI extends BasicComboBoxUI {
    private final Color field = UIManager.getColor("ComboBox.background");
    private final Color ink = UIManager.getColor("ComboBox.foreground");
    private final Color line = UIManager.getColor("HallSync.border");
    private final Color accent = UIManager.getColor("HallSync.accent");

    @Override public void paint(Graphics context, JComponent control) {
        var g = (Graphics2D) context.create();
        try {
            Theme.smooth(g);
            g.setColor(field);
            g.fillRoundRect(1, 1, control.getWidth()-2, control.getHeight()-2, 14, 14);
            g.setColor(control.isEnabled() && comboBox.hasFocus() ? accent : line);
            g.drawRoundRect(1, 1, control.getWidth()-3, control.getHeight()-3, 14, 14);
        } finally { g.dispose(); }
        super.paint(context, control);
    }
    @Override public void paintCurrentValueBackground(Graphics g, Rectangle bounds, boolean focus) {
        // The full rounded field is already painted in paint().
    }
    @Override protected JButton createArrowButton() {
        var button = new JButton(new Icon() {
            public int getIconWidth() { return 12; }
            public int getIconHeight() { return 8; }
            public void paintIcon(Component c, Graphics context, int x, int y) {
                var g = (Graphics2D) context.create();
                try {
                    Theme.smooth(g);
                    g.setColor(ink);
                    g.setStroke(new BasicStroke(1.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                    g.drawPolyline(new int[]{x+1,x+6,x+11}, new int[]{y+1,y+6,y+1}, 3);
                } finally { g.dispose(); }
            }
        });
        button.setBorder(BorderFactory.createEmptyBorder(5, 9, 5, 9));
        button.setContentAreaFilled(false);
        button.setFocusable(false);
        button.setRequestFocusEnabled(false);
        return button;
    }
    @Override protected ComboPopup createPopup() {
        return new BasicComboPopup(comboBox) {
            private float shade;
            private final Motion reveal = new Motion(this, value -> { shade = (float) value; repaint(); });
            @Override public void show() {
                super.show();
                reveal.play(.85, 0, Motion.CONTROL);
            }
            @Override public void hide() {
                reveal.stop();
                shade = 0;
                super.hide();
            }
            @Override protected void paintChildren(Graphics graphics) {
                super.paintChildren(graphics);
                if (shade <= 0) return;
                var g = (Graphics2D) graphics.create();
                g.setComposite(AlphaComposite.SrcOver.derive(shade));
                g.setColor(accent);
                g.drawRect(0, 0, getWidth() - 1, getHeight() - 1);
                g.dispose();
            }
            @Override protected void configureList() {
                super.configureList();
                list.setUI(new BasicListUI());
                list.setBackground(field);
                list.setForeground(ink);
                list.setSelectionBackground(UIManager.getColor("List.selectionBackground"));
                list.setSelectionForeground(UIManager.getColor("List.selectionForeground"));
                list.setFont(comboBox.getFont());
            }
            @Override protected void configurePopup() {
                super.configurePopup();
                setBackground(field);
                setBorder(BorderFactory.createLineBorder(line));
                scroller.getViewport().setBackground(field);
                Theme.current().styleScroll(scroller);
            }
        };
    }
}
