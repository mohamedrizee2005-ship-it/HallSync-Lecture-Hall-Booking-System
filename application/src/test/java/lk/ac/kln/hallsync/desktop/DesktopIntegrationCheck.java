package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;
import java.util.List;

import lk.ac.kln.hallsync.DatabaseConfig;
import lk.ac.kln.hallsync.DatabaseConnectionFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.BooleanSupplier;

/** Exercises actual Swing scenes and controls using the disposable MySQL fixture. */
public final class DesktopIntegrationCheck {
    private static JFrame stage;
    private static DesktopApplication application;

    public static void main(String[] args) throws Exception {
        if (!"1".equals(System.getenv("HALLSYNC_RUN_INTEGRATION_TESTS"))) throw new IllegalStateException("Explicit test enablement required.");
        Path config = Path.of(args[0]);
        var settings = DatabaseConfig.load(config);
        var connection = new DatabaseConnectionFactory(settings);
        try (var db = connection.open()) {
            if (!db.getCatalog().startsWith("hallsync_connection_")) throw new IllegalStateException("Disposable schema required.");
        }
        Path fresh = Files.createTempDirectory("hallsync-desktop-check-").resolve("db.local.properties");
        try {
            open(fresh);
            await(() -> button("Test & connect").isPresent());
            check(!Files.exists(fresh), "Native first-start form leaves private settings untouched");
            capture("connection");
            click("Can’t find the generated password?");
            check(fx(() -> controls(JTextArea.class).stream().anyMatch(t -> !t.isEditable() && t.getText().startsWith("ALTER USER 'hallsync_app'"))),
                    "First-run password recovery shows the Workbench command");
            click("Can’t find the generated password?");
            click("Database address and username");
            fx(() -> {
                input("Database address").setText(settings.getUrl());
                input("Connection username").setText(settings.getUsername());
                controls(JPasswordField.class).getFirst().setText("wrong-test-value");
                return null;
            });
            click("Test & connect");
            await(() -> controls(JTextArea.class).stream().anyMatch(l -> l.getText().contains("was not accepted") && l.isShowing()));
            check(!Files.exists(fresh), "Incorrect connection password shows inline feedback and creates no file");
            fx(() -> { controls(JPasswordField.class).getFirst().setText(settings.getPassword()); return null; });
            click("Test & connect");
            await(() -> enabled("Sign in to HallSync"));
            check(Files.isRegularFile(fresh), "Fresh desktop connection verifies MySQL and saves private settings");
            open(config);
            await(() -> enabled("Sign in to HallSync"));
            capture("signin");
            click("Create a student account");
            await(() -> enabled("Submit student application"));
            capture("student-registration");
            click("Back to sign in");
            click("Register as a lecturer");
            await(() -> enabled("Submit lecturer application"));
            capture("lecturer-registration");
            click("Back to sign in");
            login("ci_admin");
            capture("overview");
            for (String name : List.of("Booking approvals", "Account approvals", "Campus manager", "Hall care", "People", "Reports")) {
                click(name);
                await(() -> enabled(name) && controls(JTable.class).stream().anyMatch(Component::isShowing));
                check(true, "Swing administrator opens " + name);
                if (name.equals("Campus manager")) {
                    fx(() -> {
                        controls(JToggleButton.class).stream().filter(t -> t.getText().equals("Buildings")).findFirst().orElseThrow().doClick();
                        return null;
                    });
                    click("Add building");
                    await(() -> dialogControls(JTextField.class).stream().anyMatch(f -> "Building code".equals(f.getAccessibleContext().getAccessibleName())));
                    check(true, "Buildings tab opens its own Add building form");
                    dialogClick("Cancel");
                    capture("catalogue");
                }
            }
            capture("reports");
            click("Kelaniya campus");
            await(() -> controls(JButton.class).stream().anyMatch(h -> h.getText().equals("Campus map")));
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
            capture("student-overview");
            check(fx(() -> button("My bookings").isEmpty() && button("Account approvals").isEmpty()), "Student navigation excludes requester and administration actions");
            click("Room reports");
            await(() -> enabled("Report a room issue"));
            click("Find a hall");
            await(() -> enabled("Check availability"));
            click("Check availability");
            await(() -> controls(JLabel.class).stream().anyMatch(l -> Objects.toString(l.getText(), "").contains(" available hall")));
            check(fx(() -> button("View space").isPresent() && button("Book this space").isEmpty()), "Checked halls are visible and students have no booking shortcut");
            capture("spaces");
            fx(() -> { input("Attendance").setText("42"); return null; });
            check(fx(() -> controls(JLabel.class).stream().noneMatch(l -> "Available".equals(l.getText()))),
                    "Editing attendance removes the old availability badges");
            click(before);
            await(() -> enabled("Check availability"));
            check(fx(() -> "42".equals(input("Attendance").getText())), "Changing theme preserves current search input");
            click(after);
            fx(() -> { stage.setSize(800, 650); return null; });
            click("Menu");
            await(() -> menuItems().stream().anyMatch(i -> i.getText().equals("Schedule")));
            check(fx(() -> menuItems().stream().noneMatch(i -> i.getText().equals("Campus manager"))), "Compact student menu contains only student actions");
            menu("Schedule");
            await(() -> enabled("Export week (.ics)"));
            capture("compact");
            click("Menu");
            await(() -> menuItems().stream().anyMatch(i -> i.getText().equals("Sign out")));
            menu("Sign out");
            await(() -> enabled("Sign in to HallSync"));
            open(config);
            login("ci_lecturer");
            capture("lecturer-overview");
            check(fx(() -> button("My bookings").isPresent() && button("Booking approvals").isEmpty()), "Lecturer navigation allows requests and excludes administration");
            click("Find a hall");
            await(() -> enabled("Check availability"));
            fx(() -> { input("Attendance").setText("24"); return null; });
            click("Check availability");
            await(() -> enabled("Book this space"));
            click("Book this space");
            await(() -> dialogButton("Continue").isPresent());
            check(fx(() -> dialogControls(JTextField.class).stream().anyMatch(f -> "Expected attendance".equals(f.getAccessibleContext().getAccessibleName())
                    && "24".equals(f.getText())) && dialogControls(JComboBox.class).stream().anyMatch(c ->
                    "Lecture hall".equals(c.getAccessibleContext().getAccessibleName()) && c.getSelectedItem() != null)), "Booking from a checked hall carries the hall and attendance into the form");
            dialogClick("Cancel");
            click("My bookings");
            await(() -> enabled("New booking"));
            click("New booking");
            await(() -> dialogButton("Continue").isPresent());
            check(fx(() -> dialogButton("Send request").isEmpty()), "The first booking step shows Continue as its primary action");
            fx(() -> {
                var chooser = dialogControls(JComboBox.class).stream().filter(c -> "Lecture hall".equals(c.getAccessibleContext().getAccessibleName())).findFirst().orElseThrow();
                chooser.setSelectedIndex(0);
                var day = dialogControls(Forms.DateField.class).getFirst();
                day.setValue(Workspace.today().plusDays(91));
                return null;
            });
            dialogClick("Continue");
            await(() -> dialogControls(JTextArea.class).stream().anyMatch(a -> "Purpose".equals(a.getAccessibleContext().getAccessibleName())));
            fx(() -> {
                field(dialogControls(JTextArea.class), "Purpose").setText("Native Swing verification request");
                return null;
            });
            dialogClick("Continue");
            check(fx(() -> dialogControls(JTextArea.class).stream().anyMatch(l -> l.getText().contains("Select a course and at least one student group"))),
                    "Lecture requests explain the required course and groups");
            // Wait for the student group checkbox to be displayed before interacting with it.
            await(() -> dialogControls(JCheckBox.class).stream().anyMatch(DesktopIntegrationCheck::shown));
            fx(() -> {
                var courses = dialogControls(JComboBox.class).stream().filter(c -> "Course unit".equals(c.getAccessibleContext().getAccessibleName())).findFirst().orElseThrow();
                courses.setSelectedIndex(1);
                dialogControls(JCheckBox.class).stream().filter(DesktopIntegrationCheck::shown).findFirst().orElseThrow().doClick();
                return null;
            });
            dialogClick("Continue");
            await(() -> dialogControls(JLabel.class).stream().anyMatch(l -> "Step 3 of 3".equals(l.getText())));
            check(fx(() -> dialogButton("Continue").isEmpty() && dialogButton("Send request").isPresent()),
                    "Review displays the final action after the group is checked");
            dialogClick("Send request");
            await(() -> enabled("New booking") && hasBooking("Pending"));
            check(true, "Native three-step booking form saves a Pending booking");
            capture("lecturer-bookings");
            click("Sign out");
            login("ci_admin");
            click("Booking approvals");
            await(() -> hasBooking("Pending"));
            fx(() -> {
                var table = controls(JTable.class).getFirst();
                int row = bookingRow(table, "Pending");
                table.setRowSelectionInterval(row, row);
                return null;
            });
            click("Booking details");
            await(() -> dialogButton("Approve").isPresent());
            dialogClick("Approve");
            await(() -> dialogControls(JTextArea.class).stream().anyMatch(a -> "Review note".equals(a.getAccessibleContext().getAccessibleName())));
            fx(() -> { field(dialogControls(JTextArea.class), "Review note").setText("Verified with the native desktop controls."); return null; });
            dialogClick("Approve");
            await(() -> controls(JTextArea.class).stream().anyMatch(l -> l.getText().equals("Booking approved.")));
            check(true, "Native administrator can approve the lecturer’s Pending request");
        } finally {
            fx(() -> { for (Window window : Window.getWindows()) window.dispose(); return null; });
            Files.deleteIfExists(fresh);
            Files.deleteIfExists(fresh.getParent());
        }
    }

    private static final String PURPOSE = "Native Swing verification request";

    private static void open(Path config) throws Exception {
        fx(() -> {
            if (stage != null) stage.dispose();
            application = new DesktopApplication();
            application.start(config);
            stage = application.stage();
            return null;
        });
    }

    private static void login(String username) throws Exception {
        await(() -> enabled("Sign in to HallSync"));
        fx(() -> {
            input("Username").setText(username);
            controls(JPasswordField.class).getFirst().setText(System.getenv("HALLSYNC_APPLICATION_TEST_PASSWORD"));
            return null;
        });
        click("Sign in to HallSync");
        await(() -> enabled("Sign out") && enabled("View schedule"));
        check(true, "Swing sign-in opens the workspace for " + username);
    }

    private static Optional<JButton> button(String name) {
        return controls(JButton.class).stream().filter(b -> b.isShowing() && name.equals(b.getText())).findFirst();
    }
    private static Optional<JButton> dialogButton(String name) {
        return dialogControls(JButton.class).stream().filter(b -> b.isShowing() && name.equals(b.getText())).findFirst();
    }
    private static boolean enabled(String name) { return button(name).filter(Component::isEnabled).isPresent(); }
    private static boolean shown(Component component) { return component.isShowing(); }

    private static void click(String name) throws Exception {
        await(() -> enabled(name));
        fx(() -> {
            var target = button(name).orElseThrow();
            SwingUtilities.invokeLater(target::doClick);
            return null;
        });
    }
    private static void dialogClick(String name) throws Exception {
        await(() -> dialogButton(name).filter(Component::isEnabled).isPresent());
        fx(() -> {
            var target = dialogButton(name).orElseThrow();
            SwingUtilities.invokeLater(target::doClick);
            return null;
        });
        // Rejoin the event queue after the button's action and repaint.
        fx(() -> null);
    }
    private static JTextField input(String name) { return field(controls(JTextField.class), name); }
    private static <T extends JComponent> T field(List<T> controls, String name) {
        return controls.stream().filter(c -> name.equals(c.getAccessibleContext().getAccessibleName())).findFirst().orElseThrow();
    }
    private static boolean hasBooking(String status) {
        return controls(JTable.class).stream().anyMatch(t -> bookingRow(t, status) >= 0);
    }
    private static int bookingRow(JTable table, String status) {
        if (table.getColumnCount() != 7) return -1;
        for (int row = 0; row < table.getRowCount(); row++)
            if (PURPOSE.equals(table.getValueAt(row, 5)) && status.equals(table.getValueAt(row, 6))) return row;
        return -1;
    }

    private static List<JMenuItem> menuItems() {
        var menu = button("Menu").orElseThrow();
        return Arrays.stream(MenuSelectionManager.defaultManager().getSelectedPath())
                .filter(JPopupMenu.class::isInstance).map(JPopupMenu.class::cast)
                .filter(p -> p.getInvoker() == menu).flatMap(p -> Arrays.stream(p.getComponents()))
                .filter(JMenuItem.class::isInstance).map(JMenuItem.class::cast).toList();
    }
    private static void menu(String caption) throws Exception {
        fx(() -> {
            var item = menuItems().stream().filter(i -> caption.equals(i.getText())).findFirst().orElseThrow();
            MenuSelectionManager.defaultManager().clearSelectedPath();
            item.doClick();
            return null;
        });
    }
    private static <T extends Component> List<T> controls(Class<T> type) { return descendants(stage, type); }
    private static <T extends Component> List<T> dialogControls(Class<T> type) {
        return Arrays.stream(Window.getWindows()).filter(w -> w instanceof JDialog && w.isShowing())
                .flatMap(w -> descendants(w, type).stream()).toList();
    }
    private static <T extends Component> List<T> descendants(Component start, Class<T> type) {
        var found = new ArrayList<T>();
        visit(start, type, found);
        return found;
    }
    private static <T extends Component> void visit(Component node, Class<T> type, List<T> found) {
        if (type.isInstance(node)) found.add(type.cast(node));
        if (node instanceof Container parent) for (Component child : parent.getComponents()) visit(child, type, found);
    }
    private static void await(BooleanSupplier condition) throws Exception {
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(18);
        while (System.nanoTime() < end) {
            if (fx(condition::getAsBoolean)) return;
            Thread.sleep(55);
        }
        throw new AssertionError("Expected action did not become ready: " + fx(() ->
                controls(AbstractButton.class).stream().filter(Component::isShowing).map(AbstractButton::getText).filter(Objects::nonNull).toList())
                + " dialogs: " + fx(() -> dialogControls(JLabel.class).stream().filter(Component::isShowing).map(JLabel::getText).toList()));
    }
    private static <T> T fx(Callable<T> action) throws Exception {
        var future = new FutureTask<>(action);
        SwingUtilities.invokeLater(future);
        return future.get(20, TimeUnit.SECONDS);
    }
    private static void capture(String name) throws Exception {
        fx(() -> {
            var component = stage.getContentPane();
            var image = new BufferedImage(component.getWidth(), component.getHeight(), BufferedImage.TYPE_INT_RGB);
            var graphics = image.createGraphics();
            try { component.printAll(graphics); }
            finally { graphics.dispose(); }
            ImageIO.write(image, "png", Path.of("application", "target", "swing-" + name + ".png").toFile());
            return null;
        });
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("PASS - " + message);
    }
}