package lk.ac.kln.hallsync.desktop;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import lk.ac.kln.hallsync.DatabaseConfig;
import lk.ac.kln.hallsync.DatabaseConnectionFactory;
import lk.ac.kln.hallsync.model.BookingType;
import lk.ac.kln.hallsync.model.LookupOption;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Exercises actual JavaFX scenes and controls using the disposable MySQL fixture. */
public final class DesktopIntegrationCheck {
    private static Stage stage;
    private static DesktopApplication application;

    public static void main(String[] args) throws Exception {
        if (!"1".equals(System.getenv("HALLSYNC_RUN_INTEGRATION_TESTS"))) throw new IllegalStateException("Explicit test enablement required.");
        Path config = Path.of(args[0]);
        var connection = new DatabaseConnectionFactory(DatabaseConfig.load(config));
        try (var db = connection.open()) {
            if (!db.getCatalog().startsWith("hallsync_connection_")) throw new IllegalStateException("Disposable schema required.");
        }
        Platform.startup(() -> Platform.setImplicitExit(false));
        Path fresh = Files.createTempDirectory("hallsync-desktop-check-").resolve("db.local.properties");
        try {
            open(fresh);
            await(() -> button("Test & connect").isPresent());
            check(!Files.exists(fresh), "Native first-start form leaves private settings untouched");
            capture("connection");
            open(config);
            await(() -> enabled("Sign in to HallSync"));
            capture("signin");
            login("ci_admin");
            for (String name : List.of("Booking approvals", "Account approvals", "Campus manager", "Hall care", "People", "Reports")) {
                click(name);
                await(() -> enabled(name) && controls(TableView.class).stream().anyMatch(Node::isVisible));
                check(true, "JavaFX administrator opens " + name);
            }
            capture("reports");
            click("Kelaniya campus");
            await(() -> controls(Hyperlink.class).stream().anyMatch(h -> h.getText().equals("Campus map")));
            check(true, "Campus reference directory opens");
            click("Light mode");
            await(() -> enabled("Dark mode"));
            capture("light");
            click("Dark mode");
            await(() -> enabled("Light mode"));
            click("Sign out");
            login("ci_student");
            check(fx(() -> button("My bookings").isEmpty() && button("Account approvals").isEmpty()), "Student navigation excludes requester and administration actions");
            click("Schedule");
            await(() -> enabled("Export week (.ics)"));
            check(true, "Student timetable and calendar export action load");
            click("Find a hall");
            await(() -> enabled("Check availability"));
            click("Check availability");
            await(() -> enabled("Check availability"));
            check(fx(() -> button("View space").isPresent()), "Availability search shows matching halls");
            click("Sign out");
            login("ci_lecturer");
            check(fx(() -> button("My bookings").isPresent() && button("Booking approvals").isEmpty()), "Lecturer navigation allows requests and excludes administration");
            click("My bookings");
            await(() -> enabled("New booking"));
            click("New booking");
            await(() -> dialogButton("Continue").isPresent());
            fx(() -> {
                var chooser = dialogControls(ComboBox.class).stream().filter(c -> "Lecture hall".equals(c.getAccessibleText())).findFirst().orElseThrow();
                chooser.getSelectionModel().selectFirst();
                var day = dialogControls(DatePicker.class).getFirst();
                day.setValue(Workspace.today().plusDays(91));
                return null;
            });
            dialogClick("Continue");
            fx(() -> {
                var type = dialogControls(ComboBox.class).stream().filter(c -> "Session type".equals(c.getAccessibleText())).findFirst().orElseThrow();
                type.getSelectionModel().select(BookingType.Event);
                dialogControls(TextArea.class).getFirst().setText("Native JavaFX verification request");
                return null;
            });
            dialogClick("Continue");
            await(() -> dialogControls(Label.class).stream().anyMatch(l -> l.getText().equals("3 / REVIEW")));
            dialogClick("Send request");
            await(() -> enabled("New booking") && controls(TableView.class).stream().flatMap(t -> t.getItems().stream())
                    .anyMatch(item -> item instanceof lk.ac.kln.hallsync.model.Booking booking
                            && booking.purpose().equals("Native JavaFX verification request")
                            && booking.status() == lk.ac.kln.hallsync.model.BookingStatus.Pending));
            check(true, "Native three-step booking form saves a Pending booking");
            capture("lecturer-bookings");
            click("Sign out");
            login("ci_admin");
            click("Booking approvals");
            await(() -> controls(TableView.class).stream().flatMap(t -> t.getItems().stream())
                    .anyMatch(item -> item instanceof lk.ac.kln.hallsync.model.Booking booking
                            && booking.purpose().equals("Native JavaFX verification request")));
            fx(() -> {
                var table = controls(TableView.class).getFirst();
                for (int i = 0; i < table.getItems().size(); i++) {
                    Object item = table.getItems().get(i);
                    if (item instanceof lk.ac.kln.hallsync.model.Booking booking
                            && booking.purpose().equals("Native JavaFX verification request")) table.getSelectionModel().select(i);
                }
                return null;
            });
            click("Booking details");
            await(() -> dialogButton("Approve").isPresent());
            dialogClick("Approve");
            await(() -> dialogControls(TextArea.class).stream().anyMatch(a -> "Review note".equals(a.getAccessibleText())));
            fx(() -> { dialogControls(TextArea.class).getFirst().setText("Verified with the native desktop controls."); return null; });
            dialogClick("Approve");
            await(() -> controls(Label.class).stream().anyMatch(l -> l.getText().equals("Booking approved.")));
            check(true, "Native administrator can approve the lecturer’s Pending request");
        } finally {
            fx(() -> { if (application != null) application.stop(); if (stage != null) stage.close(); return null; });
            Platform.exit();
            Files.deleteIfExists(fresh);
            Files.deleteIfExists(fresh.getParent());
        }
    }

    private static void open(Path path) throws Exception {
        fx(() -> {
            if (application != null) application.stop();
            if (stage != null) stage.close();
            stage = new Stage();
            application = new DesktopApplication();
            application.start(stage, path);
            return null;
        });
    }

    private static void login(String username) throws Exception {
        await(() -> enabled("Sign in to HallSync"));
        fx(() -> {
            controls(TextField.class).stream().filter(f -> "Username".equals(f.getAccessibleText())).findFirst().orElseThrow().setText(username);
            controls(PasswordField.class).getFirst().setText(System.getenv("HALLSYNC_APPLICATION_TEST_PASSWORD"));
            return null;
        });
        click("Sign in to HallSync");
        await(() -> enabled("Sign out") && enabled("View schedule"));
        check(true, "JavaFX sign-in opens the workspace for " + username);
    }

    private static void click(String name) throws Exception {
        await(() -> enabled(name));
        fx(() -> { button(name).orElseThrow().fire(); return null; });
    }

    private static void dialogClick(String name) throws Exception {
        fx(() -> { dialogButton(name).orElseThrow().fire(); return null; });
    }

    private static Optional<Button> button(String name) {
        return controls(Button.class).stream().filter(b -> name.equals(b.getText()) && b.isVisible()).findFirst();
    }

    private static Optional<Button> dialogButton(String name) {
        return dialogControls(Button.class).stream().filter(b -> name.equals(b.getText()) && b.isVisible()).findFirst();
    }

    private static boolean enabled(String name) { return button(name).filter(b -> !b.isDisabled()).isPresent(); }

    private static <T extends Node> List<T> controls(Class<T> type) { return descendants(stage.getScene().getRoot(), type); }

    private static <T extends Node> List<T> dialogControls(Class<T> type) {
        return Window.getWindows().stream().filter(w -> w != stage && w instanceof Stage && w.isShowing())
                .flatMap(w -> descendants(w.getScene().getRoot(), type).stream()).toList();
    }

    private static <T extends Node> List<T> descendants(Node start, Class<T> type) {
        var found = new LinkedHashSet<T>();
        visit(start, type, found);
        return List.copyOf(found);
    }

    private static <T extends Node> void visit(Node node, Class<T> type, Set<T> found) {
        if (type.isInstance(node)) found.add(type.cast(node));
        if (node instanceof ScrollPane scroll && scroll.getContent() != null) visit(scroll.getContent(), type, found);
        if (node instanceof Parent parent) parent.getChildrenUnmodifiable().forEach(n -> visit(n, type, found));
    }

    private static void await(BooleanSupplier condition) throws Exception {
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(18);
        while (System.nanoTime() < until) {
            if (fx(condition::getAsBoolean)) return;
            Thread.sleep(60);
        }
        throw new AssertionError("Expected screen did not become ready. Visible controls: " + fx(() ->
                controls(Label.class).stream().filter(Node::isVisible).map(Label::getText).filter(Objects::nonNull).distinct().limit(20).toList()));
    }

    private static <T> T fx(Callable<T> action) throws Exception {
        var future = new FutureTask<>(action);
        Platform.runLater(future);
        return future.get(20, TimeUnit.SECONDS);
    }

    private static void capture(String name) throws Exception {
        fx(() -> {
            var source = stage.getScene().snapshot(null);
            int width = (int) source.getWidth(), height = (int) source.getHeight();
            var image = new BufferedImage(width,height,BufferedImage.TYPE_INT_ARGB);
            int[] pixels = new int[width * height];
            source.getPixelReader().getPixels(0, 0, width, height, javafx.scene.image.PixelFormat.getIntArgbInstance(), pixels, 0, width);
            image.setRGB(0,0,width,height,pixels,0,width);
            ImageIO.write(image,"png",Path.of("application","target","desktop-" + name + ".png").toFile());
            return null;
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("PASS - " + message);
    }
}
