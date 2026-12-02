package lk.ac.kln.hallsync;

import javafx.application.Application;
import lk.ac.kln.hallsync.desktop.DesktopApplication;

/** The launcher works from the packaged JAR and from a Java IDE. */
public final class HallSyncApp {
    private HallSyncApp() { }

    public static void main(String[] args) {
        Application.launch(DesktopApplication.class, args);
    }
}
