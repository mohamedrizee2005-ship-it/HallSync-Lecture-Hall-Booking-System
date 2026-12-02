package lk.ac.kln.hallsync;

import lk.ac.kln.hallsync.auth.Argon2PasswordHasher;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Checks the real service and restricted routine against the disposable database fixture. */
public final class RecoveryIntegrationCheck {
    private final DatabaseConfig appConfig;
    private final DatabaseConfig operator;
    private final ApplicationServices app;
    private final char[] original = ("Before-reset-" + UUID.randomUUID()).toCharArray();
    private final char[] replacement = ("After-reset-" + UUID.randomUUID()).toCharArray();

    public static void main(String[] args) throws Exception {
        if (!"1".equals(System.getenv("HALLSYNC_RUN_INTEGRATION_TESTS"))) throw new IllegalStateException("Explicit test enablement required.");
        new RecoveryIntegrationCheck(DatabaseConfig.load(Path.of(args[0]))).run();
    }

    private RecoveryIntegrationCheck(DatabaseConfig config) {
        appConfig = config;
        operator = DatabaseConfig.fromValues(config.getUrl(), System.getenv("HALLSYNC_BOOTSTRAP_TEST_USER"),
                System.getenv("HALLSYNC_BOOTSTRAP_TEST_PASSWORD").toCharArray());
        app = new ApplicationServices(new DatabaseConnectionFactory(appConfig));
    }

    private void run() throws Exception {
        try (var db = new DatabaseConnectionFactory(operator).open()) {
            if (!db.getCatalog().startsWith("hallsync_connection_")) throw new IllegalStateException("Disposable schema required.");
            for (String role : List.of("AdminStaff", "Lecturer", "Student")) {
                String username = "recovery_" + role;
                try (var insert = db.prepareStatement("""
                        INSERT INTO USER_ACCOUNT(FullName,Email,Username,PasswordHash,Role,IsActive)
                        VALUES(?,?,?,?,?,TRUE)
                        """)) {
                    insert.setString(1, "Recovery test " + role);
                    insert.setString(2, username + "@example.invalid");
                    insert.setString(3, username);
                    insert.setString(4, new Argon2PasswordHasher().hash(original));
                    insert.setString(5, role);
                    insert.executeUpdate();
                }
                var before = app.authentication.signIn(username, original).orElseThrow();
                String older = issue(username);
                String current = issue(username);
                deny("A replacement code invalidates the earlier code", () -> reset(username, older));
                deny("A valid code cannot reset a different username", () -> reset("unknown_recovery_user", current));
                reset(username, current);
                check(app.authentication.signIn(username, original).isEmpty(), role + " old password is rejected");
                var after = app.authentication.signIn(username, replacement).orElseThrow();
                check(after.getRole().equals(role) && after.getAccountId() == before.getAccountId(), role + " recovers the same account and role");
                check(!app.authentication.stillValid(before) && app.authentication.stillValid(after), role + " old session is invalidated");
                deny("Consumed recovery code cannot be replayed", () -> reset(username, current));
            }

            String student = "recovery_Student";
            String expired = issue(student);
            DatabaseIntegration.query(db, """
                    UPDATE ACCOUNT_RECOVERY SET ExpiresAt=UTC_TIMESTAMP(6)-INTERVAL 1 SECOND
                    WHERE AccountID=(SELECT AccountID FROM USER_ACCOUNT WHERE Username=?)
                    """, student);
            deny("An expired code cannot change the password", () -> reset(student, expired));
            String disabled = issue(student);
            DatabaseIntegration.query(db, "UPDATE USER_ACCOUNT SET IsActive=FALSE WHERE Username=?", student);
            deny("An inactive account cannot redeem a code", () -> reset(student, disabled));
            try { issue(student); throw new AssertionError("Inactive account received a code"); }
            catch (IllegalArgumentException expected) { System.out.println("PASS - Operators cannot issue codes for inactive accounts"); }
            DatabaseIntegration.query(db, "UPDATE USER_ACCOUNT SET IsActive=TRUE WHERE Username=?", student);
            String beforePromotion = issue(student);
            DatabaseIntegration.query(db, "UPDATE USER_ACCOUNT SET Role='AdminStaff' WHERE Username=?", student);
            deny("A code issued for a former role cannot recover the promoted account", () -> reset(student, beforePromotion));

            try {
                app.passwordRecovery.issue(appConfig, appConfig.getUsername(), appConfig.getPassword().toCharArray(), student);
                throw new AssertionError("Application login issued a recovery code");
            } catch (SQLException e) {
                if (e.getErrorCode() != 1142 && e.getErrorCode() != 1143) throw e;
                System.out.println("PASS - The restricted application login cannot issue recovery codes");
            }
            String racing = issue(student);
            try (var pool = Executors.newFixedThreadPool(2)) {
                var gate = new CyclicBarrier(2);
                var a = pool.submit(() -> attempt(gate, student, racing));
                var b = pool.submit(() -> attempt(gate, student, racing));
                check(a.get(16, TimeUnit.SECONDS) != b.get(16, TimeUnit.SECONDS), "Concurrent redemption lets exactly one attempt succeed");
            }
        }
    }
    private boolean attempt(CyclicBarrier gate, String username, String code) throws Exception {
        gate.await(5, TimeUnit.SECONDS);
        try { reset(username, code); return true; }
        catch (SQLException e) { if ("45000".equals(e.getSQLState())) return false; throw e; }
    }
    private String issue(String username) throws SQLException {
        return app.passwordRecovery.issue(appConfig, operator.getUsername(), operator.getPassword().toCharArray(), username);
    }
    private void reset(String username, String code) throws SQLException {
        app.passwordRecovery.reset(username, code.toCharArray(), replacement);
    }
    private void deny(String message, DatabaseIntegration.SqlWork action) throws SQLException {
        try { action.run(); throw new AssertionError(message); }
        catch (SQLException e) { if (!"45000".equals(e.getSQLState())) throw e; }
        System.out.println("PASS - " + message);
    }
    private void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        System.out.println("PASS - " + message);
    }
}
