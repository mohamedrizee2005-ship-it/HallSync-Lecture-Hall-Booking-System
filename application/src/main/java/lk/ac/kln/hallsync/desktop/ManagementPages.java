package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;
import java.util.List;

import com.google.gson.JsonObject;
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
    private String applicationSearch = "", peopleSearch = "";
    private Integer peopleDepartment;
    private ReportKind reportKind = ReportKind.BookingDetails;
    private java.time.LocalDate reportFrom = today().minusDays(30), reportTo = today().plusDays(30);

    ManagementPages(Workspace workspace) {
        w = workspace;
        app = workspace.app;
    }

    void applications() {
        w.title("ADMINISTRATION", "Account approvals", "Review student and lecturer registrations before granting access.");
        var status = choice(List.of("Pending", "Approved", "Rejected", "All statuses"), applicationFilter);
        var query = text(applicationSearch);
        query.setToolTipText("Name, email, username or staff ID");
        var output = column(10);
        w.body(row(field("Status", status), field("Search", query)));
        w.body(output);
        var source = new java.util.concurrent.atomic.AtomicReference<List<AccountApplication>>(List.of());
        Runnable render = () -> {
            applicationSearch = query.getText();
            String term = applicationSearch.strip().toLowerCase(Locale.ROOT);
            var data = source.get().stream().filter(a -> contains(term, a.fullName(), a.email(), a.username(), a.staffId(), a.department())).toList();
            var table = w.table(data, List.of("Applicant", "Username", "Department", "Role", "Submitted", "Status"),
                    a -> cells(a.fullName(), a.username(), a.department(), a.role(), a.submittedAt(), a.status()));
            table.setPlaceholder(w.t().paragraph(term.isEmpty() && applicationFilter.equals("Pending")
                    ? "No accounts are waiting for approval." : "No registrations match these filters."));
            replace(output, table, w.selection(table, "Review application", this::applicationDetails));
        };
        onText(query, () -> render.run());
        Runnable refresh = () -> {
            applicationFilter = selected(status);
            String filter = applicationFilter.equals("All statuses") ? null : applicationFilter;
            app.task(app.authenticated(() -> app.services().accountApplications.list(app.user(), filter)), records -> {
                source.set(records);
                render.run();
            });
        };
        status.addActionListener(e -> refresh.run());
        refresh.run();
    }

    private void applicationDetails(AccountApplication a) {
        var detail = column(9, w.t().badge(a.status()), w.t().paragraph(a.fullName() + "  ·  " + a.role()),
                w.t().paragraph(a.email() + "  ·  " + a.username()),
                w.t().paragraph("Department: " + Objects.toString(a.department(), "—") + "  ·  Staff ID: " + Objects.toString(a.staffId(), "—")),
                w.t().paragraph("Submitted: " + a.submittedAt()),
                w.t().paragraph("Reviewed by: " + Objects.toString(a.reviewerName(), "—")),
                w.t().paragraph("Review note: " + Objects.toString(a.reviewNote(), "—")));
        var actions = new ArrayList<JButton>();
        if (a.status().equals("Pending")) {
            actions.add(w.button("Approve", true, () -> reviewApplication(a, "Approved")));
            actions.add(w.button("Reject", false, () -> reviewApplication(a, "Rejected")));
        }
        w.details("Account application #" + a.id(), detail, actions);
    }

    private void reviewApplication(AccountApplication a, String decision) {
        boolean approve = decision.equals("Approved");
        var verified = w.t().checkBox("I independently verified the applicant’s university identity.");
        var note = area("");
        var fields = column(9, w.t().paragraph(a.fullName() + "  ·  " + a.role()));
        if (approve) append(fields, verified);
        append(fields, field(approve ? "Review note (optional)" : "Reason for rejection", note));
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
        var tabs = wrap(7, 7);
        var data = column(10);
        var group = new ButtonGroup();
        for (String name : List.of("Departments", "Buildings", "Lecture halls", "Course units", "Student groups", "Equipment types")) {
            var tab = new JToggleButton(name);
            w.t().compactButton(tab);
            group.add(tab);
            tab.setSelected(name.equals(catalogTab));
            tab.addActionListener(event -> {
                tab.setSelected(true);
                catalogTab = name;
                add.setText(ADD_LABEL.get(name));
                renderCatalog(data);
            });
            append(tabs, tab);
        }
        w.body(tabs);
        w.body(data);
        renderCatalog(data);
    }

    private void renderCatalog(JPanel data) {
        var c = w.catalog();
        replace(data);
        switch (catalogTab) {
            case "Departments" -> append(data, w.table(c.departments(), List.of("Department", "ID"), d -> cells(d.label(), d.id())));
            case "Buildings" -> append(data, w.table(c.buildings(), List.of("Building", "Code", "Location"), b -> cells(b.name(), b.code(), b.location())));
            case "Lecture halls" -> {
                var halls = w.table(c.halls(), List.of("Hall", "Building", "Capacity", "Floor", "Status"),
                        h -> cells(h.number(), h.buildingName(), h.capacity(), h.floor(), h.status()));
                append(data, halls, w.selection(halls, "Manage hall", this::manageHall));
            }
            case "Course units" -> append(data, w.table(c.courses(), List.of("Code", "Title", "Department"),
                    r -> cells(r.code(), r.title(), c.department(r.departmentId()))));
            case "Student groups" -> append(data, w.table(c.groups(), List.of("Group", "Department", "Intake", "Study year"),
                    g -> cells(g.name(), c.department(g.departmentId()), g.intakeYear(), g.studyYear())));
            case "Equipment types" -> append(data, w.table(c.facilities(), List.of("Equipment", "Description"), f -> cells(f.name(), f.description())));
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
            case "Buildings" -> column(9, field("Building code", code), field("Building name", name), field("Location", extra));
            case "Course units" -> column(9, field("Department", dept), field("Course code", code), field("Course title", name));
            case "Student groups" -> column(9, field("Department", dept), field("Group name", name), field("Intake year", intake), field("Study year", year));
            case "Equipment types" -> column(9, field("Equipment name", name), field("Description", extra));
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
        w.details("Manage " + hall.label(), column(8, w.t().badge(hall.status()),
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
        var fields = column(10, field("Building", building), field("Hall number", number),
                field("Floor (optional)", floor), field("Capacity", capacity));
        if (existing != null) append(fields, field("Status", active));
        app.edit(existing == null ? "Add lecture hall" : "Manage " + existing.label(), fields, "Save hall", () -> {
            int selected = required(building, "a building"), seats = integer(capacity, "Capacity");
            String n = number.getText(), f = floor.getText(), status = selected(active);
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
        var tabs = wrap(8, 8);
        for (String name : List.of("Hall equipment", "Maintenance blocks"))
            append(tabs, w.button(name, careTab.equals(name), () -> { careTab = name; w.reload(); }));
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
                HallBlock block = table.selected();
                w.confirm("Cancel maintenance block", "Open " + block.hallLabel() + " for reservations during this time?",
                        "Cancel block", () -> app.services().blocks.cancel(app.user(), block.id()), "Hall block cancelled.");
            });
            Runnable enableCancel = () -> cancel.setEnabled(table.selected() != null && "Active".equals(table.selected().status()));
            table.onSelect(enableCancel);
            enableCancel.run();
            w.body(cancel);
        });
    }

    private void equipmentForm(HallFacility previous) {
        var hall = lookup(w.catalog().hallChoices(), previous == null ? null : previous.hallId(), false);
        var facility = lookup(w.catalog().facilityChoices(), previous == null ? null : previous.facilityId(), false);
        var total = text(previous == null ? "1" : Integer.toString(previous.quantity()));
        var working = text(previous == null ? "1" : Integer.toString(previous.workingQuantity()));
        app.edit("Update equipment", column(9, field("Hall", hall), field("Equipment type", facility),
                field("Total quantity", total), field("Working quantity", working)), "Save equipment", () -> {
            int h = required(hall, "a hall"), f = required(facility, "an equipment type");
            int t = integer(total, "Quantity"), k = integer(working, "Working quantity");
            return () -> app.services().catalog.setEquipment(app.user(), h, f, t, k);
        }, () -> w.saved("Equipment saved."));
    }

    private void blockForm() {
        var hall = lookup(w.catalog().hallChoices(), null, false);
        var from = new DateField(today().plusDays(1));
        var to = new DateField(today().plusDays(1));
        var start = text("09:00");
        var end = text("10:00");
        var reason = area("");
        app.edit("Add hall block", column(9, field("Hall", hall),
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
        var filter = lookup(w.catalog().departments(), peopleDepartment, true);
        var query = text(peopleSearch);
        w.body(row(field("Department", filter), field("Search accounts", query)));
        var output = column(9);
        w.body(output);
        var source = new java.util.concurrent.atomic.AtomicReference<List<AccountSummary>>(List.of());
        Runnable render = () -> {
            peopleSearch = query.getText();
            String input = peopleSearch.strip().toLowerCase(Locale.ROOT);
            var table = w.table(source.get().stream().filter(a -> contains(input, a.fullName(), a.username(), a.email())).toList(),
                    List.of("Name", "Username", "Department", "Email", "Role", "Status"),
                    a -> cells(a.fullName(), a.username(), a.department(), a.email(), a.role(), a.active() ? "Active" : "Inactive"));
            replace(output, table, w.selection(table, "Manage account", this::managePerson));
        };
        onText(query, () -> render.run());
        Runnable refresh = () -> {
            Integer department = optional(filter);
            peopleDepartment = department;
            app.task(app.authenticated(() -> app.services().accounts.list(app.user(), department)), records -> {
                source.set(records);
                render.run();
            });
        };
        filter.addActionListener(e -> refresh.run());
        refresh.run();
    }

    private void provision() {
        var name = text("");
        var email = text("");
        var username = text("");
        var dept = lookup(w.catalog().departments(), null, true);
        var role = choice(List.of("Student", "Lecturer", "AdminStaff"), "Lecturer");
        var pass = new JPasswordField();
        var confirm = new JPasswordField();
        app.edit("Provision account", column(9, field("Full name", name), field("Email", email), field("Username", username),
                field("Department", dept), field("Role", role), password("Password", pass), field("Confirm password", confirm)),
                "Create account", () -> {
                    if (!DesktopApplication.matches(pass, confirm)) throw new IllegalArgumentException("The passwords do not match.");
                    var draft = new AccountDraft(optional(dept), name.getText(), email.getText(), username.getText());
                    String selected = selected(role);
                    char[] secret = pass.getPassword();
                    pass.setText("");
                    confirm.setText("");
                    return () -> {
                        try { app.services().accounts.provision(app.user(), draft, secret, selected); }
                        finally { Arrays.fill(secret, '\0'); }
                    };
                }, () -> w.saved("Account created."));
    }

    private void managePerson(AccountSummary account) {
        var role = choice(List.of("Student", "Lecturer", "AdminStaff"), account.role());
        var active = w.t().checkBox("Account is active");
        active.setSelected(account.active());
        app.edit("Manage account access", column(9, w.t().paragraph(account.fullName()), field("Role", role), active),
                "Save access", () -> {
                    String selected = selected(role);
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
        app.edit("Report a room issue", column(9, field("Lecture hall", hall), field("Category", category), field("Details", details)),
                "Send report", () -> {
                    int h = required(hall, "a hall");
                    String type = selected(category), description = details.getText();
                    return () -> app.services().issues.report(app.user(), h, type, description);
                }, () -> w.saved("Room report sent."));
    }

    private void issueDetails(RoomIssue issue) {
        var body = column(9, w.t().badge(issue.status()), w.t().paragraph(issue.hallLabel() + "  ·  " + issue.category()),
                w.t().paragraph(issue.details()), w.t().paragraph("Reported: " + issue.createdAt() + " by " + issue.reporterName()),
                w.t().paragraph("Resolution: " + Objects.toString(issue.reviewNote(), "—")));
        var actions = new ArrayList<JButton>();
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
        var actions = new ArrayList<Component>();
        actions.add(link("Campus map", value(campus, "mapUrl")));
        actions.add(link("Course materials", "https://ekel.kln.ac.lk"));
        actions.add(w.button("Photo credits", false, this::photoCredits));
        if (app.admin()) actions.add(w.button("Load university directory", true, () -> w.confirm("Load campus reference data",
                "Add missing reference rows and preserve existing halls, accounts and reservations.",
                "Load references", () -> CampusDirectory.install(app.services(), app.user()), "Campus references loaded.")));
        w.title("UNIVERSITY OF KELANIYA", "Explore Kelaniya campus.", "University reference data and teaching spaces from published sources.",
                actions.toArray(Component[]::new));
        var photo = Theme.photoCard("kelaniya-computing.jpg", w.t().label("Campus spaces & timetables", 28, "#ffffff", true), 180);
        w.body(photo);
        List<JsonObject> faculties = objects(campus, "faculties");
        var names = new ArrayList<String>();
        names.add("All faculties");
        faculties.stream().map(f -> value(f, "name")).forEach(names::add);
        var selection = choice(names, "All faculties");
        var query = text("");
        var directory = column(10);
        var buildingsAndVenues = column(12);
        w.body(row(field("Faculty", selection), field("Find department", query)));
        w.body(directory);
        Runnable render = () -> {
            String term = query.getText().strip().toLowerCase(Locale.ROOT);
            replace(directory);
            for (var faculty : faculties) {
                String name = value(faculty, "name");
                if (!selected(selection).equals("All faculties") && !selected(selection).equals(name)) continue;
                var departments = new ArrayList<String>();
                for (var department : faculty.getAsJsonArray("departments")) {
                    if (contains(term, department.getAsString(), name)) departments.add(department.getAsString());
                }
                if (departments.isEmpty()) continue;
                append(directory, w.t().card(w.t().label(name, 16, w.t().ink, true),
                        w.t().paragraph(value(faculty, "location") + "  ·  " + String.join("  /  ", departments)),
                        link("University source", value(faculty, "source"))));
            }
            if (directory.getComponentCount() == 0) append(directory, w.t().paragraph("No departments match your search."));
        };
        Runnable renderVenues = () -> {
            String name = selected(selection);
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
            replace(buildingsAndVenues,
                    w.t().label("Building codes and teaching spaces", 20, w.t().ink, true),
                    w.t().paragraph("Confirm capacity and equipment with the faculty office before enabling bookings."),
                    catalogue, w.selection(catalogue, "Building reference", b -> w.details(value(b, "name"),
                            column(9, w.t().paragraph(value(b, "location")), link("University source", value(b, "source"))), List.of())),
                    venues, w.selection(venues, "Venue details", this::venueDetails));
        };
        selection.addActionListener(e -> { render.run(); renderVenues.run(); });
        onText(query, () -> render.run());
        render.run();
        w.body(buildingsAndVenues);
        renderVenues.run();
    }

    private void venueDetails(JsonObject venue) {
        var details = column(9, w.t().paragraph(value(venue, "buildingCode") + " / " + value(venue, "number")),
                w.t().paragraph("Published seating: " + (value(venue, "capacity").isBlank() ? "Unconfirmed" : value(venue, "capacity"))),
                link("University source", value(venue, "source")));
        var actions = new ArrayList<JButton>();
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
        var credits = column(8);
        for (var photo : objects(w.campusData(), "photos")) {
            append(credits, link(value(photo, "title") + " · " + value(photo, "author") + " · " + value(photo, "license"), value(photo, "source")));
        }
        if (credits.getComponentCount() == 0) append(credits, link("Photo sources and licenses",
                "https://github.com/mohamedrizee2005-ship-it/HallSync-Lecture-Hall-Booking-System/blob/main/PHOTO_CREDITS.md"));
        w.details("Campus photography", credits, List.of());
    }

    private JButton link(String label, String url) {
        var link = w.t().link(label, () -> app.openLink(url));
        link.setEnabled(url.startsWith("https://"));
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
        var from = new DateField(reportFrom);
        var to = new DateField(reportTo);
        var kind = choice(List.of(ReportKind.values()), reportKind);
        var result = column(12);
        Runnable load = () -> {
            try {
                reportFrom = date(from);
                reportTo = date(to);
                reportKind = selected(kind);
                app.task(app.authenticated(() -> {
                    var service = app.services().reports;
                    var actor = app.user();
                    return new ReportData(service.load(actor, reportKind, reportFrom, reportTo),
                            service.load(actor, ReportKind.StatusTotals, reportFrom, reportTo),
                            service.load(actor, ReportKind.HallUsage, reportFrom, reportTo));
                }), records -> drawReport(result, records, reportKind));
            } catch (IllegalArgumentException ex) { app.notifyUser(ex.getMessage(), true); }
        };
        w.body(w.t().card(wrap(8, 8, field("From", from), field("To", to), field("Report", kind),
                w.button("Apply range", true, load))));
        w.body(result);
        load.run();
    }

    private record ReportData(ReportTable report, ReportTable totals, ReportTable usage) { }

    private void drawReport(JPanel pane, ReportData records, ReportKind kind) {
        var bookings = records.totals().rows().stream().mapToLong(r -> Long.parseLong(r.get(1))).sum();
        var minutes = records.usage().rows().stream().mapToLong(r -> Long.parseLong(r.get(3))).sum();
        var pie = new ReportChart(w.t(), "Booking status", records.totals().rows().stream()
                .map(r -> new ReportChart.Point(r.get(0), Long.parseLong(r.get(1)))).toList(), true);
        var hours = new TreeMap<String, Double>();
        records.usage().rows().forEach(r -> hours.merge(r.get(0), Long.parseLong(r.get(3)) / 60.0, Double::sum));
        var bars = new ReportChart(w.t(), "Scheduled usage (hours)", hours.entrySet().stream()
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed()).limit(8)
                .map(e -> new ReportChart.Point(e.getKey(), e.getValue())).toList(), false);
        int chartHeight = Math.max(pie.getPreferredSize().height, bars.getPreferredSize().height);
        pie.setPreferredSize(new Dimension(pie.getPreferredSize().width, chartHeight));
        bars.setPreferredSize(new Dimension(bars.getPreferredSize().width, chartHeight));
        var report = records.report();
        var table = w.table(report.rows(), report.columns(), Function.identity());
        table.wideColumns();
        replace(pane, wrap(10, 10, w.metric("Reservations", bookings), w.metric("Scheduled minutes", minutes),
                        w.metric("Halls in use", hours.size())),
                wrap(10, 10,
                        bookings == 0 ? w.t().card(w.t().label("Booking status", 16, w.t().ink, true), w.t().paragraph("No reservations in this period.")) : w.t().card(pie),
                        hours.isEmpty() ? w.t().card(w.t().label("Scheduled usage", 16, w.t().ink, true), w.t().paragraph("No hall usage in this period.")) : w.t().card(bars)),
                wrap(8, 8, w.button("Export CSV", true, () -> w.exportReport(kind, report)),
                        w.button("Print / PDF", false, () -> print(kind, report))), table);
    }

    private void print(ReportKind kind, ReportTable report) {
        var job = java.awt.print.PrinterJob.getPrinterJob();
        if (job.getPrintService() == null) {
            app.notifyUser("No printer is available. You can export the report as CSV.", true);
            return;
        }
        job.setJobName("HallSync — " + kind);
        job.setPrintable(new ReportPrint("HallSync  |  " + kind, reportFrom + " through " + reportTo, report));
        if (job.printDialog()) app.task(app.authenticated(() -> { job.print(); return null; }),
                ignored -> app.notifyUser("Report sent to the printer.", false));
    }
}
