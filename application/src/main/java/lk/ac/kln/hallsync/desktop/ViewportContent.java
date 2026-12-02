package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;

/** A width-tracking viewport so the same form works in both full and compact layouts. */
final class ViewportContent extends JPanel implements Scrollable {
    private final Component child;
    ViewportContent(Component child) {
        super(new BorderLayout());
        this.child = child;
        setOpaque(false);
        add(child);
    }
    @Override public Dimension getPreferredSize() {
        if (getParent() instanceof JViewport viewport && viewport.getWidth() > 0 && child.getWidth() != viewport.getWidth())
            child.setSize(viewport.getWidth(), child.getHeight());
        return child.getPreferredSize();
    }
    @Override public Dimension getPreferredScrollableViewportSize() { return getPreferredSize(); }
    @Override public int getScrollableUnitIncrement(Rectangle area, int orientation, int direction) { return 20; }
    @Override public int getScrollableBlockIncrement(Rectangle area, int orientation, int direction) { return Math.max(20, area.height - 30); }
    @Override public boolean getScrollableTracksViewportWidth() { return true; }
    @Override public boolean getScrollableTracksViewportHeight() {
        return getParent() instanceof JViewport viewport && viewport.getHeight() >= getPreferredSize().height;
    }
}
