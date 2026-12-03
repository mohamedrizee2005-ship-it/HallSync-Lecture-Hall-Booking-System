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
            if (Arrays.asList(args).contains("--first-install")) { bootstrap(config); return; }
            if (Arrays.asList(args).contains("--scale-check")) { scaledDisplay(config); return; }
            printLayout();
            open(fresh);
            await(() -> button("Test & connect").isPresent());
            check(!Files.exists(fresh), "Native first-start form leaves private settings untouched");
            capture("connection");
            captureThemes("database-connection", () -> enabled("Test & connect"));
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
            captureThemes("sign-in", () -> enabled("Sign in to HallSync"));
            register(false);
            register(true);
            login("ci_admin");
            capture("overview");
            checkMotion();
            checkWindowWidths();
            captureThemes("administrator", () -> enabled("View schedule"));
            for (String name : List.of("Booking approvals", "Account approvals", "Campus manager", "Hall care", "People", "Reports")) {
                click(name);
                await(() -> enabled(name) && controls(JTable.class).stream().anyMatch(Component::isShowing));
                check(true, "Swing administrator opens " + name);
                captureThemes(name.toLowerCase(Locale.ROOT).replace(' ', '-'),
                        () -> enabled(name) && controls(JTable.class).stream().anyMatch(Component::isShowing));
                if (name.equals("Account approvals")) {
                    reviewApplicant("swing_student", true);
                    reviewApplicant("swing_lecturer", false);
                }
                if (name.equals("Campus manager")) {
                    fx(() -> {
                        controls(JToggleButton.class).stream().filter(t -> t.getText().equals("Buildings")).findFirst().orElseThrow().doClick();
                        return null;
                    });
                    click("Add building");
                    await(() -> dialogControls(JTextField.class).stream().anyMatch(f -> "Building code".equals(f.getAccessibleContext().getAccessibleName())));
                    check(true, "Buildings tab opens its own Add building form");
                    fx(() -> {
                        field(dialogControls(JTextField.class), "Building code").setText("SWING-01");
                        field(dialogControls(JTextField.class), "Building name").setText("Synthetic Swing Building");
                        field(dialogControls(JTextField.class), "Location").setText("Test location");
                        return null;
                    });
                    dialogClick("Save");
                    await(() -> controls(JTable.class).stream().anyMatch(table -> tableRow(table, 1, "SWING-01") >= 0));
                    check(true, "The Swing building form writes through the catalogue service.");
                    capture("catalogue");
                }
                if (name.equals("People")) checkAccountViewState();
            }
            capture("reports");
            checkCharts();
            exportThroughChooser("Export CSV", ".csv", "\uFEFF");
            click("Kelaniya campus");
            await(() -> controls(JButton.class).stream().anyMatch(h -> h.getText().equals("Campus map")));
            check(true, "Campus reference directory opens");
            captureThemes("kelaniya-campus", () -> enabled("Campus map"));
            String before = fx(() -> enabled("Light mode") ? "Light mode" : "Dark mode");
            String after = before.equals("Light mode") ? "Dark mode" : "Light mode";
            click(before);
            await(() -> enabled(after));
            capture("light");
            click(after);
            await(() -> enabled(before));
            click("Sign out");
            login("swing_student");
            capture("student-overview");
            captureThemes("student", () -> enabled("View schedule"));
            check(fx(() -> button("My bookings").isEmpty() && button("Account approvals").isEmpty()), "Student navigation excludes requester and administration actions");
            click("Room reports");
            await(() -> enabled("Report a room issue"));
            captureThemes("room-reports", () -> enabled("Report a room issue"));
            click("Find a hall");
            await(() -> enabled("Check availability"));
            click("Check availability");
            await(() -> controls(JLabel.class).stream().anyMatch(l -> Objects.toString(l.getText(), "").contains(" available hall")));
            check(fx(() -> button("View space").isPresent() && button("Book this space").isEmpty()), "Checked halls are visible and students have no booking shortcut");
            capture("spaces");
            captureThemes("hall-discovery", () -> enabled("Check availability"));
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
            captureThemes("schedule", () -> enabled("Export week (.ics)"));
            exportThroughChooser("Export week (.ics)", ".ics", "BEGIN:VCALENDAR");
            click("Menu");
            await(() -> menuItems().stream().anyMatch(i -> i.getText().equals("Sign out")));
            menu("Sign out");
            await(() -> enabled("Sign in to HallSync"));
            open(config);
            login("ci_lecturer");
            capture("lecturer-overview");
            captureThemes("lecturer", () -> enabled("View schedule"));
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
            checkCalendar();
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
            captureDialog("booking-review");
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

    private static void captureThemes(String name, BooleanSupplier ready) throws Exception {
        String toggle = fx(() -> enabled("Light mode") ? "Light mode" : "Dark mode");
        capture(name + (toggle.equals("Light mode") ? "-dark" : "-light"));
        click(toggle);
        String other = toggle.equals("Light mode") ? "Dark mode" : "Light mode";
        await(() -> enabled(other) && ready.getAsBoolean());
        capture(name + (other.equals("Light mode") ? "-dark" : "-light"));
        click(other);
        await(() -> enabled(toggle) && ready.getAsBoolean());
    }

    private static void checkMotion() throws Exception {
        var samples = new ArrayList<Long>();
        var latest = new java.util.concurrent.atomic.AtomicReference<>(0.0);
        var done = new CountDownLatch(1);
        fx(() -> {
            var toggle = controls(JToggleButton.class).stream().filter(b -> "Reduce motion".equals(b.getText())).findFirst().orElseThrow();
            if (toggle.isSelected()) toggle.doClick();
            if (!Motion.reduced()) {
                new Motion(button("View schedule").orElseThrow(), value -> {
                    latest.set(value);
                    samples.add(System.nanoTime());
                    if (value == 1) done.countDown();
                }).play(0, 1, Motion.PAGE);
            }
            return null;
        });
        if (!fx(Motion::reduced)) {
            check(done.await(3, TimeUnit.SECONDS) && latest.get() == 1 && samples.size() >= 3,
                    "Animation clock reaches its final value through intermediate frames on the EDT");
            var intervals = new ArrayList<Double>();
            for (int i = 1; i < samples.size(); i++) intervals.add((samples.get(i) - samples.get(i - 1)) / 1_000_000.0);
            Collections.sort(intervals);
            System.out.printf(Locale.ROOT, "MOTION_TIMER samples=%d median_ms=%.1f max_ms=%.1f%n",
                    intervals.size(), intervals.get(intervals.size() / 2), intervals.getLast());
        }
        fx(() -> {
            var toggle = controls(JToggleButton.class).stream().filter(b -> "Reduce motion".equals(b.getText())).findFirst().orElseThrow();
            if (!toggle.isSelected()) toggle.doClick();
            var values = new ArrayList<Double>();
            new Motion(toggle, values::add).play(0, 1, Motion.PAGE);
            check(Motion.reduced() && values.equals(List.of(1.0)), "Reduced motion snaps immediately to the final value");
            if (toggle.isEnabled()) toggle.doClick();
            return null;
        });
    }

    private static void checkWindowWidths() throws Exception {
        fx(() -> {
            Dimension original = stage.getSize();
            for (var size : List.of(new Dimension(620, 490), new Dimension(1280, 720), new Dimension(1366, 768),
                    new Dimension(1600, 900), new Dimension(1920, 1080))) {
                stage.setSize(size);
                stage.validate();
                for (String name : List.of("View schedule", enabled("Light mode") ? "Light mode" : "Dark mode")) {
                    var button = button(name).orElseThrow();
                    var location = SwingUtilities.convertPoint(button, 0, 0, stage.getContentPane());
                    check(location.x >= 0 && location.x + button.getWidth() <= stage.getContentPane().getWidth()
                                    && button.getWidth() > 40 && button.getHeight() > 20,
                            name + " fits the " + size.width + " × " + size.height + " Swing window");
                }
            }
            stage.setSize(original);
            stage.validate();
            return null;
        });
    }

    private static void checkCalendar() throws Exception {
        dialogClick("Calendar");
        await(() -> MenuSelectionManager.defaultManager().getSelectedPath().length > 0);
        fx(() -> {
            var popup = Arrays.stream(MenuSelectionManager.defaultManager().getSelectedPath())
                    .filter(JPopupMenu.class::isInstance).map(JPopupMenu.class::cast).findFirst().orElseThrow();
            var oldDate = dialogControls(Forms.DateField.class).getFirst().value();
            descendants(popup, JButton.class).stream().filter(b -> "Next month".equals(accessible(b))).findFirst().orElseThrow().doClick();
            var date = oldDate.plusMonths(1).withDayOfMonth(1);
            descendants(popup, JButton.class).stream().filter(b -> date.toString().equals(accessible(b))).findFirst().orElseThrow().doClick();
            check(!popup.isVisible() && date.equals(dialogControls(Forms.DateField.class).getFirst().value()),
                    "Calendar navigation applies the selected date and closes the popup");
            return null;
        });
    }

    private static void checkAccountViewState() throws Exception {
        fx(() -> {
            input("Search accounts").setText("ci_admin");
            var table = controls(JTable.class).getFirst();
            table.getRowSorter().toggleSortOrder(1);
            table.setRowSelectionInterval(0, 0);
            return null;
        });
        String toggle = fx(() -> enabled("Light mode") ? "Light mode" : "Dark mode");
        click(toggle);
        await(() -> enabled("Manage account"));
        check(fx(() -> {
            var table = controls(JTable.class).getFirst();
            return "ci_admin".equals(input("Search accounts").getText())
                    && table.getSelectedRow() >= 0 && "ci_admin".equals(table.getValueAt(table.getSelectedRow(), 1))
                    && table.getRowSorter().getSortKeys().getFirst().getColumn() == 1;
        }), "Theme changes retain an account search, selected row and sort order");
        click(toggle.equals("Light mode") ? "Dark mode" : "Light mode");
        await(() -> enabled("Manage account"));
        fx(() -> { input("Search accounts").setText(""); return null; });
    }

    private static void checkCharts() throws Exception {
        fx(() -> {
            var chart = controls(ReportChart.class).stream().filter(c -> "Booking status".equals(accessible(c))).findFirst().orElseThrow();
            chart.getActionMap().get("next-point").actionPerformed(new java.awt.event.ActionEvent(chart, 0, ""));
            check(chart.getAccessibleContext().getAccessibleDescription().matches(".+ · [0-9,]+"),
                    "Chart keyboard navigation exposes the actual value to assistive technology");
            for (boolean dark : List.of(true, false)) {
                var data = List.of(new ReportChart.Point("Long hall label — 東京 — ".repeat(12), 12345678.75),
                        new ReportChart.Point("Zero", 0));
                for (var probe : List.of(new ReportChart(new Theme(dark), "Halls", data, false),
                        new ReportChart(new Theme(dark), "Empty", List.of(), true))) {
                    probe.setSize(250, probe.getPreferredSize().height);
                    var bitmap = new BufferedImage(probe.getWidth(), probe.getHeight(), BufferedImage.TYPE_INT_ARGB);
                    var paint = bitmap.createGraphics();
                    try { probe.printAll(paint); }
                    finally { paint.dispose(); }
                    check(java.util.stream.IntStream.range(0, bitmap.getWidth()).anyMatch(x -> (bitmap.getRGB(x, 22) >>> 24) > 0),
                            "Chart renders with long labels, zero values or empty data at compact " + (dark ? "dark" : "light") + " size");
                }
            }
            return null;
        });
    }

    private static void reviewApplicant(String username, boolean approve) throws Exception {
        await(() -> controls(JTable.class).stream().anyMatch(table -> tableRow(table, 1, username) >= 0));
        fx(() -> {
            var table = controls(JTable.class).stream().filter(t -> tableRow(t, 1, username) >= 0).findFirst().orElseThrow();
            int row = tableRow(table, 1, username);
            table.setRowSelectionInterval(row, row);
            return null;
        });
        click("Review application");
        String decision = approve ? "Approve" : "Reject";
        dialogClick(decision);
        String note = approve ? "Review note (optional)" : "Reason for rejection";
        await(() -> dialogControls(JTextArea.class).stream().anyMatch(text -> note.equals(accessible(text))));
        fx(() -> {
            if (approve) dialogControls(JCheckBox.class).stream().filter(Component::isShowing).findFirst().orElseThrow().doClick();
            field(dialogControls(JTextArea.class), note).setText("Synthetic university identity decision");
            return null;
        });
        dialogClick(decision);
        String result = approve ? "Application approved." : "Application rejected.";
        await(() -> controls(JTextArea.class).stream().anyMatch(text -> result.equals(text.getText())));
        check(true, "An administrator can " + decision.toLowerCase(Locale.ROOT) + " a Swing registration in the account queue.");
    }

    private static int tableRow(JTable table, int column, String value) {
        if (table.getColumnCount() <= column) return -1;
        for (int row = 0; row < table.getRowCount(); row++)
            if (value.equals(table.getValueAt(row, column))) return row;
        return -1;
    }
    private static void scaledDisplay(Path config) throws Exception {
        open(config);
        await(() -> enabled("Sign in to HallSync"));
        double scale = fx(() -> stage.getGraphicsConfiguration().getDefaultTransform().getScaleX());
        check(scale > 1.0, "High-DPI desktop applies display scaling");
        capture("scaled-signin");
        login("ci_admin");
        check(fx(() -> button("View schedule").filter(b -> b.getWidth() > 40 && b.getHeight() > 20).isPresent()),
                "High-DPI overview actions are visible and usable");
        capture("scaled-overview");
        if (fx(() -> enabled("Menu"))) {
            click("Menu");
            await(() -> menuItems().stream().anyMatch(i -> i.getText().equals("Sign out")));
            menu("Sign out");
        } else click("Sign out");
        await(() -> enabled("Sign in to HallSync"));
    }

    private static void printLayout() {
        var headers = List.of("Hall", "Lecturer", "Starts", "Ends", "Status");
        var data = Collections.nCopies(8, List.of("F4 / 101", "Demo Lecturer", "09:00", "10:00", "Approved"));
        var table = new lk.ac.kln.hallsync.model.ReportTable(headers, data);
        var printable = new ReportPrint("HallSync | Preview", "Synthetic records", table);
        var paper = new java.awt.print.Paper();
        paper.setSize(310, 315);
        paper.setImageableArea(15, 15, 280, 285);
        var page = new java.awt.print.PageFormat();
        page.setPaper(paper);
        var image = new BufferedImage(310, 315, BufferedImage.TYPE_INT_RGB);
        var graphics = image.createGraphics();
        try {
            for (int i = 0; i < 4; i++) check(printable.print(graphics, page, i) == java.awt.print.Printable.PAGE_EXISTS,
                    "Print renderer includes page " + (i + 1) + " of the wide report");
            check(printable.print(graphics, page, 4) == java.awt.print.Printable.NO_SUCH_PAGE,
                    "Print renderer stops at the end of the report");
        } finally { graphics.dispose(); }
    }
    private static void verifyPopupThemes() throws Exception {
        fx(() -> {
            input("Username").setText("swing_first");
            field(controls(JComboBox.class), "Department").setSelectedIndex(1);
            return null;
        });
        String switchMode = fx(() -> enabled("Light mode") ? "Light mode" : "Dark mode");
        verifyPopup(switchMode.equals("Light mode") ? "dark" : "light");
        click(switchMode);
        String opposite = switchMode.equals("Light mode") ? "Dark mode" : "Light mode";
        await(() -> enabled(opposite) && enabled("Back to sign in"));
        check(fx(() -> "swing_first".equals(input("Username").getText())
                && field(controls(JComboBox.class), "Department").getSelectedIndex() == 1),
                "Switching theme preserves the setup username and department");
        verifyPopup(opposite.equals("Light mode") ? "dark" : "light");
        click(opposite);
        await(() -> enabled(switchMode) && enabled("Back to sign in"));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static void verifyPopup(String mode) throws Exception {
        fx(() -> {
            JComboBox department = field(controls(JComboBox.class), "Department");
            department.requestFocusInWindow();
            department.showPopup();
            return null;
        });
        await(() -> field(controls(JComboBox.class), "Department").isPopupVisible());
        var pixels = fx(() -> {
            JComboBox department = field(controls(JComboBox.class), "Department");
            var popup = (javax.swing.plaf.basic.ComboPopup) department.getUI().getAccessibleChild(department, 0);
            JList list = popup.getList();
            var samples = new java.util.ArrayList<PopupSample>();
            for (boolean selected : new boolean[]{false, true}) {
                var row = (JLabel) department.getRenderer().getListCellRendererComponent(list, department.getItemAt(1), 1, selected, false);
                double a = luminance(row.getForeground()), b = luminance(row.getBackground());
                check(row.isOpaque() && (Math.max(a,b)+.05)/(Math.min(a,b)+.05) >= 4.5,
                        mode + " department popup text meets contrast for " + (selected ? "selected" : "unselected") + " rows");
                int index = list.getSelectedIndex() + (selected ? 0 : 1);
                Rectangle cell = list.getCellBounds(index, index);
                var point = new Point(cell.x + cell.width - 20, cell.y + cell.height / 2);
                SwingUtilities.convertPointToScreen(point, list);
                samples.add(new PopupSample(point, row.getBackground()));
            }
            return samples;
        });
        var robot = new Robot();
        robot.waitForIdle();
        for (PopupSample sample : pixels) {
            check(sample.color().equals(robot.getPixelColor(sample.point().x, sample.point().y)),
                    mode + " department popup paints the expected row background on screen");
        }
        Rectangle bounds = fx(() -> stage.getBounds());
        ImageIO.write(robot.createScreenCapture(bounds), "png",
                Path.of("application", "target", "swing-popup-" + mode + ".png").toFile());
        fx(() -> { field(controls(JComboBox.class), "Department").hidePopup(); return null; });
    }

    private record PopupSample(Point point, Color color) { }

    private static double luminance(Color color) {
        return .2126 * linear(color.getRed()) + .7152 * linear(color.getGreen()) + .0722 * linear(color.getBlue());
    }

    private static double linear(int value) {
        double normalized = value / 255.0;
        return normalized <= .04045 ? normalized / 12.92 : Math.pow((normalized + .055) / 1.055, 2.4);
    }

    private static void recoverFirstAdministrator() throws Exception {
        click("Sign out");
        click("Forgot password?");
        await(() -> enabled("Reset password"));
        capture("account-recovery");
        captureThemes("password-recovery", () -> enabled("Reset password"));
        click("Local database operator");
        click("Issue a recovery code");
        await(() -> enabled("Generate code"));
        fx(() -> {
            input("HallSync username").setText("swing_first");
            input("MySQL admin username").setText(System.getenv("HALLSYNC_BOOTSTRAP_TEST_USER"));
            field(controls(JPasswordField.class), "MySQL admin password").setText(System.getenv("HALLSYNC_BOOTSTRAP_TEST_PASSWORD"));
            controls(JCheckBox.class).stream().filter(Component::isShowing).findFirst().orElseThrow().doClick();
            return null;
        });
        click("Generate code");
        await(() -> dialogButton("Done").isPresent());
        String code = fx(() -> field(dialogControls(JTextField.class), "One-time code").getText());
        dialogClick("Done");
        await(() -> enabled("Reset password"));
        String next = "Swing-recovery-test-" + UUID.randomUUID();
        fx(() -> {
            input("HallSync username").setText("swing_first");
            field(controls(JPasswordField.class), "Recovery code").setText(code);
            field(controls(JPasswordField.class), "New password").setText(next);
            field(controls(JPasswordField.class), "Repeat new password").setText(next);
            return null;
        });
        click("Reset password");
        await(() -> enabled("Sign in to HallSync"));
        login("swing_first", next);
        check(fx(() -> enabled("Booking approvals")), "An administrator can recover the original account through the Swing screens");
    }

    private static void bootstrap(Path config) throws Exception {
        open(config);
        click("Local installation setup");
        click("Create administrator");
        await(() -> controls(JPasswordField.class).stream().anyMatch(f -> "MySQL admin password".equals(accessible(f))));
        capture("administrator-setup");
        captureThemes("administrator-setup", () -> enabled("Back to sign in"));
        verifyPopupThemes();
        fx(() -> {
            input("MySQL admin username").setText(System.getenv("HALLSYNC_BOOTSTRAP_TEST_USER"));
            field(controls(JPasswordField.class), "MySQL admin password").setText(System.getenv("HALLSYNC_BOOTSTRAP_TEST_PASSWORD"));
            input("Email address").setText("swing-first@example.invalid");
            input("Username").setText("swing_first");
            String secret = System.getenv("HALLSYNC_APPLICATION_TEST_PASSWORD");
            field(controls(JPasswordField.class), "Choose a password").setText(secret);
            field(controls(JPasswordField.class), "Confirm password").setText(secret);
            return null;
        });
        click("Create administrator");
        await(() -> enabled("Sign in to HallSync"));
        login("swing_first");
        check(fx(() -> enabled("Booking approvals")), "The first administrator can sign in and access staff controls");
        recoverFirstAdministrator();
    }

    private static void register(boolean lecturer) throws Exception {
        String role = lecturer ? "lecturer" : "student";
        click(lecturer ? "Register as a lecturer" : "Create a student account");
        String submit = "Submit " + role + " application";
        await(() -> enabled(submit));
        capture(role + "-registration");
        captureThemes(role + "-registration", () -> enabled("Back to sign in"));
        fx(() -> {
            input("Full name").setText("Swing " + role + " fixture");
            input("Email address").setText("swing-" + role + "@example.invalid");
            input("Username").setText("swing_" + role);
            if (lecturer) {
                field(controls(JComboBox.class), "Department").setSelectedIndex(0);
                input("Staff ID").setText("SWING-TEST-01");
            }
            String secret = System.getenv("HALLSYNC_APPLICATION_TEST_PASSWORD");
            field(controls(JPasswordField.class), "Choose a password").setText(secret);
            field(controls(JPasswordField.class), "Confirm password").setText(secret);
            return null;
        });
        click(submit);
        await(() -> controls(JTextArea.class).stream().anyMatch(a -> a.isShowing() && a.getText().startsWith("Application received.")));
        check(true, "Swing " + role + " registration submits a pending application");
    }

    private static String accessible(JComponent component) { return component.getAccessibleContext().getAccessibleName(); }

    private static void exportThroughChooser(String button, String extension, String expectedStart) throws Exception {
        Path target = Files.createTempFile("hallsync-export-", extension);
        Files.delete(target);
        try {
            click(button);
            await(() -> dialogControls(JFileChooser.class).stream().anyMatch(Component::isShowing));
            fx(() -> {
                var chooser = dialogControls(JFileChooser.class).stream().filter(Component::isShowing).findFirst().orElseThrow();
                chooser.setSelectedFile(target.toFile());
                chooser.approveSelection();
                return null;
            });
            await(() -> Files.isRegularFile(target) && controls(JTextArea.class).stream().anyMatch(a -> a.getText().startsWith("Saved ")));
            check(Files.readString(target).startsWith(expectedStart), "Swing " + extension + " export saves its expected file format");
        } finally { Files.deleteIfExists(target); }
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
        login(username, System.getenv("HALLSYNC_APPLICATION_TEST_PASSWORD"));
    }

    private static void login(String username, String credential) throws Exception {
        await(() -> enabled("Sign in to HallSync"));
        fx(() -> {
            input("Username").setText(username);
            controls(JPasswordField.class).getFirst().setText(credential);
            return null;
        });
        click("Sign in to HallSync");
        await(() -> enabled("View schedule"));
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
                + " dialogs: " + fx(() -> dialogControls(JLabel.class).stream().filter(Component::isShowing).map(JLabel::getText).toList())
                + " messages: " + fx(() -> controls(JTextArea.class).stream().filter(Component::isShowing)
                        .filter(area -> !area.isEditable()).map(JTextArea::getText).toList()));
    }
    private static <T> T fx(Callable<T> action) throws Exception {
        var future = new FutureTask<>(action);
        SwingUtilities.invokeLater(future);
        return future.get(20, TimeUnit.SECONDS);
    }
    private static void capture(String name) throws Exception {
        captureWindow(name, () -> stage.getContentPane());
    }

    private static void captureDialog(String name) throws Exception {
        captureWindow(name, () -> Arrays.stream(Window.getWindows()).filter(w -> w instanceof JDialog && w.isShowing())
                .map(JDialog.class::cast).findFirst().orElseThrow().getContentPane());
    }

    private static void captureWindow(String name, java.util.function.Supplier<Container> owner) throws Exception {
        Thread.sleep(360);
        fx(() -> {
            var component = owner.get();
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
