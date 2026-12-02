package lk.ac.kln.hallsync.desktop;

import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import lk.ac.kln.hallsync.model.*;
import lk.ac.kln.hallsync.service.BookingService;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static lk.ac.kln.hallsync.desktop.Forms.*;

final class BookingWizard {
    private final Workspace workspace;
    private final Booking previous;
    private final ComboBox<LookupOption> hall, course;
    private final ListView<LookupOption> groups;
    private final DatePicker date;
    private final TextField start, end, attendance;
    private final TextArea purpose;
    private final ComboBox<BookingType> type;
    private final VBox pane = new VBox(10);
    private final VBox content = new VBox(10);
    private final Label error;
    private int step;

    BookingWizard(Workspace workspace, Integer hallId, Booking previous, List<Integer> oldGroups,
                  LocalDate defaultDate, String defaultStart, String defaultEnd, String defaultAttendance) {
        this.workspace = workspace;
        this.previous = previous;
        var catalog = workspace.catalog();
        hall = lookup(catalog.halls().stream().filter(h -> h.status().equals("Active")
                && !h.buildingCode().equals("HS-DEMO") || previous != null && h.id() == previous.hallId())
                .map(LectureHall::option).toList(), hallId, false);
        course = lookup(catalog.courses().stream().map(CourseUnit::option).toList(), previous == null ? null : previous.courseId(), true);
        groups = new ListView<>();
        groups.getItems().addAll(catalog.groups().stream().map(StudentGroup::option).toList());
        groups.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        groups.setPrefHeight(125);
        for (int i = 0; i < groups.getItems().size(); i++) {
            if (oldGroups.contains(groups.getItems().get(i).id())) groups.getSelectionModel().select(i);
        }
        date = new DatePicker(previous == null ? defaultDate : previous.date());
        start = text(previous == null ? defaultStart : previous.start().toString());
        end = text(previous == null ? defaultEnd : previous.end().toString());
        attendance = text(previous == null ? defaultAttendance : Integer.toString(previous.attendance()));
        purpose = area(previous == null ? "" : previous.purpose());
        type = choice(List.of(BookingType.values()), previous == null ? BookingType.Lecture : previous.type());
        error = workspace.t().paragraph("");
        error.setTextFill(javafx.scene.paint.Color.web(workspace.t().rose));
    }

    void show() {
        pane.getChildren().addAll(content, error);
        draw();
        workspace.app.edit(previous == null ? "Make room for what’s next." : "Edit pending request",
                pane, previous == null ? "Send request" : "Save changes", () -> {
                    if (step != 2) throw new IllegalArgumentException("Continue to the review step before submitting.");
                    BookingDraft draft = draft();
                    return () -> {
                        var booking = workspace.app.services().bookings;
                        if (previous == null) booking.create(workspace.app.user(), draft);
                        else booking.update(workspace.app.user(), previous.id(), draft);
                    };
                }, () -> workspace.saved(previous == null ? "Request submitted. It is now Pending." : "Request updated."));
    }

    private void draw() {
        error.setText("");
        content.getChildren().setAll(workspace.t().eyebrow(switch (step) {
            case 0 -> "1 / SPACE AND TIME";
            case 1 -> "2 / SESSION DETAILS";
            default -> "3 / REVIEW";
        }));
        if (step == 0) {
            content.getChildren().addAll(field("Lecture hall", hall), field("Date", date),
                    new FlowPane(8, 8, field("Start (HH:mm)", start), field("End (HH:mm)", end)),
                    field("Expected attendance", attendance));
        } else if (step == 1) {
            var groupLabel = workspace.t().paragraph("Student groups (Ctrl or Command-click to choose more than one)");
            content.getChildren().addAll(field("Session type", type), field("Purpose", purpose), field("Course unit", course), groupLabel, groups,
                    workspace.t().paragraph("Lecture and Tutorial requests require a course and at least one student group."));
        } else {
            BookingDraft draft = draft();
            var summary = workspace.t().card(workspace.t().label(hall.getValue().label(), 17, workspace.t().ink, true),
                    workspace.t().paragraph(draft.date() + "  ·  " + draft.start() + "–" + draft.end() + "  ·  Asia/Colombo"),
                    workspace.t().paragraph(draft.type() + "  ·  " + draft.attendance() + " attendees"),
                    workspace.t().paragraph(draft.purpose()),
                    workspace.t().paragraph("Course: " + (optional(course) == null ? "—" : course.getValue().label())
                            + "  ·  Groups: " + groups.getSelectionModel().getSelectedItems().stream().map(LookupOption::label).toList()));
            summary.setPadding(new Insets(15));
            content.getChildren().addAll(summary, workspace.t().paragraph("A Pending request does not reserve the hall until it is approved."));
        }
        var actions = new FlowPane(8, 8);
        if (step > 0) actions.getChildren().add(workspace.button("Back", false, () -> { step--; draw(); }));
        if (step < 2) actions.getChildren().add(workspace.button("Continue", true, this::next));
        content.getChildren().add(actions);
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
        } catch (IllegalArgumentException ex) { error.setText(ex.getMessage()); }
    }

    private BookingDraft draft() {
        LocalTime starts = time(start), ends = time(end);
        String text = purpose.getText().strip();
        if (text.isEmpty() || text.length() > 255) throw new IllegalArgumentException("Enter a purpose of 1–255 characters.");
        List<Integer> selected = groups.getSelectionModel().getSelectedItems().stream().map(LookupOption::id).toList();
        if (type.getValue().requiresAcademics() && (optional(course) == null || selected.isEmpty())) {
            throw new IllegalArgumentException("Select a course and at least one student group.");
        }
        return new BookingDraft(required(hall, "a lecture hall"), optional(course), date(date), starts, ends,
                text, type.getValue(), integer(attendance, "Attendance"), selected);
    }
}
