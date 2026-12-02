package lk.ac.kln.hallsync.desktop;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Insets;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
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
    private final ComboBox<LookupOption> hall, course;
    private final ScrollPane groups;
    private final Map<LookupOption, CheckBox> groupChecks = new LinkedHashMap<>();
    private final BooleanProperty review = new SimpleBooleanProperty();
    private final Button back, next;
    private static final List<String> STEPS = List.of("Space & time", "Session details", "Review");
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
        var groupOptions = new VBox(8);
        groupOptions.setPadding(new Insets(8));
        for (var group : catalog.groups()) {
            var option = group.option();
            var check = new CheckBox(option.label());
            check.setSelected(oldGroups.contains(option.id()));
            check.setWrapText(true);
            check.setMaxWidth(Double.MAX_VALUE);
            groupOptions.getChildren().add(check);
            groupChecks.put(option, check);
        }
        if (groupChecks.isEmpty()) groupOptions.getChildren().add(
                workspace.t().paragraph("An administrator can add student groups in Campus manager."));
        groups = workspace.app.scroll(groupOptions);
        groups.setAccessibleText("Student groups");
        groups.setPrefViewportHeight(95);
        groups.setStyle("-fx-background-color:-hs-field;-fx-border-color:-hs-line;-fx-border-radius:7;-fx-background-radius:7;");
        back = workspace.button("Back", false, () -> { step--; draw(); });
        next = workspace.button("Continue", true, this::next);
        next.visibleProperty().bind(review.not());
        next.managedProperty().bind(next.visibleProperty());
        next.defaultButtonProperty().bind(review.not());
        date = new DatePicker(previous == null ? defaultDate : previous.date());
        start = text(previous == null ? defaultStart : previous.start().toString());
        end = text(previous == null ? defaultEnd : previous.end().toString());
        attendance = text(previous == null ? defaultAttendance : Integer.toString(previous.attendance()));
        purpose = area(previous == null ? "" : previous.purpose());
        type = choice(List.of(BookingType.values()), previous == null ? BookingType.Lecture : previous.type());
        error = workspace.t().paragraph("");
        error.setStyle("-fx-text-fill:-hs-rose;");
        error.managedProperty().bind(error.textProperty().isNotEmpty());
        error.visibleProperty().bind(error.managedProperty());
    }

    void show() {
        pane.getChildren().addAll(content, error);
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
                }, () -> workspace.saved(previous == null ? "Request submitted. It is now Pending." : "Request updated."), review, back, next);
    }

    private void draw() {
        error.setText("");
        review.set(step == 2);
        back.setVisible(step > 0);
        back.setManaged(step > 0);
        var track = new HBox(6);
        for (int i = 0; i < STEPS.size(); i++) {
            var line = new Region();
            line.setPrefHeight(4);
            line.setMaxWidth(Double.MAX_VALUE);
            line.setStyle("-fx-background-radius:3;-fx-background-color:" + (i <= step ? "-hs-accent;" : "-hs-line;"));
            HBox.setHgrow(line, Priority.ALWAYS);
            track.getChildren().add(line);
        }
        content.getChildren().setAll(track, workspace.t().eyebrow("Step " + (step + 1) + " of 3"),
                workspace.t().label(STEPS.get(step), 20, Theme.ink, true));
        if (step == 0) {
            content.getChildren().addAll(field("Lecture hall", hall), field("Date", date),
                    new FlowPane(8, 8, field("Start (HH:mm)", start), field("End (HH:mm)", end)),
                    field("Expected attendance", attendance));
        } else if (step == 1) {
            var groupLabel = workspace.t().paragraph("Student groups · tick each group attending");
            content.getChildren().addAll(field("Session type", type), field("Purpose", purpose), field("Course unit", course), groupLabel, groups,
                    workspace.t().paragraph("Lecture and Tutorial requests require a course and at least one student group."));
        } else {
            BookingDraft draft = draft();
            var groupNames = selectedGroups().stream().map(LookupOption::label).toList();
            var summary = workspace.t().card(workspace.t().label(hall.getValue().label(), 17, workspace.t().ink, true),
                    workspace.t().paragraph(draft.date() + "  ·  " + draft.start() + "–" + draft.end() + "  ·  Asia/Colombo"),
                    workspace.t().paragraph(draft.type() + "  ·  " + draft.attendance() + " attendees"),
                    workspace.t().paragraph(draft.purpose()),
                    workspace.t().paragraph("Course: " + (optional(course) == null ? "—" : course.getValue().label())
                            + "  ·  Groups: " + (groupNames.isEmpty() ? "—" : String.join(", ", groupNames))));
            summary.setPadding(new Insets(15));
            content.getChildren().addAll(summary, workspace.t().paragraph("A Pending request does not reserve the hall until it is approved."));
        }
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
        } catch (IllegalArgumentException ex) { error.setText(ex.getMessage()); }
    }

    private BookingDraft draft() {
        LocalTime starts = time(start), ends = time(end);
        String text = purpose.getText().strip();
        if (text.isEmpty() || text.length() > 255) throw new IllegalArgumentException("Enter a purpose of 1–255 characters.");
        List<Integer> selected = selectedGroups().stream().map(LookupOption::id).toList();
        if (type.getValue().requiresAcademics() && (optional(course) == null || selected.isEmpty())) {
            throw new IllegalArgumentException("Select a course and at least one student group.");
        }
        return new BookingDraft(required(hall, "a lecture hall"), optional(course), date(date), starts, ends,
                text, type.getValue(), integer(attendance, "Attendance"), selected);
    }
}
