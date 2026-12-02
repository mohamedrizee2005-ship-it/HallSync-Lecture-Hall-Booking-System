package lk.ac.kln.hallsync.desktop;

import javafx.animation.FadeTransition;
import javafx.animation.PauseTransition;
import javafx.application.Application;
import javafx.beans.property.SimpleStringProperty;
import javafx.beans.value.ObservableBooleanValue;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.input.Clipboard;
import javafx.scene.input.ClipboardContent;
import javafx.scene.text.Font;
import javafx.stage.Modality;
import javafx.stage.Screen;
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
    private final SimpleStringProperty themeAction = new SimpleStringProperty();
    private Label authMessage;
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
        themeAction.set(theme.dark ? "Light mode" : "Dark mode");
        stage.setTitle("HallSync | University of Kelaniya");
        stage.getIcons().add(Theme.photo("kelaniya-campus.jpg"));
        var display = Screen.getPrimary().getVisualBounds();
        stage.setMinWidth(Math.min(620, display.getWidth()));
        stage.setMinHeight(Math.min(490, display.getHeight() - 45));
        stage.setScene(new Scene(frame, Math.min(1260, display.getWidth() - 24),
                Math.min(820, display.getHeight() - 66)));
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
        form.setMaxWidth(authView.equals("Sign in") ? 458 : 516);
        form.setPadding(new Insets(26));
        form.setStyle("-fx-background-color:-hs-surface;-fx-border-color:-hs-line;-fx-background-radius:16;-fx-border-radius:16;");
        var formHolder = new VBox(form);
        formHolder.setAlignment(Pos.CENTER);
        formHolder.setPadding(new Insets(24));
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
        photo.visibleProperty().bind(frame.widthProperty().greaterThanOrEqualTo(920));
        photo.managedProperty().bind(photo.visibleProperty());
        HBox.setHgrow(scroll, Priority.ALWAYS);
        var layout = new HBox(photo, scroll);
        layout.setStyle("-fx-background-color:" + theme.paper + ";");
        return layout;
    }

    private VBox authForm(String eyebrow, String title, String subtitle) {
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var institution = theme.label("University of Kelaniya", 14, theme.ink, true);
        institution.visibleProperty().bind(frame.widthProperty().lessThan(920));
        institution.managedProperty().bind(institution.visibleProperty());
        var tools = row(theme.eyebrow(eyebrow), spacer, themeButton());
        authMessage = theme.paragraph("");
        authMessage.setStyle("-fx-text-fill:-hs-rose;-fx-background-color:-hs-rose-bg;-fx-padding:9 12;-fx-background-radius:7;");
        authMessage.visibleProperty().bind(authMessage.textProperty().isNotEmpty());
        authMessage.managedProperty().bind(authMessage.visibleProperty());
        return new VBox(12, institution, tools, theme.title(title), theme.paragraph(subtitle), authMessage);
    }

    Button themeButton() {
        var toggle = theme.button("", false, () -> {
            theme = new Theme(!theme.dark);
            preferences.putBoolean("dark", theme.dark);
            themeAction.set(theme.dark ? "Light mode" : "Dark mode");
            theme.root(frame);
        });
        toggle.textProperty().bind(themeAction);
        return toggle;
    }

    private void connectionPage() {
        var form = authForm("LOCAL SETUP", "Connect to MySQL",
                "Use the connection account created by HallSync_Setup.sql on this computer.");
        if (connection.hasFile()) {
            form.getChildren().addAll(theme.paragraph(connection.problem()),
                    theme.button("Check again", true, this::reloadConnection),
                    theme.paragraph("If you changed the connection password, close HallSync, move this settings file to a private folder, then start HallSync again."),
                    theme.paragraph(settings.toAbsolutePath().normalize().toString()));
        } else {
            var url = text("jdbc:mysql://127.0.0.1:3306/hallsync_db");
            var username = text("hallsync_app");
            var secret = new PasswordField();
            var connect = theme.button("Test & connect", true, () -> {
                String address = url.getText(), name = username.getText();
                withPassword(secret, password -> connection.connect(address, name, password),
                        () -> auth("Sign in"));
            });
            connect.setMaxWidth(Double.MAX_VALUE);
            connect.setDefaultButton(true);
            var settingsPane = disclosure("Database address and username",
                    new VBox(10, field("Database address", url), field("Connection username", username)));
            var account = theme.paragraph("MySQL account  ·  hallsync_app");
            account.textProperty().bind(javafx.beans.binding.Bindings.concat("MySQL account  ·  ", username.textProperty()));
            form.getChildren().addAll(account, password("Connection password", secret), connect, settingsPane);
        }
        form.getChildren().add(passwordHelp());
        show(authLayout(form));
    }

    private TitledPane passwordHelp() {
        String sql = "ALTER USER 'hallsync_app'@'127.0.0.1' IDENTIFIED BY RANDOM PASSWORD;";
        var statement = new TextArea(sql);
        statement.setEditable(false);
        statement.setWrapText(true);
        statement.setPrefRowCount(2);
        statement.setAccessibleText("SQL to generate a new connection password");
        var copy = theme.button("Copy SQL", false, () -> {
            var data = new ClipboardContent();
            data.putString(sql);
            if (Clipboard.getSystemClipboard().setContent(data)) notifyUser("SQL copied.", false);
        });
        return disclosure("Can’t find the generated password?", new VBox(8,
                theme.paragraph("In Workbench, open the local root connection and look for the generated password column in the CREATE USER result grid."),
                theme.paragraph("If you need a replacement, open a new SQL tab and run this statement once. Copy the new password from its result grid and use it here."),
                statement, copy));
    }

    private static TitledPane disclosure(String title, Node node) {
        var pane = new TitledPane(title, node);
        pane.setExpanded(false);
        return pane;
    }

    private void loginPage() {
        var form = authForm("HALLSYNC", "Welcome back",
                "Sign in with your HallSync username and password.");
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
        var setup = disclosure("Local installation setup",
                theme.button("Create administrator", false, () -> auth("Administrator")));
        form.getChildren().addAll(field("Username", username), password("Password", secret), signIn, new Separator(),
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
        String title = administrator ? "Set up your administrator" : lecturer ? "Register as a lecturer" : "Create your student account";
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
                theme.paragraph("Enter the root password you use to open this MySQL server in Workbench. Then choose a separate password for your HallSync account."),
                field("MySQL admin username", dbUser), password("MySQL admin password", dbSecret));
        form.getChildren().addAll(field("Full name", fullName), field("Email address", email),
                field("Username", username), field("Department", department));
        if (lecturer) form.getChildren().add(field("Staff ID", staffId));
        form.getChildren().addAll(password("Choose a password", secret), theme.paragraph("Use 8–128 characters for your HallSync sign-in."),
                field("Confirm password", confirmation));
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
        frame.getChildren().setAll(content);
        var fade = new FadeTransition(Duration.millis(150), content);
        fade.setFromValue(0.86);
        fade.setToValue(1);
        fade.play();
    }

    ScrollPane scroll(Node content) {
        var scroll = new ScrollPane(content);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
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
        edit(title, fields, actionText, build, after, null);
    }

    void edit(String title, VBox fields, String actionText, Supplier<Change> build, Runnable after,
              ObservableBooleanValue finalStep, Button... navigation) {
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
        var controls = new BorderPane();
        var submit = theme.button(actionText, true, () -> {
            try {
                Change change = build.get();
                runTask(controls, authenticated(() -> { change.run(); return null; }), ignored -> {
                    dialog.close();
                    after.run();
                }, showError);
            } catch (RuntimeException ex) { showError.accept(ex); }
        });
        if (finalStep == null) submit.setDefaultButton(true);
        else {
            submit.visibleProperty().bind(finalStep);
            submit.managedProperty().bind(finalStep);
            submit.defaultButtonProperty().bind(finalStep);
        }
        var cancel = theme.button("Cancel", false, dialog::close);
        cancel.setCancelButton(true);
        var spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);
        var actions = row(cancel, spacer);
        actions.getChildren().addAll(navigation);
        actions.getChildren().add(submit);
        var footer = new VBox(8, error, actions);
        footer.setPadding(new Insets(12, 22, 15, 22));
        footer.setStyle("-fx-background-color:-hs-surface;-fx-border-color:-hs-line transparent transparent transparent;");
        var heading = theme.title(title);
        heading.setPadding(new Insets(17, 22, 12, 22));
        var inner = new VBox(fields);
        inner.setPadding(new Insets(8, 22, 18, 22));
        controls.setTop(heading);
        controls.setCenter(scroll(inner));
        controls.setBottom(footer);
        theme.root(controls);
        dialog.setScene(new Scene(controls, Math.min(590, stage.getWidth() - 32), Math.min(670, stage.getHeight() - 55)));
        dialog.setMinWidth(420);
        dialog.setMinHeight(290);
        dialog.setOnCloseRequest(event -> { if (running) event.consume(); });
        dialog.show();
    }

    void notifyUser(String message, boolean error) {
        if (error && user == null && authMessage != null && authMessage.getScene() == frame.getScene()) {
            authMessage.setText(message);
            return;
        }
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
