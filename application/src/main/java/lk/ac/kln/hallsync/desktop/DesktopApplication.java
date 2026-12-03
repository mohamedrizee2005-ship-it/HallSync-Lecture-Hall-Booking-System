package lk.ac.kln.hallsync.desktop;

import lk.ac.kln.hallsync.ApplicationServices;
import lk.ac.kln.hallsync.LocalConnection;
import lk.ac.kln.hallsync.auth.AdministratorSetupService;
import lk.ac.kln.hallsync.auth.AuthenticatedUser;
import lk.ac.kln.hallsync.model.AccountDraft;
import lk.ac.kln.hallsync.model.LookupOption;

import javax.swing.*;
import java.awt.*;
import java.awt.datatransfer.StringSelection;
import java.awt.event.*;
import java.net.URI;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.prefs.Preferences;

import static lk.ac.kln.hallsync.desktop.Forms.*;

/** Owns the desktop window and serializes JDBC operations away from Swing's event thread. */
public final class DesktopApplication {
    @FunctionalInterface interface Work<T> { T run() throws Exception; }
    @FunctionalInterface interface Change { void run() throws Exception; }
    @FunctionalInterface private interface PasswordWork { void run(char[] password) throws Exception; }

    private final JFrame frame = new JFrame("HallSync | University of Kelaniya");
    private final JPanel surface = new JPanel(new BorderLayout());
    private final Preferences preferences = Preferences.userNodeForPackage(DesktopApplication.class);
    private final Timer refresh = new Timer(60_000, e -> {
        if (this.workspace != null && !this.running && frame.isFocused()) this.workspace.refreshWhenIdle();
    });
    private final Timer noticeTimer = new Timer(5000, e -> clearNotice());
    private Theme theme = new Theme(preferences.getBoolean("dark", true));
    private Path settings;
    private LocalConnection connection;
    private Workspace workspace;
    private AuthenticatedUser user;
    private JComponent notice;

    private JTextArea authMessage;
    private FormDraft themeDraft;
    private int authScroll;
    private String authView = "Sign in";
    private boolean running;
    private int failures;
    private long retryAt;

    public void start(Path config) {
        if (!SwingUtilities.isEventDispatchThread()) throw new IllegalStateException("Start HallSync on the event thread");
        settings = config;
        Motion.setReduced(preferences.getBoolean("reducedMotion", false));
        theme.install();
        frame.setContentPane(surface);
        frame.setIconImage(Theme.photo("kelaniya-campus.jpg"));
        Rectangle display = GraphicsEnvironment.getLocalGraphicsEnvironment().getMaximumWindowBounds();
        frame.setMinimumSize(new Dimension(Math.min(620, display.width), Math.min(490, display.height)));
        frame.setSize(Math.min(1260, display.width - 24), Math.min(820, display.height - 33));
        frame.setLocationRelativeTo(null);
        frame.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override public void windowClosed(WindowEvent e) { refresh.stop(); noticeTimer.stop(); user = null; }
        });
        noticeTimer.setRepeats(false);
        frame.setVisible(true);
        refresh.start();
        reloadConnection();
    }

    Theme theme() { return theme; }
    JFrame stage() { return frame; }
    ApplicationServices services() { return connection.app(); }
    lk.ac.kln.hallsync.DatabaseConfig databaseConfiguration() { return connection.configuration(); }
    AuthenticatedUser user() { return user; }
    boolean admin() { return user != null && user.isAdministrator(); }
    boolean canRequest() { return admin() || user != null && "Lecturer".equals(user.getRole()); }

    List<LookupOption> departments() throws SQLException {
        return services().departments.list().stream()
                .map(d -> new LookupOption(d.getDepartmentId(), d.getDepartmentName())).toList();
    }

    private void reloadConnection() {
        show(authLayout(column(12, theme.title("Starting HallSync"), progress())));
        task(() -> new LocalConnection(settings), local -> {
            connection = local;
            auth(local.ready() ? "Sign in" : "Connection");
            System.out.println("HallSync desktop ready");
        });
    }

    void auth(String view) {
        authView = view;
        switch (view) {
            case "Connection" -> connectionPage();
            case "Sign in" -> loginPage();
            case "Recovery" -> new RecoveryPages(this).reset();
            case "Issue code" -> new RecoveryPages(this).issue();
            default -> task(this::departments, options -> accountPage(view, options));
        }
    }

    JPanel authLayout(JPanel form) {
        boolean restoring = themeDraft != null;
        if (themeDraft != null) {
            themeDraft.restore(authView, form);
            themeDraft = null;
        }
        var card = theme.card(form);
        var holder = new JPanel(null) {
            @Override protected void paintComponent(Graphics graphics) {
                theme.paintBackdrop(graphics, getWidth(), getHeight());
            }
            private int cardWidth() {
                int limit = authView.equals("Sign in") ? 455 : 510;
                return Math.min(limit, Math.max(300, getWidth() - 44));
            }
            private int cardHeight() {
                int width = cardWidth();
                form.setSize(width - 32, form.getHeight());
                return form.getPreferredSize().height + 41;
            }
            @Override public Dimension getPreferredSize() { return new Dimension(cardWidth() + 44, cardHeight() + 48); }
            @Override public void doLayout() {
                int width = cardWidth(), height = cardHeight();
                card.setBounds((getWidth() - width) / 2, Math.max(24, (getHeight() - height) / 2), width, height);
            }
        };
        holder.setBackground(Theme.color(theme.paper));
        holder.add(card);
        var scroll = scroll(holder);
        scroll.setName("Account form");
        if (restoring) {
            int position = authScroll;
            SwingUtilities.invokeLater(() -> scroll.getVerticalScrollBar().setValue(position));
        }
        var brand = theme.label("Your campus.", 51, "#ffffff", false);
        brand.setFont(new Font(Theme.serif(), Font.PLAIN, 51));
        var tagline = theme.label("Your next space.", 48, "#eddbac", false);
        tagline.setFont(new Font(Theme.serif(), Font.ITALIC, 48));
        var top = row(Theme.mark(), column(2, theme.label("HallSync", 20, "#ffffff", true),
                theme.label("University of Kelaniya", 12, "#c3d8ce", false)));
        var copy = column(7, theme.label("LECTURE HALL BOOKING SYSTEM", 11, "#ead6ad", true), brand, tagline,
                theme.label("Find a hall, request a time and keep your schedule in sync.", 14, "#e1ebe5", false));
        var centered = new JPanel(new GridBagLayout());
        centered.setOpaque(false);
        var centeredLayout = new GridBagConstraints();
        centeredLayout.weightx = 1;
        centeredLayout.fill = GridBagConstraints.HORIZONTAL;
        centered.add(copy, centeredLayout);
        var hero = new JPanel(new BorderLayout());
        hero.setOpaque(false);
        pad(hero, 28, 32, 27, 32);
        hero.add(top, BorderLayout.NORTH);
        hero.add(centered);
        hero.add(theme.label("University of Kelaniya  ·  Dalugama, Sri Lanka", 11, "#e1ebe5", false), BorderLayout.SOUTH);
        var photo = Theme.photoPanel("kelaniya-campus.jpg", hero, false);
        var layout = new JPanel(new GridBagLayout()) {
            @Override public void doLayout() {
                boolean wide = getWidth() >= 920;
                int split = wide ? getWidth() * 48 / 100 : 0;
                photo.setVisible(wide);
                photo.setBounds(0, 0, split, getHeight());
                scroll.setBounds(split, 0, getWidth() - split, getHeight());
            }
        };
        layout.add(photo);
        layout.add(scroll);
        return layout;
    }

    JPanel authForm(String eyebrow, String title, String caption) {
        authMessage = theme.paragraph("");
        authMessage.setForeground(Theme.color(theme.rose));
        authMessage.setVisible(false);
        var tools = new JPanel(new BorderLayout());
        tools.setOpaque(false);
        tools.add(theme.eyebrow(eyebrow), BorderLayout.WEST);
        tools.add(appearance(), BorderLayout.EAST);
        return column(11, tools, theme.title(title), theme.paragraph(caption), authMessage);
    }

    JButton themeButton() {
        return theme.button(theme.dark ? "Light mode" : "Dark mode", false, () -> {
            if (workspace == null) {
                themeDraft = FormDraft.capture(authView, surface);
                authScroll = FormDraft.scrollValue(surface, "Account form");
            }
            theme = new Theme(!theme.dark);
            preferences.putBoolean("dark", theme.dark);
            theme.install();
            if (workspace == null) auth(authView);
            else workspace.retheme();
        });
    }

    JPanel appearance() {
        var motion = new JToggleButton("Reduce motion", Motion.reduced());
        theme.compactButton(motion);
        motion.setToolTipText("Turn off interface animations");
        if (Boolean.getBoolean("hallsync.reducedMotion")) motion.setEnabled(false);
        motion.addActionListener(e -> {
            Motion.setReduced(motion.isSelected());
            preferences.putBoolean("reducedMotion", motion.isSelected());
        });
        return inline(themeButton(), motion);
    }

    private void connectionPage() {
        var form = authForm("LOCAL SETUP", "Connect to MySQL",
                "Use the connection account created by HallSync_Setup.sql on this computer.");
        JButton connect;
        if (connection.hasFile()) {
            connect = theme.button("Check again", true, this::reloadConnection);
            append(form, theme.paragraph(connection.problem()), connect,
                    theme.paragraph("If you changed the password, close HallSync and move this settings file to a private folder before restarting."),
                    theme.paragraph(settings.toAbsolutePath().normalize().toString()));
        } else {
            var url = text("jdbc:mysql://127.0.0.1:3306/hallsync_db");
            var username = text("hallsync_app");
            var secret = new JPasswordField(13);
            connect = theme.button("Test & connect", true, () -> {
                String address = url.getText(), name = username.getText();
                withPassword(secret, password -> connection.connect(address, name, password), () -> auth("Sign in"));
            });
            var account = theme.paragraph("MySQL account  ·  hallsync_app");
            onText(username, () -> account.setText("MySQL account  ·  " + username.getText()));
            append(form, account, password("Connection password", secret), connect, disclosure("Database address and username",
                    column(9, field("Database address", url), field("Connection username", username))));
        }
        String sql = "ALTER USER 'hallsync_app'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;";
        var statement = area(sql);
        statement.setEditable(false);
        append(form, disclosure("Can’t find the generated password?", column(8,
                theme.paragraph("In Workbench, open the local root connection and look for the generated password in the CREATE USER result. To replace it, run this statement once in a new query tab."),
                statement, theme.button("Copy SQL", false, () -> {
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(sql), null);
                    notifyUser("SQL copied.", false);
                }))));
        show(authLayout(form));
        connect.putClientProperty("hallsync.fillWidth", true);
        frame.getRootPane().setDefaultButton(connect);
    }

    JPanel disclosure(String title, JComponent content) {
        var reveal = new Transition(content, Theme.color(theme.surface));
        reveal.setVisible(false);
        JButton toggle = theme.button(title, false, () -> {
            reveal.setVisible(!reveal.isVisible());
            if (reveal.isVisible()) reveal.play();
            surface.revalidate();
            surface.repaint();
        });
        return column(5, toggle, reveal);
    }
    private void loginPage() {
        var form = authForm("HALLSYNC", "Welcome back",
                "Sign in with your HallSync username and password.");
        var username = text("");
        var secret = new JPasswordField(13);
        var signIn = theme.button("Sign in to HallSync", true, () -> {
            String name = username.getText();
            char[] password = secret.getPassword();
            secret.setText("");
            task(() -> {
                try {
                    checkAttempts();
                    var found = services().authentication.signIn(name, password);
                    if (found.isEmpty()) {
                        failedAttempt();
                        throw new IllegalArgumentException("The username or password is incorrect, or this account is inactive.");
                    }
                    failures = 0;
                    return found.get();
                } finally { Arrays.fill(password, '\0'); }
            }, identity -> {
                user = identity;
                workspace = new Workspace(this);
                workspace.open("Overview");
            });
        });
        var setup = disclosure("Local installation setup",
                theme.button("Create administrator", false, () -> auth("Administrator")));
        append(form, field("Username", username), password("Password", secret), signIn,
                theme.link("Forgot password?", () -> auth("Recovery")), new JSeparator(),
                theme.eyebrow("NEW TO HALLSYNC?"),
                wrap(7, 7, theme.button("Create a student account", false, () -> register("Student")),
                        theme.button("Register as a lecturer", false, () -> register("Lecturer"))), setup);
        show(authLayout(form));
        signIn.putClientProperty("hallsync.fillWidth", true);
        frame.getRootPane().setDefaultButton(signIn);
    }

    private void register(String role) {
        if (!connection.lecturerRegistrationEnabled()) {
            notifyUser("Run database/HallSync_Setup.sql to enable verified registration.", true);
            return;
        }
        auth(role);
    }

    private void accountPage(String role, List<LookupOption> departments) {
        boolean administrator = role.equals("Administrator"), lecturer = role.equals("Lecturer");
        String title = administrator ? "Set up your administrator" : lecturer ? "Register as a lecturer" : "Create your student account";
        var form = authForm(role.toUpperCase(java.util.Locale.ROOT) + " SETUP", title,
                administrator ? "Create the first usable administrator account."
                        : "Your account can sign in after administrator verification.");
        var dbUser = text("root");
        var dbSecret = new JPasswordField(13);
        var fullName = text(administrator ? "Project Administrator" : "");
        var email = text("");
        var username = text(administrator ? "project_admin" : "");
        var staffId = text("");
        var department = lookup(departments, null, !lecturer);
        var secret = new JPasswordField(13);
        var confirmation = new JPasswordField(13);
        if (administrator) append(form,
                theme.paragraph("Enter the root password you use to open this MySQL server in Workbench. Then choose a separate password for your HallSync account."),
                field("MySQL admin username", dbUser), password("MySQL admin password", dbSecret));
        append(form, field("Full name", fullName), field("Email address", email),
                field("Username", username), field("Department", department));
        if (lecturer) append(form, field("Staff ID", staffId));
        append(form, password("Choose a password", secret), theme.paragraph("Use 8–128 characters for your HallSync sign-in."),
                field("Confirm password", confirmation));
        var submit = theme.button(administrator ? "Create administrator" : "Submit " + role.toLowerCase(java.util.Locale.ROOT) + " application", true, () -> {
            if (!matches(secret, confirmation)) {
                notifyUser("The passwords do not match.", true);
                return;
            }
            var draft = new AccountDraft(optional(department), fullName.getText(), email.getText(), username.getText());
            String databaseUsername = dbUser.getText(), staff = staffId.getText();
            char[] databasePassword = dbSecret.getPassword();
            confirmation.setText("");
            dbSecret.setText("");
            withPassword(secret, password -> {
                try {
                    if (administrator) new AdministratorSetupService().create(connection.configuration(), databaseUsername,
                            databasePassword, draft, password);
                    else if (lecturer) services().accountApplications.register(draft, staff, password);
                    else services().accounts.registerStudent(draft, password);
                } finally { Arrays.fill(databasePassword, '\0'); }
            }, () -> {
                auth("Sign in");
                notifyUser(administrator ? "Administrator created. Sign in with your HallSync account."
                        : "Application received. You can sign in after approval.", false);
            });
        });
        append(form, row(submit, theme.button("Back to sign in", false, () -> auth("Sign in"))));
        show(authLayout(form));
        frame.getRootPane().setDefaultButton(submit);
    }

    private void withPassword(JPasswordField field, PasswordWork operation, Runnable success) {
        char[] password = field.getPassword();
        field.setText("");
        task(() -> {
            try {
                checkAttempts();
                operation.run(password);
                failures = 0;
                return null;
            } catch (Exception e) {
                failedAttempt();
                throw e;
            } finally { Arrays.fill(password, '\0'); }
        }, ignored -> success.run());
    }

    void resetAttempts() { failures = 0; retryAt = 0; }

    void checkAttempts() {
        if (System.currentTimeMillis() < retryAt) throw new SecurityException("Too many attempts. Try again in one minute.");
    }

    void failedAttempt() {
        if (System.currentTimeMillis() >= retryAt && ++failures >= 5) {
            retryAt = System.currentTimeMillis() + 60_000;
            failures = 0;
        }
    }

    static boolean matches(JPasswordField first, JPasswordField second) {
        char[] left = first.getPassword(), right = second.getPassword();
        try { return Arrays.equals(left, right); }
        finally { Arrays.fill(left, '\0'); Arrays.fill(right, '\0'); }
    }
    void logout() {
        user = null;
        workspace = null;
        retryAt = 0;
        failures = 0;
        auth("Sign in");
    }

    void show(JComponent content) {
        frame.getRootPane().setDefaultButton(null);
        clearNotice();
        surface.removeAll();
        surface.setBackground(Theme.color(theme.paper));
        var transition = new Transition(content, Theme.color(theme.paper));
        surface.add(transition);
        surface.revalidate();
        surface.repaint();
        transition.play();
    }

    JScrollPane scroll(Component content) {
        var scroll = new JScrollPane(new ViewportContent(content), JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED, JScrollPane.HORIZONTAL_SCROLLBAR_NEVER);
        scroll.setBorder(null);
        theme.styleScroll(scroll);
        scroll.getViewport().setBackground(Theme.color(theme.paper));
        scroll.getVerticalScrollBar().setUnitIncrement(20);
        return scroll;
    }

    static JProgressBar progress() {
        var bar = new JProgressBar();
        bar.setIndeterminate(!Motion.reduced());
        bar.getAccessibleContext().setAccessibleName("Loading");
        return bar;
    }

    void openLink(String address) {
        try {
            URI uri = URI.create(address);
            if ("https".equals(uri.getScheme()) && Desktop.isDesktopSupported()) Desktop.getDesktop().browse(uri);
        } catch (Exception e) { notifyUser("The link could not open.", true); }
    }

    private static final class SessionExpired extends SecurityException { }

    <T> Work<T> authenticated(Work<T> operation) {
        AuthenticatedUser identity = user;
        return () -> {
            if (identity == null || !services().authentication.stillValid(identity)) throw new SessionExpired();
            return operation.run();
        };
    }

    <T> void task(Work<T> action, Consumer<T> success) {
        runTask(frame.getRootPane(), action, success, error -> notifyUser(message(error), true));
    }

    private <T> void runTask(JRootPane owner, Work<T> action, Consumer<T> success, Consumer<Throwable> failure) {
        if (running) return;
        running = true;
        var glass = new JPanel(new GridBagLayout());
        var waitCard = new Transition(theme.card(theme.eyebrow("PLEASE WAIT"), progress()), Theme.color(theme.paper));
        var position = new GridBagConstraints();
        position.weightx = 1; position.weighty = 1;
        position.anchor = GridBagConstraints.SOUTHEAST;
        position.insets = new Insets(12,12,19,19);
        glass.add(waitCard, position);
        waitCard.setVisible(false);
        var showWait = new Timer(160, e -> { waitCard.setVisible(true); glass.revalidate(); waitCard.play(); });
        showWait.setRepeats(false);
        glass.setOpaque(false);
        glass.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        glass.addMouseListener(new MouseAdapter() { });
        glass.addMouseMotionListener(new MouseMotionAdapter() { });
        owner.setGlassPane(glass);
        glass.setVisible(true);
        showWait.start();
        var disabled = new java.util.ArrayList<Component>();
        suspendInput(owner.getContentPane(), disabled);
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return action.run(); }
            @Override protected void done() {
                showWait.stop();
                running = false;
                glass.setVisible(false);
                disabled.forEach(c -> c.setEnabled(true));
                if (!frame.isDisplayable()) return;
                try { success.accept(get()); }
                catch (ExecutionException ex) { failure.accept(ex.getCause()); }
                catch (InterruptedException ex) { Thread.currentThread().interrupt(); failure.accept(ex); }
                catch (RuntimeException ex) { failure.accept(ex); }
                finally { if (!running && workspace != null) workspace.restorePosition(); }
            }
        }.execute();
    }

    private static void suspendInput(Container parent, List<Component> disabled) {
        for (Component child : parent.getComponents()) {
            if (child instanceof AbstractButton || child instanceof javax.swing.text.JTextComponent
                    || child instanceof JComboBox<?> || child instanceof JTable) {
                if (child.isEnabled()) { child.setEnabled(false); disabled.add(child); }
            } else if (child instanceof Container next) suspendInput(next, disabled);
        }
    }

    void edit(String title, JPanel fields, String actionText, Supplier<Change> build, Runnable after) {
        edit(title, fields, actionText, build, after, null);
    }

    void edit(String title, JPanel fields, String actionText, Supplier<Change> build, Runnable after,
              BooleanSupplier finalStep, JButton... navigation) {
        var dialog = dialog(title);
        var error = theme.paragraph("");
        error.setForeground(Theme.color(theme.rose));
        error.setVisible(false);
        Consumer<Throwable> showError = ex -> {
            if (ex instanceof SessionExpired) { dialog.dispose(); notifyUser(message(ex), true); return; }
            error.setText(message(ex));
            error.setVisible(true);
            dialog.revalidate();
        };
        var submit = theme.button(actionText, true, () -> {
            try {
                Change change = build.get();
                runTask(dialog.getRootPane(), authenticated(() -> { change.run(); return null; }), ignored -> {
                    dialog.dispose();
                    after.run();
                }, showError);
            } catch (RuntimeException ex) { showError.accept(ex); }
        });
        var cancel = theme.button("Cancel", false, dialog::dispose);
        var actions = row(cancel);
        append(actions, navigation);
        append(actions, submit);
        Runnable sync = () -> {
            boolean last = finalStep == null || finalStep.getAsBoolean();
            submit.setVisible(last);
            dialog.getRootPane().setDefaultButton(last ? submit : navigation[navigation.length - 1]);
            dialog.revalidate();
        };
        for (JButton control : navigation) control.addActionListener(e -> SwingUtilities.invokeLater(sync));
        var heading = theme.title(title);
        pad(heading, 16, 22, 13, 22);
        var inner = column(8, fields);
        pad(inner, 9, 22, 16, 22);
        var footer = column(6, error, actions);
        pad(footer, 8, 18, 13, 18);
        dialog.add(heading, BorderLayout.NORTH);
        dialog.add(scroll(inner));
        dialog.add(footer, BorderLayout.SOUTH);
        sync.run();
        present(dialog);
    }

    JDialog dialog(String title) {
        var dialog = new JDialog(frame, title, Dialog.ModalityType.DOCUMENT_MODAL);
        dialog.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        dialog.addWindowListener(new WindowAdapter() {
            @Override public void windowClosing(WindowEvent e) { if (!running) dialog.dispose(); }
        });
        dialog.getContentPane().setBackground(Theme.color(theme.paper));
        dialog.getRootPane().registerKeyboardAction(e -> { if (!running) dialog.dispose(); },
                KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), JComponent.WHEN_IN_FOCUSED_WINDOW);
        return dialog;
    }

    void present(JDialog dialog) {
        dialog.setMinimumSize(new Dimension(420, 290));
        dialog.setSize(Math.min(630, frame.getWidth() - 32), Math.min(650, frame.getHeight() - 48));
        dialog.setLocationRelativeTo(frame);
        if (dialog.getContentPane() instanceof JComponent content) {
            var transition = new Transition(content, Theme.color(theme.paper));
            dialog.setContentPane(transition);
            transition.play();
        }
        dialog.setVisible(true);
    }

    void notifyUser(String text, boolean error) {
        if (error && user == null && authMessage != null && authMessage.isShowing() && authMessage.isVisible()) {
            authMessage.setText(text);
            return;
        }
        if (error && user != null && text.startsWith("Sign in again")) logout();
        clearNotice();
        if (error && user == null && authMessage != null && SwingUtilities.isDescendingFrom(authMessage, surface)) {
            authMessage.setText(text);
            authMessage.setVisible(true);
            surface.revalidate();
        } else {
            var label = theme.paragraph(text);
            if (error) label.setForeground(Theme.color(theme.rose));
            var toast = new Transition(theme.card(theme.eyebrow(error ? "ACTION NEEDED" : "HALLSYNC"), label), Theme.color(theme.paper));
            notice = toast;
            surface.add(notice, BorderLayout.SOUTH);
            surface.revalidate();
            surface.repaint();
            toast.play();
            noticeTimer.restart();
        }
    }
    private void clearNotice() {
        if (notice == null) return;
        surface.remove(notice);
        notice = null;
        surface.revalidate();
        surface.repaint();
    }
    private static String message(Throwable error) {
        if (error instanceof SessionExpired) return "Sign in again. Your account access may have changed.";
        if (error instanceof SQLException sql) {
            return switch (sql.getErrorCode()) {
                case 1045 -> "The database username or password was not accepted.";
                case 1062 -> "That username, email, code or group already exists.";
                case 1142, 1143, 1370 -> "This database login does not have the required permission.";
                case 1146, 1305 -> "A database update is missing. Apply HallSync_Setup.sql.";
                case 1452 -> "A selected record is no longer available. Refresh and try again.";
                case 1205, 1213 -> "Another request changed these records. Refresh and try again.";
                default -> "45000".equals(sql.getSQLState()) ? sql.getMessage()
                        : "We could not reach the database. Check that MySQL is running.";
            };
        }
        if (error instanceof IllegalArgumentException || error instanceof IllegalStateException
                || error instanceof SecurityException) {
            return error.getMessage() == null ? "Check the form and try again." : error.getMessage();
        }
        return "This action could not finish. Check your local connection and try again.";
    }

}
