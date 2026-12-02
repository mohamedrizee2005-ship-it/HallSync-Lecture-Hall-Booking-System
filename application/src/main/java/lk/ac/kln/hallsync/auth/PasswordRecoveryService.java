package lk.ac.kln.hallsync.auth;

import lk.ac.kln.hallsync.DatabaseConfig;
import lk.ac.kln.hallsync.DatabaseConnectionFactory;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.Base64;

/** Issues codes using private operator privileges. Redeems them using the restricted application login. */
public final class PasswordRecoveryService {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String INVALID_CODE = "The username or recovery code is invalid, expired, or already used.";
    private final DatabaseConnectionFactory connections;
    private final PasswordHasher passwords;

    public PasswordRecoveryService(DatabaseConnectionFactory connections, PasswordHasher passwords) {
        this.connections = connections;
        this.passwords = passwords;
    }

    /** Call only after the operator verifies the account holder's identity. */
    public String issue(DatabaseConfig application, String operatorName, char[] operatorPassword, String username) throws SQLException {
        String target = cleanUsername(username);
        var operator = DatabaseConfig.fromValues(application.getUrl(), operatorName, operatorPassword);
        byte[] random = new byte[24];
        RANDOM.nextBytes(random);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(random);
        Arrays.fill(random, (byte) 0);
        try (var c = new DatabaseConnectionFactory(operator).open()) {
            c.setAutoCommit(false);
            try {
                int accountId;
                try (var find = c.prepareStatement("SELECT AccountID FROM USER_ACCOUNT WHERE Username=? AND IsActive=TRUE FOR UPDATE")) {
                    find.setString(1, target);
                    try (var row = find.executeQuery()) {
                        if (!row.next()) throw new IllegalArgumentException("Enter an active HallSync username. Pending registrations need approval first.");
                        accountId = row.getInt(1);
                    }
                }
                try (var remove = c.prepareStatement("DELETE FROM ACCOUNT_RECOVERY WHERE AccountID=?")) {
                    remove.setInt(1, accountId);
                    remove.executeUpdate();
                }
                try (var insert = c.prepareStatement("""
                        INSERT INTO ACCOUNT_RECOVERY (AccountID,CodeDigest,ExpiresAt,IssuedPassword,IssuedRole)
                        SELECT AccountID,?,TIMESTAMPADD(MINUTE,15,UTC_TIMESTAMP(6)),UNHEX(SHA2(PasswordHash,256)),Role
                        FROM USER_ACCOUNT WHERE AccountID=?
                        """)) {
                    // A leaked stored digest cannot be replayed as the JDBC proof.
                    insert.setBytes(1, sha256(digest(code)));
                    insert.setInt(2, accountId);
                    insert.executeUpdate();
                }
                c.commit();
                return code;
            } catch (SQLException | RuntimeException e) {
                try { c.rollback(); } catch (SQLException rollback) { e.addSuppressed(rollback); }
                throw e;
            }
        }
    }

    public void reset(String username, char[] recoveryCode, char[] newPassword) throws SQLException {
        String target = username == null ? "" : username.strip();
        if (target.isEmpty() || target.codePointCount(0, target.length()) > 50) throw new IllegalArgumentException(INVALID_CODE);
        AdminPasswordTool.validateNewPassword(newPassword);
        byte[] proof = codeDigest(recoveryCode);
        try (var c = connections.open();
             var call = c.prepareCall("{CALL sp_redeem_recovery(?,?,?)}")) {
            call.setString(1, target);
            call.setBytes(2, proof);
            call.setString(3, passwords.hash(newPassword));
            call.execute();
        } finally {
            Arrays.fill(proof, (byte) 0);
        }
    }

    private static String cleanUsername(String username) {
        String target = username == null ? "" : username.strip();
        if (target.isEmpty() || target.codePointCount(0, target.length()) > 50)
            throw new IllegalArgumentException("Enter the HallSync username.");
        return target;
    }

    private static byte[] codeDigest(char[] value) {
        if (value == null || value.length != 32) throw new IllegalArgumentException(INVALID_CODE);
        byte[] ascii = new byte[32];
        try {
            for (int i = 0; i < value.length; i++) {
                char ch = value[i];
                if (!(ch >= 'A' && ch <= 'Z' || ch >= 'a' && ch <= 'z'
                        || ch >= '0' && ch <= '9' || ch == '-' || ch == '_')) throw new IllegalArgumentException(INVALID_CODE);
                ascii[i] = (byte) ch;
            }
            return sha256(ascii);
        } finally {
            Arrays.fill(ascii, (byte) 0);
        }
    }

    static byte[] digest(String value) { return sha256(value.getBytes(StandardCharsets.UTF_8)); }

    private static byte[] sha256(byte[] value) {
        try { return MessageDigest.getInstance("SHA-256").digest(value); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }
}
