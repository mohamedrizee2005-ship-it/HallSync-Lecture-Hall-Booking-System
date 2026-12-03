package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;

/** A brief surface fade. Input and focus remain on the live controls throughout. */
final class Transition extends JPanel {
    private final Color tint;
    private float amount;
    private final Motion motion = new Motion(this, value -> { amount = (float) value; repaint(); });

    Transition(JComponent content, Color tint) {
        super(new BorderLayout());
        this.tint = tint;
        setOpaque(false);
        add(content);
    }

    void play() { motion.play(.24, 0, Motion.PAGE); }

    @Override public void removeNotify() {
        motion.stop();
        amount = 0;
        super.removeNotify();
    }

    @Override protected void paintChildren(Graphics graphics) {
        super.paintChildren(graphics);
        if (amount <= 0) return;
        var g = (Graphics2D) graphics.create();
        g.setComposite(AlphaComposite.SrcOver.derive(amount));
        g.setColor(tint);
        g.fillRect(0, 0, getWidth(), getHeight());
        g.dispose();
    }
}
