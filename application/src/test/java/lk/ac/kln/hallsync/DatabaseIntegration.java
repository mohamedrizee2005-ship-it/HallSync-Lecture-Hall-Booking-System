package lk.ac.kln.hallsync;

import com.google.gson.JsonParser;
import lk.ac.kln.hallsync.auth.Argon2PasswordHasher;

import java.io.*;
import java.nio.file.*;
import java.sql.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.jar.JarFile;

import static java.nio.charset.StandardCharsets.UTF_8;

/** Runs the shipped installer and Java integration suites on uniquely named disposable schemas. */
public final class DatabaseIntegration {
    private final String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    private final String schema = "hallsync_connection_" + suffix, first = schema + "_fresh";
    private final String role = "hs_role_" + suffix, firstRole = role + "_fresh";
    private final String login = "hs_app_" + suffix, firstLogin = login + "_fresh", owner = "hs_owner_" + suffix;
    private final Path root;
    private final String sql;
    private final String host = System.getenv().getOrDefault("HALLSYNC_TEST_HOST", "127.0.0.1");
    private final String port = System.getenv().getOrDefault("HALLSYNC_TEST_PORT", "3306");
    private final String testUser = System.getenv().getOrDefault("HALLSYNC_TEST_USER", "root");
    private final String testPassword = System.getenv().getOrDefault("HALLSYNC_TEST_PASSWORD", "");
    private final String clientHost = Boolean.parseBoolean(System.getenv("HALLSYNC_TEST_DOCKER")) ? "%" : "127.0.0.1";
    private int checks;

    private DatabaseIntegration(Path root) throws IOException {
        this.root = root;
        sql = Files.readString(root.resolve("database/HallSync_Setup.sql"));
    }

    public static void main(String[] args) throws Exception {
        if (!"1".equals(System.getenv("HALLSYNC_RUN_INTEGRATION_TESTS"))) throw new IllegalStateException("Use a disposable test server and explicitly enable integration tests.");
        new DatabaseIntegration(Path.of(".").toAbsolutePath().normalize()).run(Arrays.asList(args).contains("--database-only"));
    }

    private String url(String db) { return "jdbc:mysql://" + host + ":" + port + "/" + db; }
    private Connection admin(String db) throws SQLException { return DriverManager.getConnection(url(db), testUser, testPassword); }

    static List<List<String>> query(Connection c, String command, Object... values) throws SQLException {
        var rows = new ArrayList<List<String>>();
        try (var statement = c.prepareStatement(command)) {
            for (int i = 0; i < values.length; i++) statement.setObject(i + 1, values[i]);
            boolean results = statement.execute();
            while (results || statement.getUpdateCount() != -1) {
                if (results) try (var rs = statement.getResultSet()) {
                    int columns = rs.getMetaData().getColumnCount();
                    while (rs.next()) {
                        var row = new ArrayList<String>();
                        for (int i = 1; i <= columns; i++) row.add(rs.getString(i));
                        rows.add(row);
                    }
                }
                results = statement.getMoreResults();
            }
        }
        return rows;
    }
    static String scalar(Connection c, String sql, Object... params) throws SQLException { return query(c, sql, params).getFirst().getFirst(); }
    static int id(Connection c, String sql, Object... params) throws SQLException { return Integer.parseInt(scalar(c, sql, params)); }

    static List<String> statements(String script) {
        var results = new ArrayList<String>();
        String separator = ";";
        var body = new StringBuilder();
        for (String line : script.lines().toList()) {
            String trimmed = line.strip();
            if (trimmed.isEmpty() || trimmed.startsWith("--")) continue;
            if (trimmed.startsWith("DELIMITER ")) {
                if (!body.isEmpty()) throw new IllegalArgumentException("Unterminated statement");
                separator = trimmed.substring(10).strip();
                continue;
            }
            body.append(line).append('\n');
            if (trimmed.endsWith(separator)) {
                String statement = body.toString().strip();
                results.add(statement.substring(0, statement.length() - separator.length()));
                body.setLength(0);
            }
        }
        if (!body.isEmpty()) throw new IllegalArgumentException("Unterminated final statement");
        return results;
    }

    private String install(Connection c, String db, String grants, String account, boolean fixtures) throws SQLException {
        String script = sql.replace("hallsync_db", db).replace("hallsync_application", grants)
                .replace("'hallsync_app'@'127.0.0.1'", "'" + account + "'@'" + clientHost + "'");
        query(c, "SET @hallsync_test_mode=" + (fixtures ? 1 : 0));
        String password = null;
        for (String command : statements(script)) {
            var rows = query(c, command);
            if (command.startsWith("CREATE USER IF NOT EXISTS") && !rows.isEmpty()) password = rows.getFirst().get(2);
            if (command.startsWith("SELECT 'Base tables'"))
                for (var row : rows) check("Installer count · " + row.getFirst(), row.get(1).equals(row.get(2)));
        }
        return password;
    }
    private Map<String, List<List<String>>> snapshot(Connection c, String... tables) throws SQLException {
        var data = new LinkedHashMap<String, List<List<String>>>();
        for (String table : tables) data.put(table, query(c, "SELECT * FROM " + table + " ORDER BY 1"));
        return data;
    }
    private String ownerPassword(Connection c, String db) throws SQLException {
        String result = query(c, "CREATE USER '" + owner + "'@'%' IDENTIFIED BY RANDOM PASSWORD REQUIRE SSL").getFirst().get(2);
        query(c, "GRANT ALL PRIVILEGES ON " + db + ".* TO '" + owner + "'@'%'");
        return result;
    }
    private void removeOwner(Connection c) throws SQLException { query(c, "DROP USER IF EXISTS '" + owner + "'@'%'"); }
    void check(String name, boolean condition) {
        if (!condition) throw new AssertionError(name);
        checks++;
        System.out.println("PASS - " + name);
    }
    @FunctionalInterface interface SqlWork { void run() throws SQLException; }
    void rejected(String name, int code, SqlWork work) throws SQLException {
        try { work.run(); }
        catch (SQLException e) { if (e.getErrorCode() != code) throw e; check(name, true); return; }
        throw new AssertionError(name + " unexpectedly succeeded");
    }

    private void run(boolean dbOnly) throws Exception {
        Path temp = Files.createTempDirectory("hallsync-check-");
        try (var c = admin("")) {
            try {
                check("MySQL fixture is 8.0.46", scalar(c, "SELECT VERSION()").startsWith("8.0.46"));
                String firstPassword = install(c, first, firstRole, firstLogin, false);
                check("Fresh setup creates no accounts or bookings", id(c, "SELECT COUNT(*) FROM USER_ACCOUNT") == 0
                        && id(c, "SELECT COUNT(*) FROM BOOKING") == 0);
                check("Fresh setup seeds 14 active rooms and 1495 published seats",
                        id(c, "SELECT COUNT(*) FROM LECTURE_HALL WHERE OperationalStatus='Active'") == 14
                                && id(c, "SELECT SUM(Capacity) FROM LECTURE_HALL") == 1495);
                check("Per-room equipment is entered only after inspection", id(c, "SELECT COUNT(*) FROM HALL_FACILITY") == 0);
                check("Fresh setup is repeatable", install(c, first, firstRole, firstLogin, false) == null);
                if (!dbOnly) {
                    var env = environment(firstPassword, ownerPassword(c, first));
                    var firstConfig = config(temp, first, firstLogin);
                    runJava("desktop.DesktopIntegrationCheck", temp, firstConfig, env, "--first-install");
                    runJava("WebIntegrationCheck", temp, firstConfig, env, "--first-install");
                    removeOwner(c);
                }

                var firstSection = sql.substring(0, sql.indexOf("-- SECTION 3:")).replace("hallsync_db", schema);
                for (String statement : statements(firstSection)) query(c, statement);
                query(c, "INSERT INTO DEPARTMENT(DepartmentName) VALUES('Industrial Management')");
                String appPassword = install(c, schema, role, login, true);
                check("Upgrade preserves department ID 1", scalar(c, "SELECT DepartmentName FROM DEPARTMENT WHERE DepartmentID=1").equals("Industrial Management"));
                int demoAdmin = id(c, "SELECT AccountID FROM USER_ACCOUNT WHERE Username='demo_admin_a'");
                int lecturer = id(c, "SELECT AccountID FROM USER_ACCOUNT WHERE Username='demo_lecturer'");
                int hall = id(c, "SELECT MIN(HallID) FROM LECTURE_HALL");
                String hash = scalar(c, "SELECT PasswordHash FROM USER_ACCOUNT WHERE AccountID=?", lecturer);
                query(c, "CALL sp_register_lecturer_application(1,'Prior Lecturer','prior@example.invalid','prior_lecturer',?,'PRIOR-001',@record)", hash);
                query(c, "CALL sp_review_lecturer_application(?,@record,'Approved','Preserve this decision',TRUE)", demoAdmin);
                query(c, "CALL sp_create_booking(?,?,NULL,DATE_ADD(CURRENT_DATE(),INTERVAL 91 DAY),'20:00','21:00','Preserve this reservation','Event',1,JSON_ARRAY(),@old)", lecturer, hall);
                String appColumns = "ApplicationID,AccountID,StaffID,ApplicationStatus,SubmittedAt,ReviewedByID,ReviewedAt,ReviewNote";
                var history = query(c, "SELECT " + appColumns + " FROM ACCOUNT_APPLICATION ORDER BY ApplicationID");
                var before = snapshot(c, "USER_ACCOUNT", "BOOKING", "DEPARTMENT", "BUILDING");
                query(c, "RENAME TABLE ACCOUNT_APPLICATION TO LECTURER_APPLICATION");
                query(c, "ALTER TABLE LECTURER_APPLICATION DROP COLUMN RequestedRole");
                query(c, "DROP TABLE ROOM_ISSUE");
                query(c, "DROP TABLE ACCOUNT_RECOVERY");
                install(c, schema, role, login, true);
                check("Legacy migration preserves accounts, password hashes, departments, buildings and bookings",
                        before.equals(snapshot(c, "USER_ACCOUNT", "BOOKING", "DEPARTMENT", "BUILDING")));
                check("Legacy migration preserves lecturer decision history", history.equals(query(c, "SELECT " + appColumns + " FROM ACCOUNT_APPLICATION ORDER BY ApplicationID")));
                verifyDatabase(c, appPassword);
                if (!dbOnly) {
                    Path config = config(temp, schema, login);
                    var env = environment(appPassword, ownerPassword(c, schema));
                    checkJar();
                    checkConnection(temp, config, env);
                    fixtureAccounts(c, env);
                    runJava("DepartmentIntegrationCheck", temp, config, env);
                    runJava("FullApplicationIntegrationCheck", temp, config, env);
                    runJava("RecoveryIntegrationCheck", temp, config, env);
                    query(c, "DELETE FROM DEPARTMENT WHERE DepartmentName='Chemistry'");
                    query(c, "DELETE FROM BUILDING WHERE BuildingCode='B1'");
                    runJava("WebIntegrationCheck", temp, config, env);
                    runJava("desktop.DesktopIntegrationCheck", temp, config, env);
                    if (System.getProperty("os.name").equals("Linux"))
                        runJava("desktop.DesktopIntegrationCheck", temp, config, env, "--scale-check");
                    var finalRows = snapshot(c, "USER_ACCOUNT", "BOOKING", "DEPARTMENT", "BUILDING", "ACCOUNT_APPLICATION", "ROOM_ISSUE");
                    install(c, schema, role, login, true);
                    check("Rerunning installer retains user records, bookings, decisions and room reports",
                            finalRows.equals(snapshot(c, "USER_ACCOUNT", "BOOKING", "DEPARTMENT", "BUILDING", "ACCOUNT_APPLICATION", "ROOM_ISSUE")));
                }
                System.out.println("JAVA_DATABASE_CHECKS_PASSED=" + checks);
            } finally {
                removeOwner(c);
                for (String account : List.of(login, firstLogin)) query(c, "DROP USER IF EXISTS '" + account + "'@'" + clientHost + "'");
                for (String name : List.of(role, firstRole)) query(c, "DROP ROLE IF EXISTS '" + name + "'");
                for (String name : List.of(schema, first)) query(c, "DROP DATABASE IF EXISTS " + name);
            }
        } finally {
            try (var files = Files.walk(temp)) {
                for (Path file : files.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(file);
            }
        }
    }
    private void verifyDatabase(Connection c, String password) throws Exception {
        rejected("Blank department constraint", 3819, () -> query(c, "INSERT INTO DEPARTMENT(DepartmentName) VALUES('   ')"));
        rejected("Non-null department constraint", 1048, () -> query(c, "INSERT INTO DEPARTMENT(DepartmentName) VALUES(NULL)"));
        rejected("Missing parent constraint", 1452, () -> query(c, "INSERT INTO LECTURE_HALL(BuildingID,HallNo,Capacity) VALUES(2147483647,'INVALID',20)"));
        try (var resource = getClass().getResourceAsStream("/campus.json")) {
            var campus = JsonParser.parseReader(new InputStreamReader(Objects.requireNonNull(resource), UTF_8)).getAsJsonObject();
            for (var faculty : campus.getAsJsonArray("faculties")) for (var name : faculty.getAsJsonObject().getAsJsonArray("departments"))
                check("Sourced department seeded · " + name.getAsString(), id(c, "SELECT COUNT(*) FROM DEPARTMENT WHERE DepartmentName=?", name.getAsString()) == 1);
        }
        try (var app = DriverManager.getConnection(url(schema) + "?sslMode=REQUIRED", login, password)) {
            rejected("Restricted account cannot write bookings directly", 1142, () -> query(app, "INSERT INTO BOOKING(BookingID) VALUES(999999)"));
            rejected("Restricted account cannot read raw credentials", 1142, () -> query(app, "SELECT * FROM USER_ACCOUNT"));
            rejected("Restricted account cannot execute private helpers", 1370, () -> query(app, "CALL _hs_require_actor(1,'ADMIN')"));
            query(app, "SELECT * FROM v_booking_status_totals");
            query(app, "CALL sp_find_available_halls(DATE_ADD(CURRENT_DATE(),INTERVAL 180 DAY),'09:00','10:00',10)");
            check("Restricted account can call public readiness procedure", query(app, "CALL sp_get_lecturer_registration_status()").getFirst().equals(List.of("1", "3")));
        }
        new StoredRuleCheck(this, c, () -> admin(schema)).run();
    }
    private Path config(Path temp, String db, String account) throws IOException {
        Path file = temp.resolve(db + ".properties");
        Files.writeString(file, "db.url=" + url(db) + "\ndb.user=" + account + "\n");
        return file;
    }
    private Map<String, String> environment(String password, String ownerPassword) {
        return new HashMap<>(Map.of("HALLSYNC_RUN_INTEGRATION_TESTS", "1", "HALLSYNC_DB_PASSWORD", password,
                "HALLSYNC_BOOTSTRAP_TEST_USER", owner, "HALLSYNC_BOOTSTRAP_TEST_PASSWORD", ownerPassword,
                "HALLSYNC_APPLICATION_TEST_PASSWORD", "கற்றல்-" + UUID.randomUUID()));
    }
    private void fixtureAccounts(Connection c, Map<String, String> env) throws SQLException {
        String hash = new Argon2PasswordHasher().hash(env.get("HALLSYNC_APPLICATION_TEST_PASSWORD").toCharArray());
        int actor = id(c, "SELECT MIN(AccountID) FROM USER_ACCOUNT WHERE Role='AdminStaff' AND IsActive=1");
        int department = id(c, "SELECT MIN(DepartmentID) FROM DEPARTMENT");
        var roles = Map.of("ci_admin", "AdminStaff", "ci_student", "Student", "ci_lecturer", "Lecturer", "ci_inactive", "AdminStaff", "ci_bad_hash", "Student");
        for (var entry : roles.entrySet()) query(c, "CALL sp_provision_account(?,?,?,?,?,?,?,@fixture)",
                actor, department, entry.getKey(), entry.getKey() + "@example.invalid", entry.getKey(), hash, entry.getValue());
        query(c, "UPDATE USER_ACCOUNT SET IsActive=0 WHERE Username='ci_inactive'");
        query(c, "UPDATE USER_ACCOUNT SET PasswordHash='$argon2id$malformed' WHERE Username='ci_bad_hash'");
        int requester = id(c, "SELECT AccountID FROM USER_ACCOUNT WHERE Username='ci_lecturer'");
        int reviewer = id(c, "SELECT AccountID FROM USER_ACCOUNT WHERE Username='ci_admin'");
        int hall = id(c, "SELECT MIN(HallID) FROM LECTURE_HALL");
        query(c, """
                INSERT INTO BOOKING(RequesterID,HallID,BookingDate,StartTime,EndTime,Purpose,BookingType,ExpectedAttendance,
                BookingStatus,RequestedAt,ReviewerID,Decision,ReviewedAt)
                VALUES(?,?,DATE_SUB(CURRENT_DATE(),INTERVAL 2 DAY),'08:00','09:00','CI ended approved session',
                'Event',10,'Approved',CURRENT_DATE()-INTERVAL 4 DAY,?,'Approved',CURRENT_DATE()-INTERVAL 3 DAY)
                """, requester, hall, reviewer);
    }
    private void checkJar() throws IOException {
        try (var jar = new JarFile(root.resolve("application/target/hallsync.jar").toFile())) {
            check("Packaged JAR launches Swing", "lk.ac.kln.hallsync.HallSyncApp".equals(jar.getManifest().getMainAttributes().getValue("Main-Class"))
                    && jar.getEntry("lk/ac/kln/hallsync/desktop/DesktopApplication.class") != null
                    && jar.stream().noneMatch(e -> e.getName().startsWith("javafx/") || e.getName().equals("db.local.properties")));
        }
    }
    private void checkConnection(Path temp, Path config, Map<String, String> env) throws Exception {
        var good = process("ConnectionCheck", temp, config, env);
        check("JDBC uses the correct grants, TLS and Sri Lanka timezone",
                good.exit() == 0 && good.output().contains(role) && good.output().contains("Session time zone: +05:30")
                        && good.output().contains("TLS: enabled") && good.output().contains("Industrial Management"));
        var invalid = new HashMap<>(env);
        invalid.put("HALLSYNC_DB_PASSWORD", "wrong-test-password");
        var wrong = process("ConnectionCheck", temp, config, invalid);
        check("JDBC rejects incorrect credentials", wrong.exit() != 0 && wrong.output().contains("code=1045"));
        var missing = process("ConnectionCheck", temp, temp.resolve("missing.properties"), env);
        check("JDBC handles a missing settings file", missing.exit() != 0 && missing.output().contains("Configuration error"));
    }
    private void runJava(String name, Path temp, Path config, Map<String, String> env, String... args) throws Exception {
        var result = process(name, temp, config, env, args);
        System.out.print(result.output());
        check(name + " completed", result.exit() == 0);
    }
    private record ProcessResult(int exit, String output) { }
    private ProcessResult process(String name, Path temp, Path config, Map<String, String> env, String... args) throws Exception {
        var target = root.resolve("application/target");
        String java = Path.of(System.getProperty("java.home"), "bin", System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java").toString();
        var command = new ArrayList<>(List.of(java, "-cp", target.resolve("test-classes") + File.pathSeparator + target.resolve("hallsync.jar"),
                "lk.ac.kln.hallsync." + name, config.toString()));
        command.addAll(List.of(args));
        if (Arrays.asList(args).contains("--scale-check")) command.add(1, "-Dsun.java2d.uiScale=2");
        Path log = Files.createTempFile(temp, "java-", ".log");
        var builder = new ProcessBuilder(command).directory(root.toFile()).redirectErrorStream(true).redirectOutput(log.toFile());
        builder.environment().putAll(env);
        var child = builder.start();
        if (!child.waitFor(180, TimeUnit.SECONDS)) {
            child.destroyForcibly();
            throw new AssertionError(name + " timed out");
        }
        String output = Files.readString(log);
        for (String key : List.of("HALLSYNC_DB_PASSWORD", "HALLSYNC_BOOTSTRAP_TEST_PASSWORD", "HALLSYNC_APPLICATION_TEST_PASSWORD"))
            if (output.contains(env.get(key))) throw new AssertionError(name + " output contains a private test credential");
        return new ProcessResult(child.exitValue(), output);
    }
}
