package lk.ac.kln.hallsync;

import lk.ac.kln.hallsync.desktop.DesktopApplication;

import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.nio.file.Path;

/** The same entry point works from the packaged JAR and from a Java IDE. */
public final class HallSyncApp {
    private HallSyncApp() { }

    public static void main(String[] args) {
        if (GraphicsEnvironment.isHeadless()) {
            System.err.println("HallSync needs an active desktop display.");
            System.exit(1);
        }
        Path settings = Path.of(args.length == 0 ? "db.local.properties" : args[0]);
        SwingUtilities.invokeLater(() -> new DesktopApplication().start(settings));
    }
}
