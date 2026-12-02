package lk.ac.kln.hallsync.desktop;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.input.KeyCode;
import javafx.scene.input.MouseButton;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import lk.ac.kln.hallsync.model.*;
import lk.ac.kln.hallsync.service.BookingService;
import lk.ac.kln.hallsync.service.CalendarExporter;
import lk.ac.kln.hallsync.service.CsvExporter;
import lk.ac.kln.hallsync.CampusDirectory;

import java.nio.file.Files;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.function.Function;

import static lk.ac.kln.hallsync.desktop.Forms.*;

final class Workspace {
    private static final String TOMORROW_MORNING = "09:00";
    private static final String TOMORROW_END = "10:00";
    private static final List<String> COMMON = List.of("Overview", "Find a hall", "My bookings", "Schedule", "Kelaniya campus", "Room reports");
    private static final List<String> ADMIN = List.of("Booking approvals", "Account approvals", "Campus manager", "Hall care", "People", "Reports");
    private static final String GRID_ICON = "M3 3h6v6H3z M13 3h6v6h-6z M3 13h6v6H3z M13 13h6v6h-6z";
    private static final Map<String,String> ICONS = Map.ofEntries(
            Map.entry("Find a hall","M14 14l6 6 M16 10a6 6 0 1 1-12 0a6 6 0 0 1 12 0"),
            Map.entry("Schedule","M3 5h17v15H3z M7 2v6 M16 2v6 M3 10h17"),
            Map.entry("My bookings","M4 3h15v16H4z M8 7h7 M8 11h7 M8 15h5"),
            Map.entry("Kelaniya campus","M11 21s7-7 7-12a7 7 0 1 0-14 0c0 5 7 12 7 12 M11 6a3 3 0 1 0 0 6a3 3 0 1 0 0-6"),
            Map.entry("Booking approvals","M4 11l5 5L19 5"),
            Map.entry("Account approvals","M11 2l8 4v5c0 6-8 10-8 10s-8-4-8-10V6z M7 11l3 3 5-6"),
            Map.entry("Campus manager","M3 19h17 M5 19V8l6-5 7 5v11 M9 19v-6h4v6"),
            Map.entry("Hall care","M4 19l9-9 M12 5l3 3 4-4c2 6-1 9-6 8L6 20z"),
            Map.entry("People","M3 20v-3a4 4 0 0 1 4-4h8a4 4 0 0 1 4 4v3 M15 6a4 4 0 1 1-8 0a4 4 0 1 1 8 0"),
            Map.entry("Reports","M4 20V11 M10 20V7 M16 20V3 M2 20h19"),
            Map.entry("Room reports","M11 3a8 8 0 1 0 0 16a8 8 0 1 0 0-16 M11 7v1 M11 10v5")
    );
    final DesktopApplication app;
    private final ManagementPages management;
    private final com.google.gson.JsonObject campusData = CampusDirectory.data();
    private VBox content;
    private String current = "Overview";
    private LocalDate scheduleDate = today();
    private String scheduleScope = "Campus schedule";
    private String scheduleCourse = "All courses";
    private String bookingFilter = "All statuses";
    private LocalDate availableDate = today().plusDays(1);
    private String availableStart = TOMORROW_MORNING, availableEnd = TOMORROW_END, attendance = "30";
    private List<LectureHall> availability;
    private Catalog catalog;

    record Catalog(List<LookupOption> departments, List<Building> buildings, List<LectureHall> halls,
                   List<CourseUnit> courses, List<StudentGroup> groups, List<Facility> facilities,
                   List<HallFacility> equipment) {
        List<LookupOption> buildingChoices() { return buildings.stream().map(Building::option).toList(); }
        List<LookupOption> hallChoices() { return halls.stream().filter(h -> !h.buildingCode().equals("HS-DEMO")).map(LectureHall::option).toList(); }
        List<LookupOption> facilityChoices() { return facilities.stream().map(Facility::option).toList(); }
        String department(int id) { return departments.stream().filter(d -> d.id() == id).map(LookupOption::label).findFirst().orElse(""); }
    }

    Workspace(DesktopApplication app) {
        this.app = app;
        management = new ManagementPages(this);
    }

    Theme t() { return app.theme(); }
    Catalog catalog() { return catalog; }
    com.google.gson.JsonObject campusData() { return campusData; }
    static LocalDate today() { return LocalDate.now(BookingService.ZONE); }
    static LocalDateTime now() { return LocalDateTime.now(BookingService.ZONE); }

    Catalog readCatalog() throws Exception {
        var service = app.services().catalog;
        return new Catalog(app.departments(), service.buildings(), service.halls(), service.courses(),
                service.groups(), service.facilities(), service.equipment());
    }

    void open(String page) {
        current = page;
        if (page.equals("Booking approvals")) bookingFilter = "Pending";
        if (page.equals("My bookings")) bookingFilter = "All statuses";
        if (page.equals("Find a hall")) availability = null;
        redraw();
    }

    void redraw() {
        if (ADMIN.contains(current) && !app.admin() || current.equals("My bookings") && !app.canRequest()) current = "Overview";
        content = new VBox(17);
        content.setPadding(new Insets(26));
        var body = app.scroll(content);
        VBox.setVgrow(body, Priority.ALWAYS);
        var user = app.user();
        String role = app.admin() ? "Administrator" : user.getRole();
        var name = t().label(user.getUsername(), 13, Theme.ink, true);
        name.setMaxWidth(155);
        name.setMinWidth(28);
        name.setTooltip(new Tooltip(user.getUsername()));
        var spring = new Region();
        HBox.setHgrow(spring, Priority.ALWAYS);
        var side = sidebar();
        var compact = app.stage().widthProperty().lessThan(980);
        side.visibleProperty().bind(compact.not());
        side.managedProperty().bind(side.visibleProperty());
        var menu = new MenuButton("Menu");
        menu.setAccessibleText("Workspace menu");
        menu.setMinHeight(35);
        menu.visibleProperty().bind(compact);
        menu.managedProperty().bind(compact);
        for (String page : COMMON) if (!page.equals("My bookings") || app.canRequest()) addMenuPage(menu, page);
        if (app.admin()) {
            menu.getItems().add(new SeparatorMenuItem());
            ADMIN.forEach(page -> addMenuPage(menu, page));
        }
        var signOut = new MenuItem("Sign out");
        signOut.setOnAction(e -> app.logout());
        menu.getItems().addAll(new SeparatorMenuItem(), signOut);
        var identity = t().label("University of Kelaniya", 14, Theme.ink, true);
        var header = row(menu, identity, spring, name, t().badge(role), app.themeButton());
        header.setPadding(new Insets(10, 18, 10, 18));
        header.setStyle("-fx-background-color:-hs-surface;-fx-border-color:transparent transparent -hs-line transparent;");
        var shell = new BorderPane(new VBox(header, body));
        shell.setLeft(side);
        app.show(shell);
        reload();
    }

    private void addMenuPage(MenuButton menu, String page) {
        var item = new MenuItem(page);
        item.setOnAction(e -> open(page));
        menu.getItems().add(item);
    }

    private Node sidebar() {
        var nav = new VBox(5);
        nav.setPadding(new Insets(19, 12, 16, 12));
        String background = "-fx-background:" + t().nav + ";-fx-background-color:" + t().nav + ";";
        nav.setStyle(background);
        var identity = row(Theme.mark(), new VBox(2, t().label("HallSync", 23, "#ffffff", true),
                t().label("University of Kelaniya", 11, "#b8d3cb", false)));
        identity.setPadding(new Insets(0, 10, 12, 10));
        nav.getChildren().addAll(identity, navHeading("Workspace"));
        for (String name : COMMON) if (!name.equals("My bookings") || app.canRequest()) nav.getChildren().add(navButton(name));
        if (app.admin()) {
            nav.getChildren().add(navHeading("Administration"));
            for (String name : ADMIN) nav.getChildren().add(navButton(name));
        }
        var spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        nav.getChildren().addAll(spacer, new Separator());
        nav.getChildren().add(t().nav("Sign out", Theme.icon("M8 4H4v15h4 M8 11h12 M15 6l5 5-5 5", "#b4d9ce"), false, app::logout));
        var scroll = app.scroll(nav);
        scroll.setPrefWidth(221);
        scroll.setFitToHeight(true);
        scroll.setStyle(background);
        return scroll;
    }

    private Label navHeading(String text) {
        var heading = t().label(text.toUpperCase(Locale.ROOT), 10, "#b7cdc4", true);
        heading.setPadding(new Insets(10, 12, 3, 12));
        return heading;
    }

    private Button navButton(String name) {
        return t().nav(name, Theme.icon(ICONS.getOrDefault(name, GRID_ICON), "#9bcebc"),
                name.equals(current), () -> open(name));
    }

    void refreshWhenIdle() {
        if (List.of("Overview", "Booking approvals", "Account approvals").contains(current)
                && !(app.stage().getScene().getFocusOwner() instanceof TextInputControl)) reload();
    }

    void reload() {
        if (current.equals("Find a hall")) availability = null;
        var progress = new ProgressIndicator();
        progress.setMaxSize(24, 24);
        content.getChildren().setAll(row(progress, t().paragraph("Loading " + current.toLowerCase(Locale.ROOT) + "…")));
        app.task(app.authenticated(this::readCatalog), data -> {
            catalog = data;
            content.getChildren().clear();
            switch (current) {
                case "Overview" -> overview();
                case "Find a hall" -> spaces();
                case "My bookings" -> bookings(false);
                case "Booking approvals" -> bookings(true);
                case "Schedule" -> schedule();
                case "Kelaniya campus" -> management.campus();
                case "Room reports" -> management.issues();
                case "Account approvals" -> management.applications();
                case "Campus manager" -> management.catalogPage();
                case "Hall care" -> management.care();
                case "People" -> management.people();
                case "Reports" -> management.reports();
                default -> throw new IllegalStateException("Page unavailable.");
            }
        });
    }

    void title(String label, String heading, String description, Node... actions) {
        var summary = new VBox(4, t().eyebrow(label), t().title(heading), t().paragraph(description));
        HBox.setHgrow(summary, Priority.ALWAYS);
        summary.setMinWidth(0);
        var refresh = button("Refresh", false, this::reload);
        refresh.setMinWidth(Region.USE_PREF_SIZE);
        var headingRow = row(summary, refresh);
        headingRow.setAlignment(Pos.TOP_LEFT);
        if (actions.length == 0) body(headingRow);
        else body(new VBox(12, headingRow, new FlowPane(8, 8, actions)));
    }

    void body(Node node) { content.getChildren().add(node); }
    Button button(String text, boolean primary, Runnable action) { return t().button(text, primary, action); }
    void saved(String message) { reload(); app.notifyUser(message, false); }

    void confirm(String heading, String detail, String accept, DesktopApplication.Change action, String success) {
        app.edit(heading, new VBox(t().paragraph(detail)), accept, () -> action, () -> saved(success));
    }

    private void overview() {
        int hour = now().getHour();
        String greeting = hour < 12 ? "morning" : hour < 17 ? "afternoon" : "evening";
        String role = app.admin() ? "Administrator" : app.user().getRole();
        var greetingLine = t().label("Good " + greeting + ", " + app.user().getUsername(), 32, "#ffffff", false);
        greetingLine.setFont(javafx.scene.text.Font.font(Theme.serif(), 32));
        greetingLine.setMinWidth(0);
        greetingLine.setTooltip(new Tooltip(app.user().getUsername()));
        var date = today().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH));
        var context = t().label(role + " workspace  ·  " + date, 13, "#ece1c3", true);
        Button primary = app.admin() ? button("Review booking requests", true, () -> open("Booking approvals"))
                : app.canRequest() ? button("New booking", true, () -> bookingForm(null, null, List.of()))
                : button("Find a hall", true, () -> open("Find a hall"));
        var shortcuts = new FlowPane(8, 8, primary, button("View schedule", false, () -> open("Schedule")));
        var intro = new VBox(12, context, greetingLine, shortcuts);
        intro.setAlignment(Pos.CENTER_LEFT);
        intro.setPadding(new Insets(23, 26, 23, 26));
        var hero = Theme.photoCard("kelaniya-computing.jpg", intro);
        hero.setMinHeight(156);
        body(hero);
        var section = new VBox(12);
        body(section);
        app.task(app.authenticated(() -> {
            var bookingService = app.services().bookings;
            var records = app.admin() ? bookingService.all(app.user())
                    : app.canRequest() ? bookingService.mine(app.user()) : List.<Booking>of();
            var campusToday = bookingService.schedule(app.user(), today(), today());
            long weekCount = app.canRequest() ? 0 : bookingService.schedule(app.user(), today().with(
                            TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
                    today().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))).size();
            var agenda = app.canRequest() && !app.admin()
                    ? records.stream().filter(b -> b.status() == BookingStatus.Approved && !b.date().isBefore(today()))
                        .sorted(Comparator.comparing(Booking::date).thenComparing(Booking::start)).limit(3)
                        .map(Workspace::scheduleEntry).toList()
                    : campusToday.stream().limit(3).toList();
            return new OverviewData(records, agenda, campusToday.size(), weekCount);
        }), result -> {
            var stats = new FlowPane(12, 12);
            long pending = result.bookings().stream().filter(b -> b.status() == BookingStatus.Pending).count();
            stats.getChildren().addAll(metric("Active halls", activeHalls().size()),
                    metric("Scheduled today", result.todayCount()),
                    app.canRequest() ? metric("Awaiting approval", pending) : metric("This week", result.weekCount()),
                    metric("Total seating", activeHalls().stream().mapToInt(LectureHall::capacity).sum()));
            var spaces = new FlowPane(12, 12);
            activeHalls().stream().limit(3).map(h -> hallCard(h, false)).forEach(spaces.getChildren()::add);
            var agendaTable = table(result.agenda(), List.of("Hall", "Course", "Date", "Starts", "Ends", "Type"),
                    e -> cells(e.hallLabel(), e.courseCode(), e.date(), e.start(), e.end(), e.type()));
            agendaTable.setPlaceholder(t().paragraph(app.canRequest() && !app.admin()
                    ? "Your upcoming approved sessions will appear here." : "There are no published sessions today."));
            if (spaces.getChildren().isEmpty()) spaces.getChildren().add(t().paragraph(app.admin()
                    ? "Add an active lecture hall in Campus manager to list it here." : "No active teaching spaces are listed yet."));
            section.getChildren().setAll(stats, t().label("On the agenda", 20, Theme.ink, true), agendaTable,
                    t().label("Campus spaces", 20, Theme.ink, true), spaces,
                    button("Browse all halls", false, () -> open("Find a hall")));
        });
    }

    private record OverviewData(List<Booking> bookings, List<ScheduleEntry> agenda, long todayCount, long weekCount) { }

    VBox metric(String name, long value) {
        var card = t().card(t().eyebrow(name.toUpperCase(Locale.ROOT)), t().title(Long.toString(value)));
        card.setMinWidth(152);
        card.setPrefWidth(174);
        return card;
    }

    private List<LectureHall> activeHalls() {
        return catalog.halls().stream().filter(h -> h.status().equals("Active") && !h.buildingCode().equals("HS-DEMO")).toList();
    }

    private void spaces() {
        title("CAMPUS SPACES", "Find a hall", "Choose a date, time and number of seats to check availability.");
        var date = new DatePicker(availableDate);
        var start = text(availableStart);
        var end = text(availableEnd);
        var seats = text(attendance);
        var term = text("");
        term.setPromptText("Hall or building");
        var building = lookup(catalog.buildingChoices(), null, true);
        var facility = lookup(catalog.facilityChoices(), null, true);
        building.setPromptText("All buildings");
        facility.setPromptText("Any equipment");
        var faculties = new ArrayList<String>();
        faculties.add("All faculties");
        for (var item : campusData.getAsJsonArray("faculties")) faculties.add(item.getAsJsonObject().get("name").getAsString());
        var faculty = choice(faculties, "All faculties");
        var resultsHeading = t().label("", 20, Theme.ink, true);
        var resultsHint = t().paragraph("");
        var results = new FlowPane(12, 12);
        results.prefWrapLengthProperty().bind(content.widthProperty().subtract(54));
        Runnable render = () -> {
            String query = term.getText().strip().toLowerCase(Locale.ROOT);
            var buildingCodes = catalog.buildings().stream().filter(b -> Objects.equals(b.id(), optional(building)))
                    .map(Building::code).toList();
            Integer equipment = optional(facility);
            String selectedFaculty = faculty.getValue();
            var allowedBuildings = new HashSet<String>();
            if (!"All faculties".equals(selectedFaculty)) {
                String facultyId = null;
                for (var item : campusData.getAsJsonArray("faculties")) {
                    var f = item.getAsJsonObject();
                    if (f.get("name").getAsString().equals(selectedFaculty)) facultyId = f.get("id").getAsString();
                }
                for (var item : campusData.getAsJsonArray("buildings")) {
                    var b = item.getAsJsonObject();
                    if (Objects.equals(b.get("faculty").getAsString(), facultyId)) allowedBuildings.add(b.get("code").getAsString());
                }
            }
            results.getChildren().clear();
            for (var hall : availability == null ? activeHalls() : availability) {
                if (hall.buildingCode().equals("HS-DEMO")) continue;
                if (!contains(query, hall.label(), hall.buildingName())) continue;
                if (optional(building) != null && !buildingCodes.contains(hall.buildingCode())) continue;
                if (!"All faculties".equals(selectedFaculty) && !allowedBuildings.contains(hall.buildingCode())) continue;
                if (equipment != null && catalog.equipment().stream().noneMatch(e ->
                        e.hallId() == hall.id() && e.facilityId() == equipment && e.workingQuantity() > 0)) continue;
                results.getChildren().add(hallCard(hall, availability != null));
            }
            int count = results.getChildren().size();
            String noun = count == 1 ? "hall" : "halls";
            resultsHeading.setText(count + (availability == null ? " active " : " available ") + noun);
            resultsHint.setText(availability == null ? "Check availability to see which halls are free for your time."
                    : availableDate.format(DateTimeFormatter.ofPattern("EEE, d MMM uuuu", Locale.ENGLISH))
                    + "  ·  " + availableStart + "–" + availableEnd + "  ·  " + attendance + " attendees  ·  Sri Lanka time");
            if (count == 0) results.getChildren().add(t().card(t().label("No matching halls", 16, Theme.ink, true),
                    t().paragraph(availability == null ? "Clear a building, faculty or equipment filter to see more halls."
                            : "Try a different time, attendance or equipment filter.")));
        };
        var search = button("Check availability", true, () -> {
            try {
                LocalDate chosen = date(date);
                LocalTime begins = time(start), ends = time(end);
                int size = integer(seats, "Attendance");
                app.task(app.authenticated(() -> app.services().catalog.available(app.user(), chosen, begins, ends, size)), matches -> {
                    availableDate = chosen;
                    availableStart = start.getText();
                    availableEnd = end.getText();
                    attendance = seats.getText();
                    availability = matches;
                    render.run();
                });
            } catch (IllegalArgumentException e) { app.notifyUser(e.getMessage(), true); }
        });
        var clear = button("Clear filters", false, () -> {
            availability = null;
            date.setValue(today().plusDays(1));
            start.setText(TOMORROW_MORNING);
            end.setText(TOMORROW_END);
            seats.setText("30");
            availableDate = date.getValue();
            availableStart = start.getText();
            availableEnd = end.getText();
            attendance = seats.getText();
            term.clear();
            building.setValue(null);
            facility.setValue(null);
            faculty.setValue("All faculties");
            render.run();
        });
        javafx.beans.value.ChangeListener<Object> slotChanged = (obs, old, value) -> {
            availableDate = date.getEditor().getText().isBlank() ? null : date.getValue();
            availableStart = start.getText();
            availableEnd = end.getText();
            attendance = seats.getText();
            if (availability != null) {
                availability = null;
                render.run();
            }
        };
        date.valueProperty().addListener(slotChanged);
        date.getEditor().textProperty().addListener(slotChanged);
        start.textProperty().addListener(slotChanged);
        end.textProperty().addListener(slotChanged);
        seats.textProperty().addListener(slotChanged);
        term.textProperty().addListener((x, y, z) -> render.run());
        building.setOnAction(e -> render.run());
        facility.setOnAction(e -> render.run());
        faculty.setOnAction(e -> render.run());
        body(t().card(new FlowPane(9, 9, field("Date", date), field("Start (HH:mm)", start), field("End (HH:mm)", end),
                        field("Attendance", seats)), new FlowPane(9, 9, field("Search", term), field("Building", building),
                        field("Faculty", faculty), field("Working equipment", facility)), row(search, clear)));
        body(new VBox(4, resultsHeading, resultsHint));
        body(results);
        render.run();
    }

    private Node hallCard(LectureHall hall, boolean slotChecked) {
        var title = t().label(hall.label(), 18, "#ffffff", true);
        title.setTooltip(new Tooltip(hall.label()));
        StackPane.setAlignment(title, Pos.BOTTOM_LEFT);
        StackPane.setMargin(title, new Insets(11));
        var cover = Theme.photoCard(hallPhoto(hall), title);
        cover.setMinHeight(83);
        var building = t().label(hall.buildingName(), 14, Theme.ink, true);
        building.setTooltip(new Tooltip(hall.buildingName()));
        var details = t().paragraph(hall.capacity() + " seats" + (hall.floor() == null ? "" : "  ·  Floor " + hall.floor()));
        var actions = new FlowPane(6, 6);
        boolean quickBook = slotChecked && app.canRequest();
        actions.getChildren().add(button("View space", !quickBook, () -> openHall(hall)));
        if (quickBook) actions.getChildren().add(button("Book this space", true, () -> bookingForm(hall.id(), null, List.of())));
        var card = t().card(cover, building, row(t().badge(slotChecked ? "Available" : hall.status()), details), actions);
        card.setPrefWidth(268);
        return card;
    }

    private String hallPhoto(LectureHall hall) {
        for (var item : campusData.getAsJsonArray("buildings")) {
            var b = item.getAsJsonObject();
            if (hall.buildingCode().equals(b.get("code").getAsString()) && "science".equals(b.get("faculty").getAsString())) {
                return "kelaniya-science.jpg";
            }
        }
        return "kelaniya-campus.jpg";
    }

    void openHall(LectureHall hall) {
        var photo = Theme.photoCard(hallPhoto(hall), t().label(hall.label(), 24, "#ffffff", true));
        photo.setMinHeight(140);
        var detail = new VBox(10, photo, t().paragraph(hall.buildingName() + "  ·  " + hall.capacity() + " seats"),
                t().badge(hall.status()), table(catalog.equipment().stream().filter(e -> e.hallId() == hall.id()).toList(),
                        List.of("Equipment", "Total", "Working"), e -> cells(e.facilityName(), e.quantity(), e.workingQuantity())));
        for (var venue : ManagementPages.objects(campusData, "venues")) {
            if (hall.buildingCode().equals(ManagementPages.value(venue, "buildingCode"))
                    && hall.number().equalsIgnoreCase(ManagementPages.value(venue, "number"))) {
                String source = ManagementPages.value(venue, "source");
                if (source.startsWith("https://")) {
                    var link = new Hyperlink("Published university venue details");
                    link.setOnAction(e -> app.getHostServices().showDocument(source));
                    detail.getChildren().add(link);
                }
            }
        }
        var actions = new ArrayList<Button>();
        if (app.canRequest()) actions.add(button("Book this space", true, () -> bookingForm(hall.id(), null, List.of())));
        actions.add(button("Report a room issue", false, () -> management.issueForm(hall.id())));
        details("Explore " + hall.label(), detail, actions);
    }

    private void bookings(boolean approvals) {
        title(approvals ? "ADMINISTRATION" : "YOUR RESERVATIONS",
                approvals ? "Booking approvals." : "My bookings.",
                approvals ? "Review requests and keep the campus schedule in sync."
                        : "Track your requests, approvals and scheduled visits.",
                !approvals && app.canRequest() ? button("New booking", true, () -> bookingForm(null, null, List.of()))
                        : button("Find a hall", false, () -> open("Find a hall")));
        var status = choice(List.of("All statuses", "Pending", "Approved", "Rejected", "Cancelled", "Completed"), bookingFilter);
        var term = text("");
        term.setPromptText("Hall, purpose, requester");
        body(row(field("Status", status), field("Search bookings", term)));
        var list = new VBox(10);
        body(list);
        app.task(app.authenticated(() -> approvals ? app.services().bookings.all(app.user()) : app.services().bookings.mine(app.user())), records -> {
            Runnable render = () -> {
                bookingFilter = status.getValue();
                String query = term.getText().strip().toLowerCase(Locale.ROOT);
                var filtered = records.stream().filter(b -> bookingFilter.equals("All statuses") || b.status().name().equals(bookingFilter))
                        .filter(b -> contains(query, b.hallLabel(), b.purpose(), b.requesterName(), b.courseCode())).toList();
                var table = table(filtered, List.of("ID", "Space", "Date", "Start", "End", "Purpose", "Status"),
                        b -> cells(b.id(), b.hallLabel(), b.date(), b.start(), b.end(), b.purpose(), b.status()));
                list.getChildren().setAll(table, selection(table, "Booking details", b -> bookingDetails(b, approvals)));
            };
            status.setOnAction(e -> render.run());
            term.textProperty().addListener((a, b, c) -> render.run());
            render.run();
        });
    }

    private void bookingDetails(Booking booking, boolean approvals) {
        boolean owner = app.user().getAccountId() == booking.requesterId();
        boolean future = LocalDateTime.of(booking.date(), booking.start()).isAfter(now());
        boolean pending = booking.status() == BookingStatus.Pending;
        boolean approved = booking.status() == BookingStatus.Approved;
        var info = new VBox(10, t().badge(booking.status().name()), t().paragraph(booking.purpose()),
                t().paragraph(booking.hallLabel() + "  ·  " + booking.date() + "  ·  " + booking.start() + "–" + booking.end()),
                t().paragraph("Requested by " + booking.requesterName() + "  ·  Attendance " + booking.attendance()),
                t().paragraph("Type: " + booking.type() + "  ·  Course: " + Objects.toString(booking.courseCode(), "—")),
                t().paragraph("Requested: " + booking.requestedAt()),
                t().paragraph("Reviewer: " + Objects.toString(booking.reviewerName(), "—")
                        + "  ·  Decision: " + Objects.toString(booking.decision(), "—")),
                t().paragraph("Review: " + Objects.toString(booking.reviewNote(), "—")));
        var actions = new ArrayList<Button>();
        if (owner && pending && future) actions.add(button("Edit request", true, () ->
                app.task(app.authenticated(() -> app.services().bookings.groupsForEdit(app.user(), booking.id())),
                        groups -> bookingForm(booking.hallId(), booking, groups))));
        if (approvals && !owner && pending && future) {
            actions.add(button("Approve", true, () -> review(booking, "Approved")));
        }
        if (approvals && !owner && pending) actions.add(button("Reject", false, () -> review(booking, "Rejected")));
        if ((owner || app.admin()) && future && (pending || approved)) actions.add(button("Cancel booking", false, () ->
                confirm("Cancel booking", "Cancel booking #" + booking.id() + "? Its history will be kept.", "Cancel booking",
                        () -> app.services().bookings.cancel(app.user(), booking.id()), "Booking cancelled.")));
        if (approvals && approved && !LocalDateTime.of(booking.date(), booking.end()).isAfter(now())) {
            actions.add(button("Mark completed", true, () -> confirm("Complete booking", "Mark this ended session as completed?",
                    "Complete", () -> app.services().bookings.complete(app.user(), booking.id()), "Booking completed.")));
        }
        details("Booking #" + booking.id(), info, actions);
    }

    private void review(Booking booking, String decision) {
        var note = area("");
        app.edit(decision.equals("Approved") ? "Approve booking" : "Reject booking",
                field("Review note", note), decision.equals("Approved") ? "Approve" : "Reject", () -> {
                    String value = note.getText();
                    return () -> app.services().bookings.review(app.user(), booking.id(), decision, value);
                }, () -> saved("Booking " + decision.toLowerCase(Locale.ROOT) + "."));
    }

    private void bookingForm(Integer hallId, Booking old, List<Integer> oldGroups) {
        new BookingWizard(this, hallId, old, oldGroups, availableDate, availableStart, availableEnd, attendance).show();
    }

    private void schedule() {
        LocalDate monday = scheduleDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate sunday = monday.plusDays(6);
        title("CAMPUS TIMETABLE", "Schedule", "Choose a day to view published sessions. All times are in Sri Lanka time.");
        var date = new DatePicker(scheduleDate);
        var scope = choice(app.canRequest() ? List.of("Campus schedule", "My approved bookings")
                : List.of("Campus schedule"), scheduleScope);
        var courses = new ArrayList<String>();
        courses.add("All courses");
        catalog.courses().stream().map(CourseUnit::code).forEach(courses::add);
        var course = choice(courses, scheduleCourse);
        var week = new FlowPane(7, 7);
        for (int day = 0; day < 7; day++) {
            LocalDate selected = monday.plusDays(day);
            week.getChildren().add(button(selected.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)), selected.equals(scheduleDate), () -> {
                scheduleDate = selected;
                reload();
            }));
        }
        body(t().card(new FlowPane(9, 9, button("Previous week", false, () -> shiftWeek(-1)),
                field("Day", date), button("Next week", false, () -> shiftWeek(1)),
                field("Schedule", scope), field("Course", course)), week));
        var results = new VBox(10);
        body(results);
        date.setOnAction(e -> { if (date.getValue() != null) { scheduleDate = date.getValue(); reload(); } });
        scope.setOnAction(e -> { scheduleScope = scope.getValue(); reload(); });
        course.setOnAction(e -> { scheduleCourse = course.getValue(); reload(); });
        app.task(app.authenticated(() -> {
            var bookings = app.services().bookings;
            var events = scheduleScope.equals("My approved bookings")
                    ? bookings.mine(app.user()).stream().filter(b -> b.status() == BookingStatus.Approved || b.status() == BookingStatus.Completed)
                        .filter(b -> !b.date().isBefore(monday) && !b.date().isAfter(sunday)).map(Workspace::scheduleEntry).toList()
                    : bookings.schedule(app.user(), monday, sunday);
            return events.stream().filter(e -> scheduleCourse.equals("All courses") || scheduleCourse.equals(e.courseCode())).toList();
        }), events -> {
            results.getChildren().setAll(t().label(scheduleDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)), 20, t().ink, true),
                    table(events.stream().filter(b -> b.date().equals(scheduleDate)).sorted(Comparator.comparing(ScheduleEntry::start)).toList(),
                            List.of("Hall", "Course", "Starts", "Ends", "Type", "Status"),
                            e -> cells(e.hallLabel(), e.courseCode(), e.start(), e.end(), e.type(), e.status())),
                    button("Export week (.ics)", false, () -> saveFile("Save calendar", "HallSync_Schedule.ics", "*.ics",
                            path -> Files.writeString(path, CalendarExporter.export(events)))));
        });
    }

    private void shiftWeek(int weeks) { scheduleDate = scheduleDate.plusWeeks(weeks); reload(); }

    private static ScheduleEntry scheduleEntry(Booking b) {
        return new ScheduleEntry(b.id(), b.hallLabel(), b.courseCode(), b.date(), b.start(), b.end(), b.type().name(), b.status().name());
    }

    void exportReport(ReportKind kind, ReportTable report) {
        saveFile("Save report", "HallSync_" + kind.name() + ".csv", "*.csv", path -> CsvExporter.write(path, report));
    }

    @FunctionalInterface interface FileWriter { void write(java.nio.file.Path path) throws Exception; }
    void saveFile(String title, String name, String suffix, FileWriter writer) {
        var chooser = new FileChooser();
        chooser.setTitle(title);
        chooser.setInitialFileName(name);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(suffix.substring(2).toUpperCase(Locale.ROOT), suffix));
        var file = chooser.showSaveDialog(app.stage());
        if (file != null) app.task(app.authenticated(() -> { writer.write(file.toPath()); return null; }),
                ignored -> app.notifyUser("Saved " + file.getName(), false));
    }

    void details(String title, VBox body, List<Button> actions) {
        var dialog = new Dialog<Void>();
        dialog.initOwner(app.stage());
        dialog.setTitle(title);
        var close = ButtonType.CLOSE;
        dialog.getDialogPane().getButtonTypes().add(close);
        t().root(dialog.getDialogPane());
        var row = new FlowPane(9, 9);
        row.getChildren().addAll(actions);
        for (Button action : actions) {
            var original = action.getOnAction();
            action.setOnAction(e -> { dialog.close(); original.handle(e); });
        }
        var panel = new VBox(12, t().title(title), body, row);
        panel.setPadding(new Insets(12));
        var scroll = app.scroll(panel);
        scroll.setPrefViewportWidth(620);
        scroll.setPrefViewportHeight(Math.min(510, app.stage().getHeight() - 140));
        dialog.getDialogPane().setContent(scroll);
        dialog.show();
    }

    static boolean contains(String query, Object... values) {
        if (query.isEmpty()) return true;
        return Arrays.stream(values).map(v -> Objects.toString(v, "").toLowerCase(Locale.ROOT)).anyMatch(v -> v.contains(query));
    }

    static List<String> cells(Object... values) {
        return Arrays.stream(values).map(v -> Objects.toString(v, "—")).toList();
    }

    <T> TableView<T> table(List<T> values, List<String> headers, Function<T, List<String>> cells) {
        var table = new TableView<>(FXCollections.observableArrayList(values));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.setStyle("-fx-background-color:-hs-surface;-fx-border-color:-hs-line;-fx-border-radius:8;"
                + "-fx-background-radius:8;-fx-table-cell-border-color:transparent;-fx-padding:2;");
        table.setPlaceholder(t().paragraph("No matching records."));
        table.setFixedCellSize(36);
        table.setPrefHeight(Math.min(375, Math.max(110, 45 + values.size() * table.getFixedCellSize())));
        for (int i = 0; i < headers.size(); i++) {
            int index = i;
            var column = new TableColumn<T, String>(headers.get(i));
            column.setMinWidth(64);
            column.setCellValueFactory(data -> new ReadOnlyStringWrapper(cells.apply(data.getValue()).get(index)));
            if (headers.get(i).equals("Status")) column.setCellFactory(col -> new TableCell<>() {
                @Override protected void updateItem(String value, boolean empty) {
                    super.updateItem(value, empty);
                    setGraphic(empty || value == null ? null : t().badge(value));
                    setText(null);
                }
            });
            table.getColumns().add(column);
        }
        return table;
    }

    <T> Button selection(TableView<T> table, String text, java.util.function.Consumer<T> action) {
        var button = button(text, false, () -> action.accept(table.getSelectionModel().getSelectedItem()));
        button.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
        table.setAccessibleHelp("Select a row and press Enter to open its details.");
        table.setRowFactory(view -> {
            var tableRow = new TableRow<T>();
            tableRow.setOnMouseClicked(event -> {
                if (event.getButton() == MouseButton.PRIMARY && event.getClickCount() == 2 && !tableRow.isEmpty())
                    action.accept(tableRow.getItem());
            });
            return tableRow;
        });
        table.setOnKeyPressed(event -> {
            if (event.getCode() == KeyCode.ENTER && !button.isDisabled()) {
                event.consume();
                button.fire();
            }
        });
        return button;
    }
}
