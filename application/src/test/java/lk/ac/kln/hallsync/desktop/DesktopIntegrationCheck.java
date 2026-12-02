package lk.ac.kln.hallsync.desktop;

import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.stage.Stage;
import javafx.stage.Window;
import lk.ac.kln.hallsync.DatabaseConfig;
import lk.ac.kln.hallsync.DatabaseConnectionFactory;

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
        var settings = DatabaseConfig.load(config);
        var connection = new DatabaseConnectionFactory(settings);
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
            fx(() -> {
                var help = controls(TitledPane.class).stream().filter(t -> t.getText().contains("generated password")).findFirst().orElseThrow();
                help.setExpanded(true);
                return null;
            });
            check(fx(() -> controls(TextArea.class).stream().anyMatch(t -> !t.isEditable() && t.getText().startsWith("ALTER USER 'hallsync_app'"))),
                    "First-run password recovery shows the Workbench command");
            fx(() -> {
                controls(TitledPane.class).stream().filter(t -> t.getText().contains("generated password")).findFirst().orElseThrow().setExpanded(false);
                controls(TitledPane.class).stream().filter(t -> t.getText().equals("Database address and username")).findFirst().orElseThrow().setExpanded(true);
                input("Database address").setText(settings.getUrl());
                input("Connection username").setText(settings.getUsername());
                controls(PasswordField.class).getFirst().setText("wrong-test-value");
                return null;
            });
            click("Test & connect");
            await(() -> controls(Label.class).stream().anyMatch(l -> l.getText().contains("was not accepted") && l.isVisible()));
            check(!Files.exists(fresh), "Incorrect connection password shows inline feedback and creates no file");
            fx(() -> { controls(PasswordField.class).getFirst().setText(settings.getPassword()); return null; });
            click("Test & connect");
            await(() -> enabled("Sign in to HallSync"));
            check(Files.isRegularFile(fresh), "Fresh desktop connection verifies MySQL and saves private settings");
            open(config);
            await(() -> enabled("Sign in to HallSync"));
            capture("signin");
            login("ci_admin");
            capture("overview");
            for (String name : List.of("Booking approvals", "Account approvals", "Campus manager", "Hall care", "People", "Reports")) {
                click(name);
                await(() -> enabled(name) && controls(TableView.class).stream().anyMatch(Node::isVisible));
                check(true, "JavaFX administrator opens " + name);
                if (name.equals("Campus manager")) {
                    fx(() -> {
                        controls(ToggleButton.class).stream().filter(t -> t.getText().equals("Buildings")).findFirst().orElseThrow().fire();
                        return null;
                    });
                    click("Add building");
                    await(() -> dialogControls(TextField.class).stream().anyMatch(f -> "Building code".equals(f.getAccessibleText())));
                    check(true, "Buildings tab opens its own Add building form");
                    dialogClick("Cancel");
                    capture("catalogue");
                }
            }
            capture("reports");
            click("Kelaniya campus");
            await(() -> controls(Hyperlink.class).stream().anyMatch(h -> h.getText().equals("Campus map")));
            check(true, "Campus reference directory opens");
            String before = fx(() -> enabled("Light mode") ? "Light mode" : "Dark mode");
            String after = before.equals("Light mode") ? "Dark mode" : "Light mode";
            click(before);
            await(() -> enabled(after));
            capture("light");
            click(after);
            await(() -> enabled(before));
            click("Sign out");
            login("ci_student");
            check(fx(() -> button("My bookings").isEmpty() && button("Account approvals").isEmpty()), "Student navigation excludes requester and administration actions");
            click("Find a hall");
            await(() -> enabled("Check availability"));
            click("Check availability");
            await(() -> controls(Label.class).stream().anyMatch(l -> l.getText().contains(" available hall")));
            check(fx(() -> button("View space").isPresent() && button("Book this space").isEmpty()), "Checked halls are visible and students have no booking shortcut");
            capture("spaces");
            fx(() -> { input("Attendance").setText("42"); return null; });
            check(fx(() -> controls(Label.class).stream().noneMatch(l -> "Available".equals(l.getText()))),
                    "Editing attendance removes the old availability badges");
            click(before);
            check(fx(() -> "42".equals(input("Attendance").getText())), "Changing theme preserves current search input");
            click(after);
            fx(() -> { stage.setWidth(800); return null; });
            await(() -> controls(MenuButton.class).stream().anyMatch(Node::isVisible));
            fx(() -> {
                var menu = controls(MenuButton.class).stream().filter(Node::isVisible).findFirst().orElseThrow();
                check(menu.getItems().stream().noneMatch(i -> "Campus manager".equals(i.getText())), "Compact student menu contains only student actions");
                menu.getItems().stream().filter(i -> "Schedule".equals(i.getText())).findFirst().orElseThrow().fire();
                return null;
            });
            await(() -> enabled("Export week (.ics)"));
            check(true, "Student timetable and calendar export action load");
            capture("compact");
            fx(() -> {
                var menu = controls(MenuButton.class).stream().filter(Node::isVisible).findFirst().orElseThrow();
                menu.getItems().stream().filter(i -> "Sign out".equals(i.getText())).findFirst().orElseThrow().fire();
                return null;
            });
            await(() -> enabled("Sign in to HallSync"));
            open(config);

            login("ci_lecturer");
            check(fx(() -> button("My bookings").isPresent() && button("Booking approvals").isEmpty()), "Lecturer navigation allows requests and excludes administration");
            click("Find a hall");
            await(() -> enabled("Check availability"));
            fx(() -> { input("Attendance").setText("24"); return null; });
            click("Check availability");
            await(() -> enabled("Book this space"));
            click("Book this space");
            await(() -> dialogButton("Continue").isPresent());
            check(fx(() -> dialogControls(TextField.class).stream().anyMatch(f -> "Expected attendance".equals(f.getAccessibleText())
                    && "24".equals(f.getText())) && dialogControls(ComboBox.class).stream().anyMatch(c ->
                    "Lecture hall".equals(c.getAccessibleText()) && c.getValue() != null)), "Booking from a checked hall carries the hall and attendance into the form");
            dialogClick("Cancel");
            click("My bookings");
            await(() -> enabled("New booking"));
            click("New booking");
            await(() -> dialogButton("Continue").isPresent());
            check(fx(() -> dialogButton("Send request").isEmpty()), "The first booking step shows Continue as its primary action");
            fx(() -> {
                var chooser = dialogControls(ComboBox.class).stream().filter(c -> "Lecture hall".equals(c.getAccessibleText())).findFirst().orElseThrow();
                chooser.getSelectionModel().selectFirst();
                var day = dialogControls(DatePicker.class).getFirst();
                day.setValue(Workspace.today().plusDays(91));
                return null;
            });
            dialogClick("Continue");
            fx(() -> {
                dialogControls(TextArea.class).getFirst().setText("Native JavaFX verification request");
                return null;
            });
            dialogClick("Continue");
            check(fx(() -> dialogControls(Label.class).stream().anyMatch(l -> l.getText().contains("Select a course and at least one student group"))),
                    "Lecture requests explain the required course and groups");
            // A native ScrollPane attaches its checkbox content during the next JavaFX layout pulse.
            await(() -> dialogControls(CheckBox.class).stream().anyMatch(DesktopIntegrationCheck::shown));
            fx(() -> {
                var courses = dialogControls(ComboBox.class).stream().filter(c -> "Course unit".equals(c.getAccessibleText())).findFirst().orElseThrow();
                courses.getSelectionModel().select(1);
                dialogControls(CheckBox.class).stream().filter(DesktopIntegrationCheck::shown).findFirst().orElseThrow().fire();
                return null;
            });
            dialogClick("Continue");
            await(() -> dialogControls(Label.class).stream().anyMatch(l -> l.getText().equals("Step 3 of 3")));
            check(fx(() -> dialogButton("Continue").isEmpty() && dialogButton("Send request").isPresent()),
                    "Review displays the final action after the group is checked");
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

    private static TextField input(String label) {
        return controls(TextField.class).stream().filter(field -> label.equals(field.getAccessibleText())).findFirst().orElseThrow();
    }

    private static Optional<Button> button(String name) {
        return controls(Button.class).stream().filter(b -> name.equals(b.getText()) && shown(b)).findFirst();
    }

    private static Optional<Button> dialogButton(String name) {
        return dialogControls(Button.class).stream().filter(b -> name.equals(b.getText()) && shown(b)).findFirst();
    }

    private static boolean shown(Node node) {
        if (node.getScene() == null) return false;
        for (Node p = node; p != null; p = p.getParent()) if (!p.isVisible()) return false;
        return true;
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
