package lk.ac.kln.hallsync.auth;

/** A signed-in application identity. It contains no password or password hash. */
public final class AuthenticatedUser {
    private final int accountId;
    private final String username;
    private final String role;
    private final byte[] credentialVersion;

    // Only code in this authentication package constructs a session identity.
    AuthenticatedUser(int accountId, String username, String role, String passwordHash) {
        this.accountId = accountId;
        this.username = username;
        this.role = role;
        credentialVersion = PasswordRecoveryService.digest(passwordHash);
    }

    boolean usesCredentials(String passwordHash) {
        return java.security.MessageDigest.isEqual(credentialVersion, PasswordRecoveryService.digest(passwordHash));
    }

    public int getAccountId() { return accountId; }
    public String getUsername() { return username; }
    public String getRole() { return role; }
    public boolean isAdministrator() { return "AdminStaff".equals(role); }
}
