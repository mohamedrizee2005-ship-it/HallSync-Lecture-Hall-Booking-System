package lk.ac.kln.hallsync.desktop;

import javax.swing.JComponent;
import javax.swing.Timer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.function.DoubleConsumer;

/** One EDT clock serves the visible components that are currently animating. */
final class Motion {
    static final int CONTROL = 140;
    static final int PAGE = 210;
    static final int DATA = 280;
    private static final Set<Motion> ACTIVE = new LinkedHashSet<>();
    private static final Timer CLOCK = new Timer(16, event -> tick());
    private static boolean preference;
    private final JComponent owner;
    private final DoubleConsumer draw;
    private long start;
    private int duration;
    private double from, to;

    Motion(JComponent owner, DoubleConsumer draw) {
        this.owner = owner;
        this.draw = draw;
    }

    static boolean reduced() { return preference || Boolean.getBoolean("hallsync.reducedMotion"); }

    static void setReduced(boolean reduced) {
        preference = reduced;
        if (reduced()) {
            var pending = new ArrayList<>(ACTIVE);
            ACTIVE.clear();
            CLOCK.stop();
            pending.forEach(motion -> motion.draw.accept(motion.to));
        }
    }

    void play(double from, double to, int duration) {
        this.from = from;
        this.to = to;
        this.duration = duration;
        start = System.nanoTime();
        if (reduced() || from == to) {
            stop();
            draw.accept(to);
        } else {
            draw.accept(from);
            ACTIVE.add(this);
            if (!CLOCK.isRunning()) CLOCK.start();
        }
    }

    void stop() {
        ACTIVE.remove(this);
        if (ACTIVE.isEmpty()) CLOCK.stop();
    }

    static double ease(double fraction) {
        double remainder = 1 - Math.clamp(fraction, 0, 1);
        return 1 - remainder * remainder * remainder;
    }

    private static void tick() {
        long now = System.nanoTime();
        for (var motion : new ArrayList<>(ACTIVE)) {
            double fraction = (now - motion.start) / (1_000_000.0 * motion.duration);
            if (!motion.owner.isShowing() || fraction >= 1 || reduced()) {
                motion.stop();
                motion.draw.accept(motion.to);
            } else {
                motion.draw.accept(motion.from + (motion.to - motion.from) * ease(fraction));
            }
        }
    }
}
