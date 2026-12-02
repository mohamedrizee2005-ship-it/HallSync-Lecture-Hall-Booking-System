package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;

/** A brief tint fade on navigation, with no intermediate UI or extra buffers. */
final class Transition extends JPanel {
    private final Color tint;
    private long started;
    private final Timer timer;

    Transition(JComponent content, Color tint) {
        super(new BorderLayout());
        this.tint = tint;
        add(content);
        timer = new Timer(15, e -> {
            if (elapsed() >= 1 || !isShowing()) ((Timer)e.getSource()).stop();
            repaint();
        });
    }

    void play() {
        if (Boolean.getBoolean("hallsync.reducedMotion")) return;
        started = System.nanoTime();
        timer.start();
    }

    private float elapsed() { return Math.min(1, (System.nanoTime() - started) / 145_000_000f); }

    @Override protected void paintChildren(Graphics graphics) {
        super.paintChildren(graphics);
        float overlay = (1 - elapsed()) * .13f;
        if (overlay <= 0) return;
        var g = (Graphics2D) graphics.create();
        g.setComposite(AlphaComposite.SrcOver.derive(overlay));
        g.setColor(tint);
        g.fillRect(0, 0, getWidth(), getHeight());
        g.dispose();
    }
}
