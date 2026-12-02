package lk.ac.kln.hallsync.desktop;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.util.Duration;
import lk.ac.kln.hallsync.ApplicationServices;
import lk.ac.kln.hallsync.auth.AdministratorSetupService;
import lk.ac.kln.hallsync.auth.AuthenticatedUser;
import lk.ac.kln.hallsync.model.AccountDraft;
import lk.ac.kln.hallsync.model.LookupOption;
import lk.ac.kln.hallsync.LocalConnection;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.prefs.Preferences;

import static lk.ac.kln.hallsync.desktop.Forms.*;

/** Native entry point. JavaFX controls call existing Java services on a dedicated worker. */
public final class DesktopApplication extends Application {
    @FunctionalInterface interface Work<T> { T run() throws Exception; }
    @FunctionalInterface interface Change { void run() throws Exception; }
    @FunctionalInterface private interface PasswordWork { void run(char[] password) throws Exception; }

    private final java.util.concurrent.ExecutorService worker = Executors.newSingleThreadExecutor(r -> {
        var thread = new Thread(r, "HallSync database worker");
        thread.setDaemon(true);
        return thread;
    });
    private final Preferences preferences = Preferences.userNodeForPackage(DesktopApplication.class);
    private final StackPane frame = new StackPane();
    private final javafx.animation.Timeline refresh = new javafx.animation.Timeline();
    private final PauseTransition hideNotice = new PauseTransition(Duration.seconds(5));
    private Stage stage;
    private Path settings;
    private LocalConnection connection;
    private AuthenticatedUser user;
    private Theme theme;
    private Workspace workspace;
    private Node notice;
    private String authView = "Sign in";
    private int failures;
    private long retryAt;
    private boolean running;

    @Override public void start(Stage window) {
        var args = getParameters().getRaw();
        start(window, Path.of(args.isEmpty() ? "db.local.properties" : args.get(0)));
    }

    void start(Stage window, Path config) {
        stage = window;
        settings = config;
        theme = new Theme(preferences.getBoolean("dark", true));
        stage.setTitle("HallSync | University of Kelaniya");
        stage.getIcons().add(Theme.photo("kelaniya-campus.jpg"));
        stage.setMinWidth(650);
        stage.setMinHeight(560);
        stage.setScene(new Scene(frame, 1260, 820));
        hideNotice.setOnFinished(e -> {
            if (notice != null) frame.getChildren().remove(notice);
        });
        stage.show();
        refresh.getKeyFrames().add(new javafx.animation.KeyFrame(Duration.minutes(1), event -> {
            if (workspace != null && !running && stage.isFocused()) workspace.refreshWhenIdle();
        }));
        refresh.setCycleCount(javafx.animation.Animation.INDEFINITE);
        refresh.play();
        reloadConnection();
    }

    Theme theme() { return theme; }
    Stage stage() { return stage; }
    ApplicationServices services() { return connection.app(); }
    AuthenticatedUser user() { return user; }
    boolean admin() { return user != null && user.isAdministrator(); }
    boolean canRequest() { return admin() || user != null && "Lecturer".equals(user.getRole()); }

    List<LookupOption> departments() throws SQLException {
        return services().departments.list().stream()
                .map(d -> new LookupOption(d.getDepartmentId(), d.getDepartmentName())).toList();
    }

    private void reloadConnection() {
        show(authLayout(new VBox(14, theme.title("Starting HallSync"), new ProgressIndicator())));
        task(() -> new LocalConnection(settings), result -> {
            connection = result;
            auth(result.ready() ? "Sign in" : "Connection");
            System.out.println("HallSync desktop ready");
        });
    }

    private void auth(String view) {
        authView = view;
        switch (view) {
            case "Connection" -> connectionPage();
            case "Sign in" -> loginPage();
            default -> task(this::departments, options -> accountPage(view, options));
        }
    }

    private Node authLayout(VBox form) {
        form.setMaxWidth(authView.equals("Sign in") ? 430 : 550);
        form.setPadding(new Insets(34));
        var formHolder = new VBox(form);
        formHolder.setAlignment(Pos.CENTER);
        var scroll = scroll(formHolder);
        scroll.setFitToHeight(true);
        var copy = new VBox(20);
        copy.setPadding(new Insets(42));
        copy.setAlignment(Pos.CENTER_LEFT);
        var brand = theme.label("LECTURE HALL BOOKING SYSTEM", 11, "#ead6ad", true);
        var title = theme.label("Your campus.", 52, "#ffffff", false);
        title.setFont(Font.font(Theme.serif(), 52));
        var accent = theme.label("Your next space.", 50, "#eddbac", false);
        accent.setFont(Font.font(Theme.serif(), javafx.scene.text.FontPosture.ITALIC, 50));
        var subtitle = theme.label("Find a hall, request a time and keep your schedule in sync.", 16, "#d9e6df", false);
        subtitle.setWrapText(true);
        copy.getChildren().addAll(brand, new VBox(0, title, accent), subtitle);
        var institution = row(Theme.mark(), new VBox(2, theme.label("HallSync", 18, "#ffffff", true),
                theme.label("University of Kelaniya", 11, "#c3d8ce", false)));
        var location = theme.label("University of Kelaniya  ·  Dalugama, Sri Lanka", 11, "#d9e6df", false);
        var brandPanel = new BorderPane(copy);
        brandPanel.setTop(institution);
        brandPanel.setBottom(location);
        BorderPane.setMargin(institution, new Insets(28, 34, 0, 34));
        BorderPane.setMargin(location, new Insets(0, 34, 26, 34));
        var photo = Theme.photoPanel("kelaniya-campus.jpg", brandPanel);
        photo.setMinWidth(0);
        photo.prefWidthProperty().bind(frame.widthProperty().multiply(.50));
        photo.visibleProperty().bind(frame.widthProperty().greaterThan(1000));
        photo.managedProperty().bind(photo.visibleProperty());
        HBox.setHgrow(scroll, Priority.ALWAYS);
        var layout = new HBox(photo, scroll);
        layout.setStyle("-fx-background-color:" + theme.paper + ";");
        return layout;
    }

    private VBox authForm(String eyebrow, String title, String subtitle) {
        return new VBox(12, row(theme.eyebrow(eyebrow), themeButton()), theme.title(title),
                theme.paragraph(subtitle));
    }

    Button themeButton() {
        return theme.button(theme.dark ? "Light mode" : "Dark mode", false, () -> {
            if (running) return;
            theme = new Theme(!theme.dark);
            preferences.putBoolean("dark", theme.dark);
            if (workspace == null) auth(authView);
            else workspace.redraw();
        });
    }

    private void connectionPage() {
        var form = authForm("YOUR WORKSPACE", "One connection.\nEverything in sync.",
                "Connect HallSync to your local MySQL database.");
        if (connection.hasFile()) {
            form.getChildren().addAll(theme.paragraph(connection.problem()),
                    theme.button("Check again", true, this::reloadConnection));
        } else {
            var url = text("jdbc:mysql://127.0.0.1:3306/hallsync_db");
            var username = text("hallsync_app");
            var secret = new PasswordField();
            var connect = theme.button("Test & connect", true, () -> {
                String address = url.getText(), name = username.getText();
                withPassword(secret, password -> connection.connect(address, name, password),
                        () -> auth("Sign in"));
            });
            connect.setDefaultButton(true);
            form.getChildren().addAll(field("Database address", url), field("Connection username", username),
                    password("Connection password", secret), connect,
                    theme.paragraph("First installation? Run database/HallSync_Setup.sql in MySQL Workbench."));
        }
        show(authLayout(form));
    }

    private void loginPage() {
        var form = authForm("YOUR CAMPUS, IN SYNC", "Welcome back.",
                "Sign in to find a space and make your day happen.");
        var username = text("");
        var secret = new PasswordField();
        var signIn = theme.button("Sign in to HallSync", true, () -> {
            String name = username.getText();
            char[] password = secret.getText().toCharArray();
            secret.clear();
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
        signIn.setDefaultButton(true);
        signIn.setMaxWidth(Double.MAX_VALUE);
        var setup = new TitledPane("Local installation setup",
                theme.button("Create administrator", false, () -> auth("Administrator")));
        setup.setExpanded(false);
        form.getChildren().addAll(field("Username", username), password("Password", secret), signIn,
                theme.eyebrow("NEW TO HALLSYNC?"),
                new FlowPane(7, 7, theme.button("Create a student account", false, () -> register("Student")),
                        theme.button("Register as a lecturer", false, () -> register("Lecturer"))), setup);
        show(authLayout(form));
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
        String title = administrator ? "Set up your administrator" : lecturer ? "Join as a lecturer." : "Create your student account.";
        var form = authForm(role.toUpperCase(java.util.Locale.ROOT) + " SETUP", title,
                administrator ? "Create the first usable administrator account."
                        : "Your account can sign in after administrator verification.");
        var dbUser = text("root");
        var dbSecret = new PasswordField();
        var fullName = text(administrator ? "Project Administrator" : "");
        var email = text("");
        var username = text(administrator ? "project_admin" : "");
        var staffId = text("");
        var department = lookup(departments, null, !lecturer);
        var secret = new PasswordField();
        var confirmation = new PasswordField();
        if (administrator) form.getChildren().addAll(
                theme.paragraph("MySQL administrator access is required. These credentials are used once."),
                field("MySQL admin username", dbUser), password("MySQL admin password", dbSecret));
        form.getChildren().addAll(field("Full name", fullName), field("Email address", email),
                field("Username", username), field("Department", department));
        if (lecturer) form.getChildren().add(field("Staff ID", staffId));
        form.getChildren().addAll(password("Choose a password", secret), field("Confirm password", confirmation));
        var submit = theme.button(administrator ? "Create administrator" : "Submit " + role.toLowerCase(java.util.Locale.ROOT) + " application", true, () -> {
            if (!secret.getText().equals(confirmation.getText())) {
                notifyUser("The passwords do not match.", true);
                return;
            }
            var draft = new AccountDraft(optional(department), fullName.getText(), email.getText(), username.getText());
            String databaseUsername = dbUser.getText(), staff = staffId.getText();
            char[] databasePassword = dbSecret.getText().toCharArray();
            confirmation.clear();
            dbSecret.clear();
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
        submit.setDefaultButton(true);
        form.getChildren().add(row(submit, theme.button("Back to sign in", false, () -> auth("Sign in"))));
        show(authLayout(form));
    }

    private void withPassword(PasswordField field, PasswordWork operation, Runnable success) {
        char[] password = field.getText().toCharArray();
        field.clear();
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

    private void checkAttempts() {
        if (System.currentTimeMillis() < retryAt) throw new SecurityException("Too many attempts. Try again in one minute.");
    }

    private void failedAttempt() {
        if (System.currentTimeMillis() >= retryAt && ++failures >= 5) {
            retryAt = System.currentTimeMillis() + 60_000;
            failures = 0;
        }
    }

    void logout() {
        user = null;
        workspace = null;
        retryAt = 0;
        failures = 0;
        auth("Sign in");
    }

    void show(Node content) {
        theme.root(frame);
        frame.setBackground(new Background(new BackgroundFill(Color.web(theme.paper), CornerRadii.EMPTY, Insets.EMPTY)));
        frame.getChildren().setAll(content);
        var fade = new FadeTransition(Duration.millis(150), content);
        fade.setFromValue(0.86);
        fade.setToValue(1);
        fade.play();
    }

    ScrollPane scroll(Node content) {
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background-color:transparent;-fx-background-insets:0;-fx-padding:0;");
        return scroll;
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
        runTask(frame, action, success, error -> notifyUser(message(error), true));
    }

    private <T> void runTask(Region owner, Work<T> action, Consumer<T> success, Consumer<Throwable> failure) {
        if (running) return;
        running = true;
        owner.setDisable(true);
        owner.setCursor(javafx.scene.Cursor.WAIT);
        var task = new javafx.concurrent.Task<T>() {
            @Override protected T call() throws Exception { return action.run(); }
        };
        task.setOnSucceeded(e -> {
            finish(owner);
            try { success.accept(task.getValue()); }
            catch (RuntimeException ex) { failure.accept(ex); }
        });
        task.setOnFailed(e -> {
            finish(owner);
            failure.accept(task.getException());
        });
        worker.execute(task);
    }

    private void finish(Region node) {
        running = false;
        node.setDisable(false);
        node.setCursor(javafx.scene.Cursor.DEFAULT);
    }

    void edit(String title, VBox fields, String actionText, Supplier<Change> build, Runnable after) {
        var dialog = new Stage();
        dialog.initOwner(stage);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.setTitle(title);
        var error = theme.paragraph("");
        error.setStyle("-fx-text-fill:" + theme.rose + ";");
        error.setVisible(false);
        error.setManaged(false);
        Consumer<Throwable> showError = ex -> {
            if (ex instanceof SessionExpired) {
                dialog.close();
                notifyUser(message(ex), true);
                return;
            }
            error.setText(message(ex));
            error.setManaged(true);
            error.setVisible(true);
        };
        var controls = new VBox(12);
        controls.setPadding(new Insets(22));
        var submit = theme.button(actionText, true, () -> {
            try {
                Change change = build.get();
                runTask(controls, authenticated(() -> { change.run(); return null; }), ignored -> {
                    dialog.close();
                    after.run();
                }, showError);
            } catch (RuntimeException ex) { showError.accept(ex); }
        });
        submit.setDefaultButton(true);
        controls.getChildren().addAll(theme.title(title), fields, error,
                row(submit, theme.button("Cancel", false, dialog::close)));
        theme.root(controls);
        controls.setBackground(new Background(new BackgroundFill(Color.web(theme.paper), CornerRadii.EMPTY, Insets.EMPTY)));
        var scroll = scroll(controls);
        theme.root(scroll);
        dialog.setScene(new Scene(scroll, 590, Math.min(680, stage.getHeight() - 30)));
        dialog.setMinWidth(420);
        dialog.setMinHeight(290);
        dialog.setOnCloseRequest(event -> { if (running) event.consume(); });
        dialog.show();
    }

    void notifyUser(String message, boolean error) {
        if (notice != null) frame.getChildren().remove(notice);
        var label = theme.paragraph(message);
        if (error && user != null && message.startsWith("Sign in again")) logout();
        label.setStyle("-fx-text-fill:" + (error ? theme.rose : theme.ink) + ";");
        var card = theme.card(label);
        card.setMaxWidth(510);
        card.setMaxHeight(Region.USE_PREF_SIZE);
        StackPane.setAlignment(card, Pos.BOTTOM_RIGHT);
        StackPane.setMargin(card, new Insets(18));
        notice = card;
        frame.getChildren().add(card);
        hideNotice.playFromStart();
    }

    private static String message(Throwable error) {
        if (error instanceof SessionExpired) return "Sign in again. Your account access may have changed.";
        if (error instanceof SQLException sql) {
            return switch (sql.getErrorCode()) {
                case 1045 -> "The database username or password was not accepted.";
                case 1062 -> "That username, email, code or group already exists.";
                case 1142, 1370 -> "This database login does not have the required permission.";
                case 1305 -> "A database update is missing. Apply HallSync_Setup.sql.";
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

    @Override public void stop() {
        refresh.stop();
        worker.shutdownNow();
    }
}
