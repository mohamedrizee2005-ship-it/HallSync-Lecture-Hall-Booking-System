package lk.ac.kln.hallsync.desktop;

import com.google.gson.JsonObject;
import javafx.beans.binding.Bindings;
import javafx.beans.property.SimpleObjectProperty;
import javafx.geometry.Insets;
import javafx.print.PrinterJob;
import javafx.scene.Node;
import javafx.scene.chart.*;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import lk.ac.kln.hallsync.model.*;
import lk.ac.kln.hallsync.CampusDirectory;

import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;

import static lk.ac.kln.hallsync.desktop.Forms.*;
import static lk.ac.kln.hallsync.desktop.Workspace.*;

final class ManagementPages {
    private final Workspace w;
    private final DesktopApplication app;
    private String catalogTab = "Departments", careTab = "Hall equipment";
    private String applicationFilter = "Pending";
    private ReportKind reportKind = ReportKind.BookingDetails;
    private java.time.LocalDate reportFrom = today().minusDays(30), reportTo = today().plusDays(30);

    ManagementPages(Workspace workspace) {
        w = workspace;
        app = workspace.app;
    }

    void applications() {
        w.title("ADMINISTRATION", "Account approvals", "Review student and lecturer registrations before granting access.");
        var status = choice(List.of("Pending", "Approved", "Rejected", "All statuses"), applicationFilter);
        var query = text("");
        query.setPromptText("Name, email, username or staff ID");
        var output = new VBox(10);
        w.body(row(field("Status", status), field("Search", query)));
        w.body(output);
        var source = new SimpleObjectProperty<List<AccountApplication>>(List.of());
        Runnable render = () -> {
            String term = query.getText().strip().toLowerCase(Locale.ROOT);
            var data = source.get().stream().filter(a -> contains(term, a.fullName(), a.email(), a.username(), a.staffId(), a.department())).toList();
            var table = w.table(data, List.of("Applicant", "Username", "Department", "Role", "Submitted", "Status"),
                    a -> cells(a.fullName(), a.username(), a.department(), a.role(), a.submittedAt(), a.status()));
            table.setPlaceholder(w.t().paragraph(term.isEmpty() && applicationFilter.equals("Pending")
                    ? "No accounts are waiting for approval." : "No registrations match these filters."));
            output.getChildren().setAll(table, w.selection(table, "Review application", this::applicationDetails));
        };
        query.textProperty().addListener((obs, old, value) -> render.run());
        Runnable refresh = () -> {
            applicationFilter = status.getValue();
            String filter = applicationFilter.equals("All statuses") ? null : applicationFilter;
            app.task(app.authenticated(() -> app.services().accountApplications.list(app.user(), filter)), records -> {
                source.set(records);
                render.run();
            });
        };
        status.setOnAction(e -> refresh.run());
        refresh.run();
    }

    private void applicationDetails(AccountApplication a) {
        var detail = new VBox(9, w.t().badge(a.status()), w.t().paragraph(a.fullName() + "  ·  " + a.role()),
                w.t().paragraph(a.email() + "  ·  " + a.username()),
                w.t().paragraph("Department: " + Objects.toString(a.department(), "—") + "  ·  Staff ID: " + Objects.toString(a.staffId(), "—")),
                w.t().paragraph("Submitted: " + a.submittedAt()),
                w.t().paragraph("Reviewed by: " + Objects.toString(a.reviewerName(), "—")),
                w.t().paragraph("Review note: " + Objects.toString(a.reviewNote(), "—")));
        var actions = new ArrayList<Button>();
        if (a.status().equals("Pending")) {
            actions.add(w.button("Approve", true, () -> reviewApplication(a, "Approved")));
            actions.add(w.button("Reject", false, () -> reviewApplication(a, "Rejected")));
        }
        w.details("Account application #" + a.id(), detail, actions);
    }

    private void reviewApplication(AccountApplication a, String decision) {
        boolean approve = decision.equals("Approved");
        var verified = new CheckBox("I independently verified the applicant’s university identity.");
        verified.setWrapText(true);
        var note = area("");
        var fields = new VBox(9, w.t().paragraph(a.fullName() + "  ·  " + a.role()));
        if (approve) fields.getChildren().add(verified);
        fields.getChildren().add(field(approve ? "Review note (optional)" : "Reason for rejection", note));
        app.edit(approve ? "Approve application" : "Reject application", fields,
                approve ? "Approve" : "Reject", () -> {
                    String value = note.getText();
                    boolean checked = verified.isSelected();
                    return () -> app.services().accountApplications.review(app.user(), a.id(), decision, value, checked);
                }, () -> w.saved("Application " + decision.toLowerCase(Locale.ROOT) + "."));
    }

    private static final Map<String, String> ADD_LABEL = Map.of(
            "Departments", "Add department", "Buildings", "Add building", "Lecture halls", "Add lecture hall",
            "Course units", "Add course unit", "Student groups", "Add student group", "Equipment types", "Add equipment type");

    void catalogPage() {
        var add = w.button(ADD_LABEL.get(catalogTab), true, () -> catalogForm(catalogTab, null));
        w.title("ADMINISTRATION", "Campus manager", "Choose the records you want to view or add.", add);
        var tabs = new FlowPane(7, 7);
        var data = new VBox(10);
        var group = new ToggleGroup();
        for (String name : List.of("Departments", "Buildings", "Lecture halls", "Course units", "Student groups", "Equipment types")) {
            var tab = new ToggleButton(name);
            tab.setToggleGroup(group);
            tab.setSelected(name.equals(catalogTab));
            tab.setMinHeight(36);
            tab.styleProperty().bind(Bindings.createStringBinding(() -> {
                String fill = tab.isSelected() || tab.isHover() ? "-hs-tint" : "-hs-surface";
                String edge = tab.isSelected() || tab.isFocused() ? "-hs-accent" : "-hs-line";
                return "-fx-padding:7 12;-fx-background-color:" + fill + ";-fx-border-color:" + edge
                        + ";-fx-border-radius:8;-fx-background-radius:8;-fx-text-fill:-hs-ink;-fx-cursor:hand;";
            }, tab.selectedProperty(), tab.focusedProperty(), tab.hoverProperty()));
            tab.setOnAction(event -> {
                tab.setSelected(true);
                catalogTab = name;
                add.setText(ADD_LABEL.get(name));
                renderCatalog(data);
            });
            tabs.getChildren().add(tab);
        }
        w.body(tabs);
        w.body(data);
        renderCatalog(data);
    }

    private void renderCatalog(VBox data) {
        var c = w.catalog();
        data.getChildren().clear();
        switch (catalogTab) {
            case "Departments" -> data.getChildren().add(w.table(c.departments(), List.of("Department", "ID"), d -> cells(d.label(), d.id())));
            case "Buildings" -> data.getChildren().add(w.table(c.buildings(), List.of("Building", "Code", "Location"), b -> cells(b.name(), b.code(), b.location())));
            case "Lecture halls" -> {
                var halls = w.table(c.halls(), List.of("Hall", "Building", "Capacity", "Floor", "Status"),
                        h -> cells(h.number(), h.buildingName(), h.capacity(), h.floor(), h.status()));
                data.getChildren().addAll(halls, w.selection(halls, "Manage hall", this::manageHall));
            }
            case "Course units" -> data.getChildren().add(w.table(c.courses(), List.of("Code", "Title", "Department"),
                    r -> cells(r.code(), r.title(), c.department(r.departmentId()))));
            case "Student groups" -> data.getChildren().add(w.table(c.groups(), List.of("Group", "Department", "Intake", "Study year"),
                    g -> cells(g.name(), c.department(g.departmentId()), g.intakeYear(), g.studyYear())));
            case "Equipment types" -> data.getChildren().add(w.table(c.facilities(), List.of("Equipment", "Description"), f -> cells(f.name(), f.description())));
            default -> throw new IllegalStateException("Catalogue unavailable.");
        }
    }

    private void catalogForm(String kind, LectureHall existing) {
        if (kind.equals("Lecture halls")) {
            hallForm(existing, null);
            return;
        }
        var name = text("");
        var code = text("");
        var extra = text("");
        var intake = text(Integer.toString(today().getYear()));
        var year = text("1");
        var dept = lookup(w.catalog().departments(), null, false);
        var fields = switch (kind) {
            case "Buildings" -> new VBox(9, field("Building code", code), field("Building name", name), field("Location", extra));
            case "Course units" -> new VBox(9, field("Department", dept), field("Course code", code), field("Course title", name));
            case "Student groups" -> new VBox(9, field("Department", dept), field("Group name", name), field("Intake year", intake), field("Study year", year));
            case "Equipment types" -> new VBox(9, field("Equipment name", name), field("Description", extra));
            default -> field("Department name", name);
        };
        app.edit(ADD_LABEL.get(kind), fields, "Save", () -> {
            var actor = app.user();
            var service = app.services().catalog;
            String n = name.getText(), c = code.getText(), x = extra.getText();
            return switch (kind) {
                case "Departments" -> () -> app.services().departments.add(actor, n);
                case "Buildings" -> () -> service.addBuilding(actor, c, n, x);
                case "Equipment types" -> () -> service.addFacility(actor, n, x);
                case "Course units" -> {
                    int department = required(dept, "a department");
                    yield () -> service.addCourse(actor, department, c, n);
                }
                case "Student groups" -> {
                    int department = required(dept, "a department");
                    int batch = integer(intake, "Intake year"), academicYear = integer(year, "Study year");
                    yield () -> service.addGroup(actor, department, n, batch, academicYear);
                }
                default -> throw new IllegalStateException("Catalogue unavailable.");
            };
        }, () -> w.saved("Record saved."));
    }

    private void manageHall(LectureHall hall) {
        w.details("Manage " + hall.label(), new VBox(8, w.t().badge(hall.status()),
                w.t().paragraph(hall.buildingName() + "  ·  " + hall.capacity() + " seats")),
                List.of(w.button("Edit hall", true, () -> hallForm(hall, null)),
                        w.button("Retire or remove hall", false, () -> w.confirm(
                                "Retire or remove this hall?", "A hall with history becomes inactive. An unused hall is removed. Future approved bookings must be cancelled first.",
                                "Retire or remove", () -> app.services().catalog.removeHall(app.user(), hall.id()),
                                "Hall retired or removed."))));
    }

    private void hallForm(LectureHall existing, JsonObject suggestion) {
        var all = w.catalog().buildings();
        String code = existing != null ? existing.buildingCode() : suggestion == null ? "" : value(suggestion, "buildingCode");
        Integer buildingId = all.stream().filter(b -> b.code().equals(code)).map(Building::id).findFirst().orElse(null);
        var building = lookup(w.catalog().buildingChoices(), buildingId, false);
        var number = text(existing != null ? existing.number() : suggestion == null ? "" : value(suggestion, "number"));
        var floor = text(existing != null ? existing.floor() : suggestion == null ? "" : value(suggestion, "floor"));
        var capacity = text(existing != null ? Integer.toString(existing.capacity()) : suggestion == null ? "" : value(suggestion, "capacity"));
        var active = choice(List.of("Active", "Inactive"), existing == null ? "Active" : existing.status());
        var fields = new VBox(10, field("Building", building), field("Hall number", number),
                field("Floor (optional)", floor), field("Capacity", capacity));
        if (existing != null) fields.getChildren().add(field("Status", active));
        app.edit(existing == null ? "Add lecture hall" : "Manage " + existing.label(), fields, "Save hall", () -> {
            int selected = required(building, "a building"), seats = integer(capacity, "Capacity");
            String n = number.getText(), f = floor.getText(), status = active.getValue();
            return () -> {
                if (existing == null) app.services().catalog.addHall(app.user(), selected, n, f, seats);
                else app.services().catalog.editHall(app.user(), existing.id(), selected, n, f, seats, status);
            };
        }, () -> w.saved("Hall saved."));
    }

    void care() {
        boolean blocks = careTab.equals("Maintenance blocks");
        w.title("HALL CARE", "Equipment and maintenance.", "Track equipment and make room for maintenance.",
                w.button(blocks ? "Add hall block" : "Update equipment", true, () -> {
                    if (blocks) blockForm(); else equipmentForm(null);
                }));
        var tabs = new FlowPane(8, 8);
        for (String name : List.of("Hall equipment", "Maintenance blocks"))
            tabs.getChildren().add(w.button(name, careTab.equals(name), () -> { careTab = name; w.reload(); }));
        w.body(tabs);
        if (!blocks) {
            var table = w.table(w.catalog().equipment(), List.of("Hall", "Equipment", "Total", "Working", "Needs attention"),
                    e -> cells(e.hallLabel(), e.facilityName(), e.quantity(), e.workingQuantity(), e.quantity() - e.workingQuantity()));
            w.body(table);
            w.body(w.selection(table, "Update selected equipment", this::equipmentForm));
            return;
        }
        app.task(app.authenticated(() -> app.services().blocks.list(app.user())), records -> {
            var table = w.table(records, List.of("Hall", "Starts", "Ends", "Reason", "Recorded by", "Status"),
                    b -> cells(b.hallLabel(), b.start(), b.end(), b.reason(), b.recordedBy(), b.status()));
            w.body(table);
            var cancel = w.button("Cancel block", false, () -> {
                HallBlock block = table.getSelectionModel().getSelectedItem();
                w.confirm("Cancel maintenance block", "Open " + block.hallLabel() + " for reservations during this time?",
                        "Cancel block", () -> app.services().blocks.cancel(app.user(), block.id()), "Hall block cancelled.");
            });
            cancel.disableProperty().bind(javafx.beans.binding.Bindings.createBooleanBinding(() -> {
                var selected = table.getSelectionModel().getSelectedItem();
                return selected == null || !"Active".equals(selected.status());
            }, table.getSelectionModel().selectedItemProperty()));
            w.body(cancel);
        });
    }

    private void equipmentForm(HallFacility previous) {
        var hall = lookup(w.catalog().hallChoices(), previous == null ? null : previous.hallId(), false);
        var facility = lookup(w.catalog().facilityChoices(), previous == null ? null : previous.facilityId(), false);
        var total = text(previous == null ? "1" : Integer.toString(previous.quantity()));
        var working = text(previous == null ? "1" : Integer.toString(previous.workingQuantity()));
        app.edit("Update equipment", new VBox(9, field("Hall", hall), field("Equipment type", facility),
                field("Total quantity", total), field("Working quantity", working)), "Save equipment", () -> {
            int h = required(hall, "a hall"), f = required(facility, "an equipment type");
            int t = integer(total, "Quantity"), k = integer(working, "Working quantity");
            return () -> app.services().catalog.setEquipment(app.user(), h, f, t, k);
        }, () -> w.saved("Equipment saved."));
    }

    private void blockForm() {
        var hall = lookup(w.catalog().hallChoices(), null, false);
        var from = new DatePicker(today().plusDays(1));
        var to = new DatePicker(today().plusDays(1));
        var start = text("09:00");
        var end = text("10:00");
        var reason = area("");
        app.edit("Add hall block", new VBox(9, field("Hall", hall),
                row(field("Start date", from), field("Start time", start)),
                row(field("End date", to), field("End time", end)), field("Reason", reason)), "Save block", () -> {
            int id = required(hall, "a hall");
            var a = LocalDateTime.of(date(from), time(start));
            var b = LocalDateTime.of(date(to), time(end));
            String note = reason.getText();
            return () -> app.services().blocks.create(app.user(), id, a, b, note);
        }, () -> w.saved("Hall block saved."));
    }

    void people() {
        w.title("CAMPUS ACCOUNTS", "People.", "Provision accounts and manage access.",
                w.button("Provision account", true, this::provision));
        var filter = lookup(w.catalog().departments(), null, true);
        var query = text("");
        w.body(row(field("Department", filter), field("Search accounts", query)));
        var output = new VBox(9);
        w.body(output);
        var source = new SimpleObjectProperty<List<AccountSummary>>(List.of());
        Runnable render = () -> {
            String input = query.getText().strip().toLowerCase(Locale.ROOT);
            var table = w.table(source.get().stream().filter(a -> contains(input, a.fullName(), a.username(), a.email())).toList(),
                    List.of("Name", "Username", "Department", "Email", "Role", "Status"),
                    a -> cells(a.fullName(), a.username(), a.department(), a.email(), a.role(), a.active() ? "Active" : "Inactive"));
            output.getChildren().setAll(table, w.selection(table, "Manage account", this::managePerson));
        };
        query.textProperty().addListener((obs, old, value) -> render.run());
        Runnable refresh = () -> {
            Integer department = optional(filter);
            app.task(app.authenticated(() -> app.services().accounts.list(app.user(), department)), records -> {
                source.set(records);
                render.run();
            });
        };
        filter.setOnAction(e -> refresh.run());
        refresh.run();
    }

    private void provision() {
        var name = text("");
        var email = text("");
        var username = text("");
        var dept = lookup(w.catalog().departments(), null, true);
        var role = choice(List.of("Student", "Lecturer", "AdminStaff"), "Lecturer");
        var pass = new PasswordField();
        var confirm = new PasswordField();
        app.edit("Provision account", new VBox(9, field("Full name", name), field("Email", email), field("Username", username),
                field("Department", dept), field("Role", role), password("Password", pass), field("Confirm password", confirm)),
                "Create account", () -> {
                    if (!pass.getText().equals(confirm.getText())) throw new IllegalArgumentException("The passwords do not match.");
                    var draft = new AccountDraft(optional(dept), name.getText(), email.getText(), username.getText());
                    String selected = role.getValue();
                    char[] secret = pass.getText().toCharArray();
                    pass.clear();
                    confirm.clear();
                    return () -> {
                        try { app.services().accounts.provision(app.user(), draft, secret, selected); }
                        finally { Arrays.fill(secret, '\0'); }
                    };
                }, () -> w.saved("Account created."));
    }

    private void managePerson(AccountSummary account) {
        var role = choice(List.of("Student", "Lecturer", "AdminStaff"), account.role());
        var active = new CheckBox("Account is active");
        active.setSelected(account.active());
        app.edit("Manage account access", new VBox(9, w.t().paragraph(account.fullName()), field("Role", role), active),
                "Save access", () -> {
                    String selected = role.getValue();
                    boolean enabled = active.isSelected();
                    return () -> app.services().accounts.manage(app.user(), account.id(), selected, enabled);
                }, () -> w.saved("Account access updated."));
    }

    void issues() {
        w.title("CAMPUS CARE", "Room reports.", "Report room equipment, capacity and other issues.",
                w.button("Report a room issue", true, () -> issueForm(null)));
        app.task(app.authenticated(() -> app.services().issues.list(app.user())), issues -> {
            var table = w.table(issues, List.of("ID", "Hall", "Category", "Reported", "Details", "Status"),
                    e -> cells(e.id(), e.hallLabel(), e.category(), e.createdAt(), e.details(), e.status()));
            w.body(table);
            w.body(w.selection(table, "Open room report", this::issueDetails));
        });
    }

    void issueForm(Integer selectedHall) {
        var hall = lookup(w.catalog().hallChoices(), selectedHall, false);
        var category = choice(List.of("Equipment", "Capacity", "Other"), "Equipment");
        var details = area("");
        app.edit("Report a room issue", new VBox(9, field("Lecture hall", hall), field("Category", category), field("Details", details)),
                "Send report", () -> {
                    int h = required(hall, "a hall");
                    String type = category.getValue(), description = details.getText();
                    return () -> app.services().issues.report(app.user(), h, type, description);
                }, () -> w.saved("Room report sent."));
    }

    private void issueDetails(RoomIssue issue) {
        var body = new VBox(9, w.t().badge(issue.status()), w.t().paragraph(issue.hallLabel() + "  ·  " + issue.category()),
                w.t().paragraph(issue.details()), w.t().paragraph("Reported: " + issue.createdAt() + " by " + issue.reporterName()),
                w.t().paragraph("Resolution: " + Objects.toString(issue.reviewNote(), "—")));
        var actions = new ArrayList<Button>();
        if (app.admin() && "Open".equals(issue.status())) actions.add(w.button("Resolve report", true, () -> {
            var note = area("");
            app.edit("Resolve room report", field("Resolution note", note), "Resolve", () -> {
                String value = note.getText();
                return () -> app.services().issues.resolve(app.user(), issue.id(), value);
            }, () -> w.saved("Report resolved."));
        }));
        w.details("Room report #" + issue.id(), body, actions);
    }

    void campus() {
        var campus = w.campusData();
        var actions = new ArrayList<Node>();
        actions.add(link("Campus map", value(campus, "mapUrl")));
        actions.add(link("Course materials", "https://ekel.kln.ac.lk"));
        actions.add(w.button("Photo credits", false, this::photoCredits));
        if (app.admin()) actions.add(w.button("Load university directory", true, () -> w.confirm("Load campus reference data",
                "Add missing reference rows and preserve existing halls, accounts and reservations.",
                "Load references", () -> CampusDirectory.install(app.services(), app.user()), "Campus references loaded.")));
        w.title("UNIVERSITY OF KELANIYA", "Explore Kelaniya campus.", "University reference data and teaching spaces from published sources.",
                actions.toArray(Node[]::new));
        var photo = Theme.photoCard("kelaniya-computing.jpg", w.t().label("Campus spaces & timetables", 28, "#ffffff", true));
        photo.setMinHeight(180);
        w.body(photo);
        List<JsonObject> faculties = objects(campus, "faculties");
        var names = new ArrayList<String>();
        names.add("All faculties");
        faculties.stream().map(f -> value(f, "name")).forEach(names::add);
        var selection = choice(names, "All faculties");
        var query = text("");
        var directory = new VBox(10);
        var buildingsAndVenues = new VBox(12);
        w.body(row(field("Faculty", selection), field("Find department", query)));
        w.body(directory);
        Runnable render = () -> {
            String term = query.getText().strip().toLowerCase(Locale.ROOT);
            directory.getChildren().clear();
            for (var faculty : faculties) {
                String name = value(faculty, "name");
                if (!selection.getValue().equals("All faculties") && !selection.getValue().equals(name)) continue;
                var departments = new ArrayList<String>();
                for (var department : faculty.getAsJsonArray("departments")) {
                    if (contains(term, department.getAsString(), name)) departments.add(department.getAsString());
                }
                if (departments.isEmpty()) continue;
                directory.getChildren().add(w.t().card(w.t().label(name, 16, w.t().ink, true),
                        w.t().paragraph(value(faculty, "location") + "  ·  " + String.join("  /  ", departments)),
                        link("University source", value(faculty, "source"))));
            }
            if (directory.getChildren().isEmpty()) directory.getChildren().add(w.t().paragraph("No departments match your search."));
        };
        Runnable renderVenues = () -> {
            String name = selection.getValue();
            String id = faculties.stream().filter(f -> value(f, "name").equals(name))
                    .map(f -> value(f, "id")).findFirst().orElse(null);
            var buildings = objects(campus, "buildings").stream()
                    .filter(b -> id == null || id.equals(value(b, "faculty"))).toList();
            var codes = buildings.stream().map(b -> value(b, "code")).toList();
            var catalogue = w.table(buildings, List.of("Code", "Building", "Location"),
                    b -> cells(value(b, "code"), value(b, "name"), value(b, "location")));
            var venues = w.table(objects(campus, "venues").stream().filter(v -> codes.contains(value(v, "buildingCode"))).toList(),
                    List.of("Building", "Room", "Floor", "Published seats", "Status"),
                    v -> cells(value(v, "buildingCode"), value(v, "number"), value(v, "floor"), value(v, "capacity"),
                            configured(v) ? "Configured" : "Not configured"));
            buildingsAndVenues.getChildren().setAll(
                    w.t().label("Building codes and teaching spaces", 20, w.t().ink, true),
                    w.t().paragraph("Confirm capacity and equipment with the faculty office before enabling bookings."),
                    catalogue, w.selection(catalogue, "Building reference", b -> w.details(value(b, "name"),
                            new VBox(9, w.t().paragraph(value(b, "location")), link("University source", value(b, "source"))), List.of())),
                    venues, w.selection(venues, "Venue details", this::venueDetails));
        };
        selection.setOnAction(e -> { render.run(); renderVenues.run(); });
        query.textProperty().addListener((a, b, c) -> render.run());
        render.run();
        w.body(buildingsAndVenues);
        renderVenues.run();
    }

    private void venueDetails(JsonObject venue) {
        var details = new VBox(9, w.t().paragraph(value(venue, "buildingCode") + " / " + value(venue, "number")),
                w.t().paragraph("Published seating: " + (value(venue, "capacity").isBlank() ? "Unconfirmed" : value(venue, "capacity"))),
                link("University source", value(venue, "source")));
        var actions = new ArrayList<Button>();
        w.catalog().halls().stream().filter(h -> h.buildingCode().equals(value(venue, "buildingCode"))
                && h.number().equalsIgnoreCase(value(venue, "number"))).findFirst()
                .ifPresent(hall -> actions.add(w.button("View hall", true, () -> w.openHall(hall))));
        if (app.admin() && actions.isEmpty()) actions.add(w.button("Configure hall", true, () -> hallForm(null, venue)));
        w.details("Campus venue", details, actions);
    }

    private boolean configured(JsonObject venue) {
        return w.catalog().halls().stream().anyMatch(h -> h.buildingCode().equals(value(venue, "buildingCode"))
                && h.number().equalsIgnoreCase(value(venue, "number")));
    }

    private void photoCredits() {
        var credits = new VBox(8);
        for (var photo : objects(w.campusData(), "photos")) {
            credits.getChildren().add(link(value(photo, "title") + " · " + value(photo, "author") + " · " + value(photo, "license"), value(photo, "source")));
        }
        if (credits.getChildren().isEmpty()) credits.getChildren().add(link("Photo sources and licenses",
                "https://github.com/mohamedrizee2005-ship-it/HallSync-Lecture-Hall-Booking-System/blob/main/PHOTO_CREDITS.md"));
        w.details("Campus photography", credits, List.of());
    }

    private Hyperlink link(String label, String url) {
        var link = new Hyperlink(label);
        link.setStyle("-fx-text-fill:-hs-accent;");
        link.setDisable(!url.startsWith("https://"));
        link.setOnAction(e -> app.getHostServices().showDocument(url));
        return link;
    }

    static String value(JsonObject object, String key) {
        var v = object.get(key);
        return v == null || v.isJsonNull() ? "" : v.getAsString();
    }

    static List<JsonObject> objects(JsonObject object, String key) {
        var array = object.getAsJsonArray(key);
        var result = new ArrayList<JsonObject>();
        if (array != null) array.forEach(e -> result.add(e.getAsJsonObject()));
        return result;
    }

    void reports() {
        w.title("UNIVERSITY OF KELANIYA", "Reports and insights.", "Scheduled reservations for your selected date range.");
        var from = new DatePicker(reportFrom);
        var to = new DatePicker(reportTo);
        var kind = choice(List.of(ReportKind.values()), reportKind);
        var result = new VBox(12);
        Runnable load = () -> {
            try {
                reportFrom = date(from);
                reportTo = date(to);
                reportKind = kind.getValue();
                app.task(app.authenticated(() -> {
                    var service = app.services().reports;
                    var actor = app.user();
                    return new ReportData(service.load(actor, reportKind, reportFrom, reportTo),
                            service.load(actor, ReportKind.StatusTotals, reportFrom, reportTo),
                            service.load(actor, ReportKind.HallUsage, reportFrom, reportTo));
                }), records -> drawReport(result, records, reportKind));
            } catch (IllegalArgumentException ex) { app.notifyUser(ex.getMessage(), true); }
        };
        w.body(w.t().card(new FlowPane(8, 8, field("From", from), field("To", to), field("Report", kind),
                w.button("Apply range", true, load))));
        w.body(result);
        load.run();
    }

    private record ReportData(ReportTable report, ReportTable totals, ReportTable usage) { }

    private void drawReport(VBox pane, ReportData records, ReportKind kind) {
        var bookings = records.totals().rows().stream().mapToLong(r -> Long.parseLong(r.get(1))).sum();
        var minutes = records.usage().rows().stream().mapToLong(r -> Long.parseLong(r.get(3))).sum();
        var pie = new PieChart();
        pie.setTitle("Booking status");
        pie.setPrefHeight(245);
        pie.setPrefWidth(340);
        pie.setAnimated(false);
        var colors = Map.of("Approved", "#459b7a", "Pending", "#d8b36b", "Completed", "#648ec0",
                "Cancelled", "#a0aeb3", "Rejected", "#bd786c");
        records.totals().rows().forEach(r -> {
            var slice = new PieChart.Data(r.get(0), Long.parseLong(r.get(1)));
            slice.nodeProperty().addListener((o, before, node) -> {
                if (node != null) node.setStyle("-fx-pie-color:" + colors.getOrDefault(slice.getName(), "#a0aeb3") + ";");
            });
            pie.getData().add(slice);
        });
        var hours = new TreeMap<String, Double>();
        records.usage().rows().forEach(r -> hours.merge(r.get(0), Long.parseLong(r.get(3)) / 60.0, Double::sum));
        var bars = new BarChart<>(new NumberAxis(), new CategoryAxis());
        bars.setTitle("Scheduled usage (hours)");
        bars.setPrefHeight(245);
        bars.setPrefWidth(400);
        bars.setLegendVisible(false);
        bars.setAnimated(false);
        var series = new XYChart.Series<Number, String>();
        hours.entrySet().stream().sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(8)
                .forEach(e -> {
                    var entry = new XYChart.Data<Number, String>(e.getValue(), e.getKey());
                    entry.nodeProperty().addListener((o, before, node) -> {
                        if (node != null) node.setStyle("-fx-bar-fill:" + w.t().accent + ";");
                    });
                    series.getData().add(entry);
                });
        bars.getData().add(series);
        var report = records.report();
        var table = w.table(report.rows(), report.columns(), Function.identity());
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.getColumns().forEach(c -> c.setPrefWidth(Math.max(115, c.getText().length() * 8.0)));
        pane.getChildren().setAll(new FlowPane(10, 10, w.metric("Reservations", bookings), w.metric("Scheduled minutes", minutes),
                        w.metric("Halls in use", hours.size())),
                new FlowPane(10, 10,
                        bookings == 0 ? w.t().card(w.t().label("Booking status", 16, Theme.ink, true), w.t().paragraph("No reservations in this period.")) : w.t().card(pie),
                        hours.isEmpty() ? w.t().card(w.t().label("Scheduled usage", 16, Theme.ink, true), w.t().paragraph("No hall usage in this period.")) : w.t().card(bars)),
                new FlowPane(8, 8, w.button("Export CSV", true, () -> w.exportReport(kind, report)),
                        w.button("Print / PDF", false, () -> print(kind, report))), table);
    }

    private void print(ReportKind kind, ReportTable report) {
        var job = PrinterJob.createPrinterJob();
        if (job == null) {
            app.notifyUser("No printer is available. You can export the report as CSV.", true);
            return;
        }
        if (!job.showPrintDialog(app.stage())) return;
        var layout = job.getJobSettings().getPageLayout();
        double height = layout.getPrintableHeight(), width = layout.getPrintableWidth();
        int fieldsPerSheet = Math.max(1, (int)(width / 88));
        int rowsPerSheet = Math.max(1, (int)((height - 85) / 37));
        for (int column = 0; column < report.columns().size(); column += fieldsPerSheet) {
            int stop = Math.min(report.columns().size(), column + fieldsPerSheet);
            for (int first = 0; first < Math.max(1, report.rows().size()); first += rowsPerSheet) {
                var sheet = new VBox(6, new Label("HallSync  |  " + kind),
                        new Label(reportFrom + " through " + reportTo + "  ·  Rows " + (first + 1) + " onwards"));
                sheet.setPrefWidth(width);
                sheet.setStyle("-fx-background-color:white;-fx-text-fill:black;-fx-font-size:10px;");
                var grid = new GridPane();
                grid.setHgap(4);
                for (int c = column; c < stop; c++) {
                    var constraints = new ColumnConstraints((width - 6 * fieldsPerSheet) / (stop - column));
                    grid.getColumnConstraints().add(constraints);
                    grid.add(printCell(report.columns().get(c), true), c-column, 0);
                }
                for (int i = first; i < Math.min(report.rows().size(), first+rowsPerSheet); i++) {
                    for (int c = column; c < stop; c++) grid.add(printCell(report.rows().get(i).get(c), false), c-column, i-first+1);
                }
                sheet.getChildren().add(grid);
                if (!job.printPage(sheet)) { job.cancelJob(); app.notifyUser("The print job could not finish.", true); return; }
            }
        }
        if (!job.endJob()) app.notifyUser("The print job could not finish.", true);
    }

    private Label printCell(String text, boolean header) {
        var cell = new Label(text);
        cell.setWrapText(true);
        cell.setMaxWidth(Double.MAX_VALUE);
        cell.setMinHeight(34);
        cell.setMaxHeight(34);
        cell.setPadding(new Insets(3));
        cell.setStyle(header ? "-fx-background-color:#e4efec;-fx-font-weight:bold;" : "-fx-border-color:#dbe3e0;");
        return cell;
    }
}
