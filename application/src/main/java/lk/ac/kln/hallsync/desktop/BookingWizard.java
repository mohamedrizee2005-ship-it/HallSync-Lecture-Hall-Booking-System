package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;

import lk.ac.kln.hallsync.model.*;
import lk.ac.kln.hallsync.service.BookingService;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static lk.ac.kln.hallsync.desktop.Forms.*;

final class BookingWizard {
    private final Workspace workspace;
    private final Booking previous;
    private final JComboBox<LookupOption> hall, course;
    private final JScrollPane groups;
    private final Map<LookupOption, JCheckBox> groupChecks = new LinkedHashMap<>();
    private final JButton back, next;
    private static final List<String> STEPS = List.of("Space & time", "Session details", "Review");
    private final DateField date;
    private final JTextField start, end, attendance;
    private final JTextArea purpose;
    private final JComboBox<BookingType> type;
    private final JPanel pane = column(10);
    private final JPanel content = column(10);
    private final Transition page;
    private final JTextArea error;
    private int step;

    BookingWizard(Workspace workspace, Integer hallId, Booking previous, List<Integer> oldGroups,
                  LocalDate defaultDate, String defaultStart, String defaultEnd, String defaultAttendance) {
        this.workspace = workspace;
        this.previous = previous;
        page = new Transition(content, Theme.color(workspace.t().paper));
        var catalog = workspace.catalog();
        hall = lookup(catalog.halls().stream().filter(h -> h.status().equals("Active")
                && !h.buildingCode().equals("HS-DEMO") || previous != null && h.id() == previous.hallId())
                .map(LectureHall::option).toList(), hallId, false);
        course = lookup(catalog.courses().stream().map(CourseUnit::option).toList(), previous == null ? null : previous.courseId(), true);
        var groupOptions = column(8);
        pad(groupOptions, 8);
        for (var group : catalog.groups()) {
            var option = group.option();
            var check = workspace.t().checkBox(option.label());
            check.setSelected(oldGroups.contains(option.id()));
            append(groupOptions, check);
            groupChecks.put(option, check);
        }
        if (groupChecks.isEmpty()) append(groupOptions,
                workspace.t().paragraph("An administrator can add student groups in Campus manager."));
        groups = workspace.app.scroll(groupOptions);
        groups.getAccessibleContext().setAccessibleName("Student groups");
        groups.setPreferredSize(new Dimension(260, 95));
        back = workspace.button("Back", false, () -> { step--; draw(); });
        next = workspace.button("Continue", true, this::next);
        date = new DateField(previous == null ? defaultDate : previous.date());
        start = text(previous == null ? defaultStart : previous.start().toString());
        end = text(previous == null ? defaultEnd : previous.end().toString());
        attendance = text(previous == null ? defaultAttendance : Integer.toString(previous.attendance()));
        purpose = area(previous == null ? "" : previous.purpose());
        type = choice(List.of(BookingType.values()), previous == null ? BookingType.Lecture : previous.type());
        error = workspace.t().paragraph("");
        error.setForeground(Theme.color(workspace.t().rose));
        error.setVisible(false);
    }

    void show() {
        append(pane, page, error);
        draw();
        workspace.app.edit(previous == null ? "New booking" : "Edit pending request",
                pane, previous == null ? "Send request" : "Save changes", () -> {
                    if (step != 2) throw new IllegalArgumentException("Continue to the review step before submitting.");
                    BookingDraft draft = draft();
                    return () -> {
                        var booking = workspace.app.services().bookings;
                        if (previous == null) booking.create(workspace.app.user(), draft);
                        else booking.update(workspace.app.user(), previous.id(), draft);
                    };
                }, () -> workspace.saved(previous == null ? "Request submitted. It is now Pending." : "Request updated."), () -> step == 2, back, next);
    }

    private void draw() {
        error.setText("");
        error.setVisible(false);
        next.setVisible(step != 2);
        back.setVisible(step > 0);
        var track = new JPanel(new GridLayout(1, 3, 6, 0));
        track.setOpaque(false);
        track.setPreferredSize(new Dimension(180, 32));
        for (int i = 0; i < STEPS.size(); i++) {
            var marker = workspace.t().badge((i + 1) + ". " + STEPS.get(i));
            marker.setForeground(Theme.color(i == step ? workspace.t().accent : workspace.t().muted));
            marker.getAccessibleContext().setAccessibleDescription(i == step ? "Current step" : i < step ? "Completed step" : "Upcoming step");
            track.add(marker);
        }
        replace(content, track, workspace.t().eyebrow("Step " + (step + 1) + " of 3"),
                workspace.t().label(STEPS.get(step), 20, workspace.t().ink, true));
        if (step == 0) {
            append(content, field("Lecture hall", hall), field("Date", date),
                    wrap(8, 8, field("Start (HH:mm)", start), field("End (HH:mm)", end)),
                    field("Expected attendance", attendance));
        } else if (step == 1) {
            var groupLabel = workspace.t().paragraph("Student groups · tick each group attending");
            append(content, field("Session type", type), field("Purpose", purpose), field("Course unit", course), groupLabel, groups,
                    workspace.t().paragraph("Lecture and Tutorial requests require a course and at least one student group."));
        } else {
            BookingDraft draft = draft();
            var groupNames = selectedGroups().stream().map(LookupOption::label).toList();
            var summary = workspace.t().card(workspace.t().label(selected(hall).label(), 17, workspace.t().ink, true),
                    workspace.t().paragraph(draft.date() + "  ·  " + draft.start() + "–" + draft.end() + "  ·  Asia/Colombo"),
                    workspace.t().paragraph(draft.type() + "  ·  " + draft.attendance() + " attendees"),
                    workspace.t().paragraph(draft.purpose()),
                    workspace.t().paragraph("Course: " + (optional(course) == null ? "—" : selected(course).label())
                            + "  ·  Groups: " + (groupNames.isEmpty() ? "—" : String.join(", ", groupNames))));
            pad(summary, 15);
            append(content, summary, workspace.t().paragraph("A Pending request does not reserve the hall until it is approved."));
        }
        page.play();
    }

    private List<LookupOption> selectedGroups() {
        return groupChecks.entrySet().stream().filter(entry -> entry.getValue().isSelected()).map(Map.Entry::getKey).toList();
    }

    private void next() {
        try {
            if (step == 0) {
                required(hall, "a lecture hall");
                if (integer(attendance, "Attendance") < 1) throw new IllegalArgumentException("Attendance must be at least one.");
                BookingService.validateInterval(date(date), time(start), time(end), Clock.system(BookingService.ZONE));
            } else draft();
            step++;
            draw();
        } catch (IllegalArgumentException ex) { error.setText(ex.getMessage()); error.setVisible(true); pane.revalidate(); }
    }

    private BookingDraft draft() {
        LocalTime starts = time(start), ends = time(end);
        String text = purpose.getText().strip();
        if (text.isEmpty() || text.length() > 255) throw new IllegalArgumentException("Enter a purpose of 1–255 characters.");
        List<Integer> groupIds = selectedGroups().stream().map(LookupOption::id).toList();
        if (selected(type).requiresAcademics() && (optional(course) == null || groupIds.isEmpty())) {
            throw new IllegalArgumentException("Select a course and at least one student group.");
        }
        return new BookingDraft(required(hall, "a lecture hall"), optional(course), date(date), starts, ends,
                text, selected(type), integer(attendance, "Attendance"), groupIds);
    }
}
