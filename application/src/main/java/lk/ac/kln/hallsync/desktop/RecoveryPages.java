package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;
import java.util.Arrays;

import static lk.ac.kln.hallsync.desktop.Forms.*;

/** The account holder redeems a code. Only a verified database operator can issue one. */
final class RecoveryPages {
    private final DesktopApplication app;
    RecoveryPages(DesktopApplication app) { this.app = app; }

    void reset() {
        var theme = app.theme();
        var form = app.authForm("ACCOUNT RECOVERY", "Reset your password",
                "Ask your HallSync administrator to verify your identity and arrange a recovery code. The same recovery process works for students, lecturers and administrators.");
        var name = text("");
        var code = new JPasswordField(13);
        var password = new JPasswordField(13);
        var repeat = new JPasswordField(13);
        var submit = theme.button("Reset password", true, () -> {
            if (!DesktopApplication.matches(password, repeat)) {
                app.notifyUser("The two passwords do not match.", true);
                return;
            }
            String username = name.getText();
            char[] entered = code.getPassword(), next = password.getPassword();
            code.setText("");
            password.setText("");
            repeat.setText("");
            app.task(() -> {
                try {
                    app.checkAttempts();
                    app.services().passwordRecovery.reset(username, entered, next);
                    app.resetAttempts();
                    return null;
                } catch (Exception e) {
                    app.failedAttempt();
                    throw e;
                } finally {
                    Arrays.fill(entered, '\0');
                    Arrays.fill(next, '\0');
                }
            }, ignored -> {
                app.auth("Sign in");
                app.notifyUser("Password updated. Sign in with your new password.", false);
            });
        });
        append(form, field("HallSync username", name), password("Recovery code", code), password("New password", password),
                field("Repeat new password", repeat), theme.paragraph("Use 8–128 characters for the new password."),
                row(submit, theme.button("Back to sign in", false, () -> app.auth("Sign in"))),
                app.disclosure("Local database operator", theme.button("Issue a recovery code", false, () -> app.auth("Issue code"))));
        app.show(app.authLayout(form));
        app.stage().getRootPane().setDefaultButton(submit);
    }

    void issue() {
        var theme = app.theme();
        var form = app.authForm("LOCAL RECOVERY SETUP", "Issue a recovery code",
                "Use the MySQL administrator credentials for this HallSync database. The code expires in 15 minutes. Share it privately with the verified account holder.");
        var target = text("");
        var operator = text("root");
        var secret = new JPasswordField(13);
        var verified = theme.checkBox("I verified the identity of this account holder.");
        verified.setOpaque(false);
        var issue = theme.button("Generate code", true, () -> {
            if (!verified.isSelected()) {
                app.notifyUser("Confirm the account holder’s identity before issuing a code.", true);
                return;
            }
            String username = target.getText(), operatorName = operator.getText();
            char[] password = secret.getPassword();
            secret.setText("");
            app.task(() -> {
                try {
                    app.checkAttempts();
                    String code = app.services().passwordRecovery.issue(app.databaseConfiguration(), operatorName, password, username);
                    app.resetAttempts();
                    return code;
                } catch (Exception e) {
                    app.failedAttempt();
                    throw e;
                } finally { Arrays.fill(password, '\0'); }
            }, this::showCode);
        });
        append(form, field("HallSync username", target), field("MySQL admin username", operator),
                password("MySQL admin password", secret), verified,
                row(issue, theme.button("Back to recovery", false, () -> app.auth("Recovery"))));
        app.show(app.authLayout(form));
        app.stage().getRootPane().setDefaultButton(issue);
    }

    private void showCode(String code) {
        var theme = app.theme();
        var dialog = app.dialog("Recovery code issued");
        var value = text(code);
        value.setEditable(false);
        value.setFont(new Font(Font.MONOSPACED, Font.BOLD, 15));
        var done = theme.button("Done", true, dialog::dispose);
        var panel = column(17, theme.title("Recovery code issued"),
                theme.paragraph("Share this code privately with the verified account holder. It works once and expires in 15 minutes."),
                field("One-time code", value), done);
        pad(panel, 24);
        dialog.add(panel);
        dialog.getRootPane().setDefaultButton(done);
        SwingUtilities.invokeLater(() -> { value.requestFocusInWindow(); value.selectAll(); });
        app.present(dialog);
        value.setText("");
        app.auth("Recovery");
    }
}
