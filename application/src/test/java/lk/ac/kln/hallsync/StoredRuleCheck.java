package lk.ac.kln.hallsync;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

import static lk.ac.kln.hallsync.DatabaseIntegration.*;

/** Exercises SQL boundaries directly, even when the Java service already rejects the input. */
final class StoredRuleCheck {
    @FunctionalInterface interface Connect { Connection open() throws SQLException; }
    @FunctionalInterface interface Action { void run(Connection c) throws SQLException; }

    private final DatabaseIntegration test;
    private final Connection c;
    private final Connect connection;
    private final int admin, reviewer, lecturer, student, hall, projector, course, group;
    private final LocalDate day = LocalDate.now(ZoneId.of("Asia/Colombo")).plusDays(30);

    StoredRuleCheck(DatabaseIntegration test, Connection c, Connect connection) throws SQLException {
        this.test = test; this.c = c; this.connection = connection;
        admin = account("demo_admin_a"); reviewer = account("demo_admin_b");
        lecturer = account("demo_lecturer"); student = account("demo_student");
        hall = id(c, "SELECT h.HallID FROM LECTURE_HALL h JOIN BUILDING b ON b.BuildingID=h.BuildingID WHERE b.BuildingCode='HS-DEMO'");
        projector = id(c, "SELECT FacilityID FROM FACILITY WHERE FacilityName='Projector'");
        course = id(c, "SELECT CourseID FROM COURSE_UNIT WHERE CourseCode='HS-DEMO-101'");
        group = id(c, "SELECT GroupID FROM STUDENT_GROUP WHERE GroupName='HallSync Demo Group A'");
    }
    private int account(String username) throws SQLException { return id(c, "SELECT AccountID FROM USER_ACCOUNT WHERE Username=?", username); }
    private int book(int actor, int room, Integer courseId, LocalDate date, String start, String end, String purpose,
                     String type, Number attendance, String groups) throws SQLException {
        query(c, "CALL sp_create_booking(?,?,?,?,?,?,?,?,?,?,@created)", actor, room, courseId, date, start, end, purpose, type, attendance, groups);
        return id(c, "SELECT @created");
    }
    private int event(int actor, int room, LocalDate date, String start, String end) throws SQLException {
        return book(actor, room, null, date, start, end, "SQL verification event", "Event", 30, "[]");
    }
    private void review(Connection x, int actor, int booking, String decision) throws SQLException {
        query(x, "CALL sp_review_booking(?,?,?,NULL)", actor, booking, decision);
    }
    private int block(Connection x, int actor, LocalDateTime from, LocalDateTime to) throws SQLException {
        query(x, "CALL sp_create_hall_block(?,?,?,?,'Maintenance',@block)", actor, hall, from, to);
        return id(x, "SELECT @block");
    }
    private void edit(int actor, int booking, LocalDate date, String start, String end, String type, Integer courseId, String groups) throws SQLException {
        query(c, "CALL sp_update_pending_booking(?,?,?,?,?,?,?,'Edited',?,20,?)", actor, booking, hall, courseId, date, start, end, type, groups);
    }
    private String status(int booking) throws SQLException { return scalar(c, "SELECT BookingStatus FROM BOOKING WHERE BookingID=?", booking); }
    private void refuse(String name, DatabaseIntegration.SqlWork work) throws SQLException { test.rejected(name, 1644, work); }
    private String groupJson() { return "[" + group + "]"; }

    void run() throws Exception {
        test.rejected("Zero hall capacity", 3819, () -> query(c, "UPDATE LECTURE_HALL SET Capacity=0 WHERE HallID=?", hall));
        test.rejected("Duplicate hall equipment", 1062, () -> query(c, "INSERT INTO HALL_FACILITY VALUES(?,?,1,1)", hall, projector));
        test.rejected("Working quantity above total", 3819, () -> query(c, "UPDATE HALL_FACILITY SET WorkingQuantity=3 WHERE HallID=?", hall));
        test.rejected("Zero equipment quantity", 3819, () -> query(c, "UPDATE HALL_FACILITY SET Quantity=0 WHERE HallID=?", hall));
        int before = id(c, "SELECT COUNT(*) FROM BOOKING");
        refuse("SQL rejects student bookings", () -> event(student, hall, day, "09:00", "10:00"));
        for (Number attendance : List.of(0, 1.5, 101))
            refuse("SQL rejects invalid attendance " + attendance, () -> book(lecturer, hall, null, day, "09:00", "10:00", "Event", "Event", attendance, "[]"));
        refuse("SQL rejects blank purpose", () -> book(lecturer, hall, null, day, "09:00", "10:00", "  ", "Event", 30, "[]"));
        refuse("SQL rejects equal times", () -> event(lecturer, hall, day, "09:00", "09:00"));
        refuse("SQL rejects overnight intervals", () -> event(lecturer, hall, day, "23:00", "01:00"));
        refuse("SQL rejects past starts", () -> event(lecturer, hall, day.minusDays(40), "09:00", "10:00"));
        refuse("SQL requires lecture course", () -> teaching(null, groupJson()));
        refuse("SQL requires tutorial group", () -> book(lecturer, hall, course, day, "09:00", "10:00", "Tutorial", "Tutorial", 30, "[]"));
        refuse("SQL rejects unknown course", () -> teaching(Integer.MAX_VALUE, groupJson()));
        refuse("SQL rejects unknown groups", () -> teaching(course, "[2147483647]"));
        refuse("SQL rejects duplicate group IDs", () -> teaching(course, "[" + group + "," + group + "]"));
        refuse("SQL rejects string group IDs", () -> teaching(course, "[\"" + group + "\"]"));
        test.check("Invalid requests leave no booking rows", id(c, "SELECT COUNT(*) FROM BOOKING") == before);

        int first = teaching(course, groupJson()), overlap = event(lecturer, hall, day, "09:30", "10:30");
        test.check("Overlapping Pending requests can coexist", status(first).equals("Pending") && status(overlap).equals("Pending"));
        test.check("Booking group is written atomically", id(c, "SELECT COUNT(*) FROM BOOKING_GROUP WHERE BookingID=?", first) == 1);
        refuse("Student cannot approve through SQL", () -> review(c, student, first, "Approved"));
        review(c, admin, first, "Approved");
        test.check("Approval reviewer and decision are audited", query(c, "SELECT BookingStatus,ReviewerID,Decision FROM BOOKING WHERE BookingID=?", first)
                .getFirst().equals(List.of("Approved", Integer.toString(admin), "Approved")));
        refuse("SQL rejects the second overlapping approval", () -> review(c, reviewer, overlap, "Approved"));
        test.check("Failed review rolls back", status(overlap).equals("Pending") && scalar(c, "SELECT ReviewerID FROM BOOKING WHERE BookingID=?", overlap) == null);
        refuse("Approved bookings cannot be edited", () -> edit(lecturer, first, day, "11:00", "12:00", "Event", null, "[]"));
        int adjacent = event(lecturer, hall, day, "10:00", "11:00");
        review(c, reviewer, adjacent, "Approved");
        test.check("Adjacent approved intervals are allowed", status(adjacent).equals("Approved"));
        refuse("Block cannot override an approved reservation", () -> block(c, admin, day.atTime(9,45), day.atTime(10,15)));
        refuse("Capacity cannot shrink below approved attendance", () -> query(c, "CALL sp_update_hall(?,?,20,'Active')", admin, hall));
        refuse("Approved reservations protect hall status", () -> query(c, "CALL sp_update_hall(?,?,100,'Inactive')", admin, hall));
        refuse("Other requester cannot cancel", () -> query(c, "CALL sp_cancel_booking(?,?)", student, first));
        query(c, "CALL sp_cancel_booking(?,?)", lecturer, first);
        test.check("Cancellation preserves reviewer, approval and group history",
                query(c, "SELECT BookingStatus,Decision,ReviewerID FROM BOOKING WHERE BookingID=?", first).getFirst()
                        .equals(List.of("Cancelled", "Approved", Integer.toString(admin)))
                        && id(c, "SELECT COUNT(*) FROM BOOKING_GROUP WHERE BookingID=?", first) == 1);
        refuse("Cancelled is terminal", () -> review(c, admin, first, "Approved"));
        test.rejected("Booking history protects group parent", 1451, () -> query(c, "DELETE FROM STUDENT_GROUP WHERE GroupID=?", group));
        test.rejected("Booking history protects requester parent", 1451, () -> query(c, "DELETE FROM USER_ACCOUNT WHERE AccountID=?", lecturer));

        int own = event(admin, hall, day.plusDays(1), "09:00", "10:00");
        refuse("Administrator cannot self-approve", () -> review(c, admin, own, "Approved"));
        review(c, reviewer, own, "Approved");
        test.check("Another administrator can review the staff request", id(c, "SELECT ReviewerID FROM BOOKING WHERE BookingID=?", own) == reviewer);
        refuse("Cannot complete before the session ends", () -> query(c, "CALL sp_complete_booking(?,?)", admin, own));
        LocalDate closure = day.plusDays(2);
        int pending = event(lecturer, hall, closure, "09:00", "10:00");
        int blockId = block(c, admin, closure.minusDays(1).atTime(22,0), closure.atTime(10,0));
        refuse("Approval rechecks a multi-day closure", () -> review(c, admin, pending, "Approved"));
        query(c, "CALL sp_cancel_hall_block(?,?)", admin, blockId);
        review(c, admin, pending, "Approved");
        test.check("Cancelled closure releases availability", status(pending).equals("Approved"));
        refuse("Closure cancellation is terminal", () -> query(c, "CALL sp_cancel_hall_block(?,?)", admin, blockId));
        refuse("Lecturer cannot create a block", () -> block(c, lecturer, closure.atTime(12,0), closure.atTime(13,0)));

        LocalDate editDay = day.plusDays(3);
        int draft = event(lecturer, hall, editDay, "09:00", "10:00");
        refuse("Only the owner edits Pending", () -> edit(admin, draft, editDay, "11:00", "12:00", "Event", null, "[]"));
        edit(lecturer, draft, editDay, "10:00", "11:00", "Tutorial", course, groupJson());
        test.check("Pending edit updates groups", id(c, "SELECT COUNT(*) FROM BOOKING_GROUP WHERE BookingID=?", draft) == 1);
        refuse("Invalid edit rolls back", () -> edit(lecturer, draft, editDay, "11:00", "12:00", "Tutorial", course, "[]"));
        test.check("Failed edit preserves the original time", scalar(c, "SELECT StartTime FROM BOOKING WHERE BookingID=?", draft).equals("10:00:00"));
        review(c, admin, draft, "Rejected");
        refuse("Rejected is terminal", () -> review(c, admin, draft, "Approved"));
        refuse("Rejected cannot be cancelled", () -> query(c, "CALL sp_cancel_booking(?,?)", lecturer, draft));
        query(c, "CALL sp_cancel_booking(?,?)", lecturer, overlap);
        test.check("Pending cancellation needs no reviewer", scalar(c, "SELECT ReviewerID FROM BOOKING WHERE BookingID=?", overlap) == null);
        query(c, """
                INSERT INTO BOOKING(RequesterID,HallID,BookingDate,StartTime,EndTime,Purpose,BookingType,ExpectedAttendance,
                  BookingStatus,RequestedAt,ReviewerID,Decision,ReviewedAt)
                VALUES(?,?,CURRENT_DATE()-INTERVAL 1 DAY,'09:00','10:00','Stored historical fixture','Event',10,
                  'Approved',CURRENT_DATE()-INTERVAL 3 DAY,?,'Approved',CURRENT_DATE()-INTERVAL 2 DAY)
                """, lecturer, hall, admin);
        int historical = id(c, "SELECT LAST_INSERT_ID()");
        query(c, "CALL sp_complete_booking(?,?)", admin, historical);
        test.check("Ended approval can complete", status(historical).equals("Completed"));
        refuse("Completed is terminal", () -> review(c, admin, historical, "Approved"));
        accounts(editDay);
        query(c, "CALL sp_set_hall_facility(?,?,?,2,0)", admin, hall, projector);
        test.check("Working quantity zero is allowed", id(c, "SELECT WorkingQuantity FROM HALL_FACILITY WHERE HallID=? AND FacilityID=?", hall, projector) == 0);
        refuse("Invalid inventory update", () -> query(c, "CALL sp_set_hall_facility(?,?,?,2,3)", admin, hall, projector));
        refuse("Student cannot manage inventory", () -> query(c, "CALL sp_set_hall_facility(?,?,?,2,1)", student, hall, projector));
        refuse("Lecturer cannot add a hall", () -> query(c, "CALL sp_add_hall(?,1,'SQL-NEW','1',50,@room)", lecturer));
        query(c, "CALL sp_add_hall(?,1,'SQL-NEW','1',50,@room)", admin);
        int another = id(c, "SELECT @room");
        query(c, "CALL sp_update_hall(?,?,40,'Inactive')", admin, another);
        refuse("Inactive hall rejects bookings", () -> event(lecturer, another, editDay, "09:00", "10:00"));
        query(c, "CALL sp_update_hall(?,?,40,'Active')", admin, another);
        test.check("An unreserved room can change status and capacity", id(c, "SELECT Capacity FROM LECTURE_HALL WHERE HallID=?", another) == 40);
        test.check("Details view returns one row per booking", id(c, "SELECT COUNT(*) FROM v_booking_details") == id(c, "SELECT COUNT(*) FROM BOOKING"));
        test.check("Status report totals match the ledger", id(c, "SELECT SUM(BookingCount) FROM v_booking_status_totals") == id(c, "SELECT COUNT(*) FROM BOOKING"));
        races(another);
        test.check("No approved overlaps remain", id(c, """
                SELECT COUNT(*) FROM BOOKING x JOIN BOOKING y ON x.HallID=y.HallID AND x.BookingDate=y.BookingDate
                AND x.BookingID<y.BookingID AND x.StartTime<y.EndTime AND x.EndTime>y.StartTime
                WHERE x.BookingStatus='Approved' AND y.BookingStatus='Approved'
                """) == 0);
        // Leave the latest Java workflow fixtures to their own isolated identities and slots.
    }

    private int teaching(Integer unit, String groups) throws SQLException {
        return book(lecturer, hall, unit, day, "09:00", "10:00", "Lecture", "Lecture", 30, groups);
    }

    private void accounts(LocalDate date) throws Exception {
        String hash = scalar(c, "SELECT PasswordHash FROM USER_ACCOUNT WHERE AccountID=?", lecturer);
        refuse("Student cannot provision lecturer", () -> query(c, "CALL sp_provision_account(?,1,'New','sql@example.invalid','sql_user',?,'Lecturer',@person)", student, hash));
        refuse("SQL rejects plaintext password storage", () -> query(c, "CALL sp_register_student(1,'New','sql@example.invalid','sql_user','plaintext',@person)"));
        query(c, "CALL sp_register_student(1,'New','sql-student@example.invalid','sql_student',?,@person)", hash);
        int studentId = id(c, "SELECT @person");
        int studentApplication = id(c, "SELECT ApplicationID FROM ACCOUNT_APPLICATION WHERE AccountID=?", studentId);
        test.check("Student registration fixes the role and starts inactive", query(c, "SELECT Role,IsActive FROM USER_ACCOUNT WHERE AccountID=?", studentId)
                .getFirst().equals(List.of("Student", "0")));
        decide(c, admin, studentApplication, "Approved", true);
        test.check("Student approval activates only Student access", query(c, "SELECT Role,IsActive FROM USER_ACCOUNT WHERE AccountID=?", studentId)
                .getFirst().equals(List.of("Student", "1")));
        query(c, "CALL sp_provision_account(?,1,'New Lecturer','sql-provision@example.invalid','sql_provision',?,'Lecturer',@person)", admin, hash);
        int provisioned = id(c, "SELECT @person");
        test.check("Administrator provisions a lecturer", scalar(c, "SELECT Role FROM USER_ACCOUNT WHERE AccountID=?", provisioned).equals("Lecturer"));
        query(c, "UPDATE USER_ACCOUNT SET IsActive=FALSE WHERE AccountID=?", provisioned);
        refuse("Inactive lecturer cannot request", () -> event(provisioned, hall, date, "14:00", "15:00"));
        int application = applicant(1, 1, "SQL-001", "sql_applicant1", "sql-applicant1@example.invalid", hash);
        int account = id(c, "SELECT AccountID FROM ACCOUNT_APPLICATION WHERE ApplicationID=?", application);
        test.check("Lecturer self-registration is inactive", query(c, "SELECT Role,IsActive FROM USER_ACCOUNT WHERE AccountID=?", account)
                .getFirst().equals(List.of("Lecturer", "0")));
        refuse("Pending applicant cannot book", () -> event(account, hall, day.plusDays(200), "09:00", "10:00"));
        refuse("Student cannot inspect applications", () -> query(c, "CALL sp_list_lecturer_applications(?,NULL)", student));
        refuse("Lecturer cannot review accounts", () -> decide(c, lecturer, application, "Approved", true));
        refuse("Student cannot review accounts", () -> decide(c, student, application, "Approved", true));
        refuse("Approval requires independent identity verification", () -> decide(c, admin, application, "Approved", false));
        refuse("Rejection requires a reason", () -> query(c, "CALL sp_review_lecturer_application(?,?,'Rejected','  ',false)", admin, application));
        test.check("Failed review retains the inactive pending account", accountState(application).equals(List.of("Pending", "0")));
        test.check("Application list excludes password hashes", !query(c, "CALL sp_list_lecturer_applications(?,'Pending')", admin).toString().contains("$argon2id$"));
        decide(c, admin, application, "Approved", true);
        test.check("Lecturer approval atomically activates access", accountState(application).equals(List.of("Approved", "1"))
                && id(c, "SELECT ReviewedByID FROM ACCOUNT_APPLICATION WHERE ApplicationID=?", application) == admin);
        test.check("Approved lecturer requests still start Pending", status(event(account, hall, day.plusDays(201), "09:00", "10:00")).equals("Pending"));
        refuse("Reviewed applications are terminal", () -> decide(c, admin, application, "Approved", true));
        int rejected = applicant(2, 1, "SQL-002", "sql_applicant2", "sql-applicant2@example.invalid", hash);
        decide(c, admin, rejected, "Rejected", false);
        test.check("Rejected account retains reason and stays inactive", accountState(rejected).equals(List.of("Rejected", "0"))
                && scalar(c, "SELECT ReviewNote FROM ACCOUNT_APPLICATION WHERE ApplicationID=?", rejected).equals("Independent university identity review"));
        refuse("Rejection cannot be changed to approval", () -> decide(c, admin, rejected, "Approved", true));
        int before = id(c, "SELECT COUNT(*) FROM USER_ACCOUNT");
        test.rejected("Duplicate signup username", 1062, () -> applicant(3, 1, "SQL-003", "sql_applicant1", "sql-applicant3@example.invalid", hash));
        test.rejected("Duplicate signup email", 1062, () -> applicant(3, 1, "SQL-003", "sql_applicant3", "sql-applicant1@example.invalid", hash));
        refuse("Lecturer signup requires a department", () -> applicant(3, null, "SQL-003", "sql_applicant3", "sql-applicant3@example.invalid", hash));
        refuse("Lecturer signup rejects blank staff ID", () -> applicant(3, 1, " ", "sql_applicant3", "sql-applicant3@example.invalid", hash));
        refuse("Lecturer signup rejects control characters", () -> applicant(3, 1, "ID\nBAD", "sql_applicant3", "sql-applicant3@example.invalid", hash));
        test.check("Failed signup does not leave an orphan account", id(c, "SELECT COUNT(*) FROM USER_ACCOUNT") == before);
        for (int i = 20; i < 23; i++) {
            int target = applicant(i, 1, "SQL-" + i, "sql_applicant" + i, "sql-applicant" + i + "@example.invalid", hash);
            race("Concurrent lecturer review " + i, x -> decide(x, admin, target, "Approved", true), x -> decide(x, reviewer, target, "Rejected", true));
            var state = accountState(target);
            test.check("Racing lecturer decision and activation agree " + i,
                    state.equals(List.of("Approved", "1")) || state.equals(List.of("Rejected", "0")));
        }
    }
    private int applicant(int number, Integer department, String staff, String username, String email, String hash) throws SQLException {
        query(c, "CALL sp_register_lecturer_application(?,?,?,?,?,?,@application)", department, "SQL Applicant " + number, email, username, hash, staff);
        return id(c, "SELECT @application");
    }
    private List<String> accountState(int application) throws SQLException {
        return query(c, "SELECT ApplicationStatus,IsActive FROM ACCOUNT_APPLICATION JOIN USER_ACCOUNT USING(AccountID) WHERE ApplicationID=?", application).getFirst();
    }
    private void decide(Connection x, int actor, int id, String decision, boolean verified) throws SQLException {
        query(x, "CALL sp_review_lecturer_application(?,?,?,'Independent university identity review',?)", actor, id, decision, verified);
    }
    private void races(int otherHall) throws Exception {
        for (int i = 0; i < 5; i++) {
            LocalDate date = day.plusDays(100 + i);
            int a = event(lecturer, hall, date, "09:00", "10:00"), b = event(lecturer, hall, date, "09:15", "10:15");
            race("Concurrent approvals " + (i + 1), x -> review(x, admin, a, "Approved"), x -> review(x, reviewer, b, "Approved"));
            test.check("Race retains exactly one approved booking " + (i + 1), id(c, "SELECT COUNT(*) FROM BOOKING WHERE BookingID IN (?,?) AND BookingStatus='Approved'", a,b) == 1);
        }
        for (int i = 0; i < 3; i++) {
            LocalDate date = day.plusDays(120 + i);
            int pending = event(lecturer, hall, date, "09:00", "10:00");
            race("Concurrent approval against closure " + (i + 1), x -> review(x, admin, pending, "Approved"),
                    x -> block(x, reviewer, date.atTime(9,0), date.atTime(10,0)));
        }
        int pending = event(lecturer, otherHall, day.plusDays(140), "09:00", "10:00");
        try (var held = connection.open(); var executor = Executors.newSingleThreadExecutor()) {
            held.setAutoCommit(false);
            query(held, "SELECT HallID FROM LECTURE_HALL WHERE HallID=? FOR UPDATE", otherHall);
            var started = new CountDownLatch(1);
            var approval = executor.submit(() -> {
                try (var contender = connection.open()) {
                    started.countDown();
                    review(contender, admin, pending, "Approved");
                }
                return null;
            });
            try {
                if (!started.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Approval did not start");
                try { approval.get(300, TimeUnit.MILLISECONDS); throw new AssertionError("Approval ignored the hall lock"); }
                catch (TimeoutException expected) { test.check("Approval waits for the common hall lock", true); }
            } finally { held.rollback(); }
            approval.get(15, TimeUnit.SECONDS);
        }
    }
    private void race(String label, Action first, Action second) throws Exception {
        var gate = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> attempt(first, gate));
            var b = executor.submit(() -> attempt(second, gate));
            var codes = new TreeSet<>(List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS)));
            test.check(label + " has one winner", codes.equals(Set.of(0, 1644)));
        }
    }
    private int attempt(Action action, CyclicBarrier gate) throws Exception {
        try (var connection = this.connection.open()) {
            query(connection, "SET time_zone='+05:30'");
            gate.await(10, TimeUnit.SECONDS);
            action.run(connection);
            return 0;
        } catch (SQLException e) { return e.getErrorCode(); }
    }
}
