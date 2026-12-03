package lk.ac.kln.hallsync.desktop;

import javax.swing.*;
import java.awt.*;
import java.util.List;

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
    final DesktopApplication app;
    private final ManagementPages management;
    private final com.google.gson.JsonObject campusData = CampusDirectory.data();
    private JPanel content;
    private JScrollPane bodyScroll;
    private ViewPosition pendingPosition;
    private final Map<String, Long> displayedMetrics = new HashMap<>();
    private String current = "Overview";
    private LocalDate scheduleDate = today();
    private String scheduleScope = "Campus schedule";
    private String scheduleCourse = "All courses";
    private String bookingFilter = "All statuses";
    private String bookingSearch = "";
    private LocalDate availableDate = today().plusDays(1);
    private String availableStart = TOMORROW_MORNING, availableEnd = TOMORROW_END, attendance = "30";
    private List<LectureHall> availability;
    private String hallSearch = "", hallFaculty = "All faculties";
    private Integer hallBuilding, hallEquipment;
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
        pendingPosition = null;
        current = page;
        if (page.equals("Booking approvals")) bookingFilter = "Pending";
        if (page.equals("My bookings")) bookingFilter = "All statuses";
        if (page.equals("Booking approvals") || page.equals("My bookings")) bookingSearch = "";
        if (page.equals("Find a hall")) {
            availability = null;
            hallSearch = "";
            hallFaculty = "All faculties";
            hallBuilding = null;
            hallEquipment = null;
        }
        redraw();
    }

    void redraw() {
        if (ADMIN.contains(current) && !app.admin() || current.equals("My bookings") && !app.canRequest()) current = "Overview";
        content = column(17);
        pad(content, 25);
        bodyScroll = app.scroll(content);
        var user = app.user();
        var name = t().label(user.getUsername(), 13, t().ink, true);
        name.setToolTipText(user.getUsername());
        name.setPreferredSize(new Dimension(Math.min(145, name.getPreferredSize().width), name.getPreferredSize().height));
        var side = sidebar();
        var popup = new JPopupMenu();
        for (String page : COMMON) if (!page.equals("My bookings") || app.canRequest()) addMenuPage(popup, page);
        if (app.admin()) {
            popup.addSeparator();
            ADMIN.forEach(page -> addMenuPage(popup, page));
        }
        popup.addSeparator();
        var signOut = new JMenuItem("Sign out");
        signOut.addActionListener(e -> app.logout());
        popup.add(signOut);
        var menu = new JButton("Menu");
        t().compactButton(menu);
        menu.setIcon(Theme.icon("Menu", t().accent));
        menu.addActionListener(e -> popup.show(menu, 0, menu.getHeight()));
        var identity = t().label("University of Kelaniya", 14, t().ink, true);
        var header = new JPanel(new BorderLayout());
        header.setBackground(Theme.color(t().surface));
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, Theme.color(t().line)),
                BorderFactory.createEmptyBorder(6, 13, 6, 13)));
        header.add(inline(menu, identity), BorderLayout.WEST);
        header.add(inline(name, t().badge(app.admin() ? "Administrator" : user.getRole()), app.appearance()), BorderLayout.EAST);
        var shell = new JPanel(new BorderLayout()) {
            @Override public void doLayout() {
                boolean compact = getWidth() < 980;
                side.setVisible(!compact);
                menu.setVisible(compact);
                name.setVisible(getWidth() >= 800);
                super.doLayout();
            }
        };
        var main = new JPanel(new BorderLayout());
        main.add(header, BorderLayout.NORTH);
        main.add(bodyScroll);
        shell.add(side, BorderLayout.WEST);
        shell.add(main);
        app.show(shell);
        loadPage(false);
    }

    private void addMenuPage(JPopupMenu popup, String page) {
        var item = new JMenuItem(page);
        item.addActionListener(e -> open(page));
        popup.add(item);
    }

    private Component sidebar() {
        var nav = column(3);
        nav.setOpaque(true);
        nav.setBackground(Theme.color(t().nav));
        pad(nav, 14, 12, 12, 12);
        append(nav, row(Theme.mark(), column(1, t().label("HallSync", 23, "#ffffff", true),
                t().label("University of Kelaniya", 11, "#b8d3cb", false))), navHeading("Workspace"));
        for (String item : COMMON) if (!item.equals("My bookings") || app.canRequest()) append(nav, navButton(item));
        if (app.admin()) {
            append(nav, navHeading("Administration"));
            for (String item : ADMIN) append(nav, navButton(item));
        }
        var scroll = app.scroll(nav);
        var side = new JPanel(new BorderLayout());
        side.setBackground(Theme.color(t().nav));
        side.setPreferredSize(new Dimension(221, 500));
        side.add(scroll);
        scroll.getViewport().setBackground(Theme.color(t().nav));
        side.add(row(t().nav("Sign out", Theme.icon("Sign out", "#b4d9ce"), false, app::logout)), BorderLayout.SOUTH);
        return side;
    }
    private JLabel navHeading(String text) {
        var heading = t().label(text.toUpperCase(Locale.ROOT), 10, "#b7cdc4", true);
        pad(heading, 10, 12, 3, 12);
        return heading;
    }

    private JButton navButton(String name) {
        return t().nav(name, Theme.icon(name, "#9bcebc"),
                name.equals(current), () -> open(name));
    }

    void refreshWhenIdle() {
        if (List.of("Overview", "Booking approvals", "Account approvals").contains(current)
                && !(app.stage().getFocusOwner() instanceof javax.swing.text.JTextComponent)) reload();
    }

    void retheme() {
        rememberPosition();
        redraw();
    }

    void reload() {
        rememberPosition();
        loadPage(true);
    }

    private void rememberPosition() {
        if (bodyScroll == null) return;
        var tables = new ArrayList<RecordTable.Position>();
        for (RecordTable<?> table : tablesIn(content)) tables.add(table.position());
        pendingPosition = new ViewPosition(bodyScroll.getVerticalScrollBar().getValue(), tables);
    }

    void restorePosition() {
        var position = pendingPosition;
        if (position == null) return;
        pendingPosition = null;
        var viewport = bodyScroll;
        var tables = tablesIn(content);
        for (int index = 0; index < Math.min(tables.size(), position.tables().size()); index++) {
            tables.get(index).restore(position.tables().get(index));
        }
        SwingUtilities.invokeLater(() -> viewport.getVerticalScrollBar().setValue(position.y()));
    }

    private static List<RecordTable<?>> tablesIn(Container container) {
        var tables = new ArrayList<RecordTable<?>>();
        for (Component child : container.getComponents()) {
            if (child instanceof RecordTable<?> table) tables.add(table);
            else if (child instanceof Container nested) tables.addAll(tablesIn(nested));
        }
        return tables;
    }

    private record ViewPosition(int y, List<RecordTable.Position> tables) { }

    private void loadPage(boolean refreshAvailability) {
        if (refreshAvailability && current.equals("Find a hall")) availability = null;
        replace(content, t().skeleton("Loading " + current.toLowerCase(Locale.ROOT) + "…"));
        app.task(app.authenticated(this::readCatalog), data -> {
            catalog = data;
            replace(content);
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

    void title(String label, String heading, String description, Component... actions) {
        var summary = column(4, t().eyebrow(label), t().title(heading), t().paragraph(description));
        var headingRow = new JPanel(new BorderLayout(8, 0));
        headingRow.setOpaque(false);
        headingRow.add(summary);
        headingRow.add(inline(button("Refresh", false, this::reload)), BorderLayout.EAST);
        if (actions.length == 0) body(headingRow);
        else body(column(12, headingRow, wrap(8, 8, actions)));
    }

    void body(Component node) { append(content, node); }
    JButton button(String text, boolean primary, Runnable action) { return t().button(text, primary, action); }
    void saved(String message) { reload(); app.notifyUser(message, false); }

    void confirm(String heading, String detail, String accept, DesktopApplication.Change action, String success) {
        app.edit(heading, column(8, t().paragraph(detail)), accept, () -> action, () -> saved(success));
    }

    private void overview() {
        int hour = now().getHour();
        String greeting = hour < 12 ? "morning" : hour < 17 ? "afternoon" : "evening";
        String role = app.admin() ? "Administrator" : app.user().getRole();
        var greetingLine = t().label("Good " + greeting + ", " + app.user().getUsername(), 32, "#ffffff", false);
        greetingLine.setFont(new Font(Theme.serif(), Font.PLAIN, 32));
        greetingLine.setToolTipText(app.user().getUsername());
        var date = today().format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH));
        var context = t().label(role + " workspace  ·  " + date, 13, "#ece1c3", true);
        JButton primary = app.admin() ? button("Review booking requests", true, () -> open("Booking approvals"))
                : app.canRequest() ? button("New booking", true, () -> bookingForm(null, null, List.of()))
                : button("Find a hall", true, () -> open("Find a hall"));
        var shortcuts = wrap(8, 8, primary, button("View schedule", false, () -> open("Schedule")));
        var intro = column(12, context, greetingLine, shortcuts);
        pad(intro, 23, 26, 23, 26);
        var hero = Theme.photoCard("kelaniya-computing.jpg", intro, 156);
        body(hero);
        var section = column(12);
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
            var stats = wrap(12, 12);
            long pending = result.bookings().stream().filter(b -> b.status() == BookingStatus.Pending).count();
            append(stats, metric("Active halls", activeHalls().size()),
                    metric("Scheduled today", result.todayCount()),
                    app.canRequest() ? metric("Awaiting approval", pending) : metric("This week", result.weekCount()),
                    metric("Total seating", activeHalls().stream().mapToInt(LectureHall::capacity).sum()));
            var spaces = wrap(12, 12);
            activeHalls().stream().limit(3).map(h -> hallCard(h, false)).forEach(n -> append(spaces, n));
            var agendaTable = table(result.agenda(), List.of("Hall", "Course", "Date", "Starts", "Ends", "Type"),
                    e -> cells(e.hallLabel(), e.courseCode(), e.date(), e.start(), e.end(), e.type()));
            agendaTable.setPlaceholder(t().paragraph(app.canRequest() && !app.admin()
                    ? "Your upcoming approved sessions will appear here." : "There are no published sessions today."));
            if (spaces.getComponentCount() == 0) append(spaces, t().paragraph(app.admin()
                    ? "Add an active lecture hall in Campus manager to list it here." : "No active teaching spaces are listed yet."));
            replace(section, stats, t().label("On the agenda", 20, t().ink, true), agendaTable,
                    t().label("Campus spaces", 20, t().ink, true), spaces,
                    button("Browse all halls", false, () -> open("Find a hall")));
        });
    }

    private record OverviewData(List<Booking> bookings, List<ScheduleEntry> agenda, long todayCount, long weekCount) { }

    JPanel metric(String name, long value) {
        var formatter = java.text.NumberFormat.getIntegerInstance(Locale.ENGLISH);
        var number = t().title(formatter.format(value));
        number.getAccessibleContext().setAccessibleName(name + ": " + value);
        var previous = displayedMetrics.put(current + "/" + name, value);
        long start = previous == null ? 0 : previous;
        if (start != value) {
            var ease = new Motion(number, progress -> number.setText(formatter.format(Math.round(progress))));
            number.addHierarchyListener(e -> {
                if ((e.getChangeFlags() & java.awt.event.HierarchyEvent.SHOWING_CHANGED) != 0 && number.isShowing())
                    ease.play(start, value, Motion.DATA);
            });
        }
        var card = t().card(t().eyebrow(name.toUpperCase(Locale.ROOT)), number);
        card.setPreferredSize(new Dimension(177, 102));
        return card;
    }

    private List<LectureHall> activeHalls() {
        return catalog.halls().stream().filter(h -> h.status().equals("Active") && !h.buildingCode().equals("HS-DEMO")).toList();
    }

    private void spaces() {
        title("CAMPUS SPACES", "Find a hall", "Choose a date, time and number of seats to check availability.");
        var date = new DateField(availableDate);
        var start = text(availableStart);
        var end = text(availableEnd);
        var seats = text(attendance);
        var term = text(hallSearch);
        term.setToolTipText("Hall or building");
        var building = lookup(catalog.buildingChoices(), hallBuilding, true);
        var facility = lookup(catalog.facilityChoices(), hallEquipment, true);
        building.setToolTipText("All buildings");
        facility.setToolTipText("Any equipment");
        var faculties = new ArrayList<String>();
        faculties.add("All faculties");
        for (var item : campusData.getAsJsonArray("faculties")) faculties.add(item.getAsJsonObject().get("name").getAsString());
        var faculty = choice(faculties, hallFaculty);
        var resultsHeading = t().label("", 20, t().ink, true);
        var resultsHint = t().paragraph("");
        var results = wrap(12, 12);
        Runnable render = () -> {
            String query = term.getText().strip().toLowerCase(Locale.ROOT);
            var buildingCodes = catalog.buildings().stream().filter(b -> Objects.equals(b.id(), optional(building)))
                    .map(Building::code).toList();
            Integer equipment = optional(facility);
            String selectedFaculty = selected(faculty);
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
            replace(results);
            for (var hall : availability == null ? activeHalls() : availability) {
                if (hall.buildingCode().equals("HS-DEMO")) continue;
                if (!contains(query, hall.label(), hall.buildingName())) continue;
                if (optional(building) != null && !buildingCodes.contains(hall.buildingCode())) continue;
                if (!"All faculties".equals(selectedFaculty) && !allowedBuildings.contains(hall.buildingCode())) continue;
                if (equipment != null && catalog.equipment().stream().noneMatch(e ->
                        e.hallId() == hall.id() && e.facilityId() == equipment && e.workingQuantity() > 0)) continue;
                append(results, hallCard(hall, availability != null));
            }
            int count = results.getComponentCount();
            String noun = count == 1 ? "hall" : "halls";
            resultsHeading.setText(count + (availability == null ? " active " : " available ") + noun);
            resultsHint.setText(availability == null ? "Check availability to see which halls are free for your time."
                    : availableDate.format(DateTimeFormatter.ofPattern("EEE, d MMM uuuu", Locale.ENGLISH))
                    + "  ·  " + availableStart + "–" + availableEnd + "  ·  " + attendance + " attendees  ·  Sri Lanka time");
            if (count == 0) append(results, t().card(t().label("No matching halls", 16, t().ink, true),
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
            availableDate = date.value();
            availableStart = start.getText();
            availableEnd = end.getText();
            attendance = seats.getText();
            term.setText("");
            building.setSelectedItem(null);
            facility.setSelectedItem(null);
            faculty.setSelectedItem("All faculties");
            render.run();
        });
        Runnable slotChanged = () -> {
            try { availableDate = date.value(); }
            catch (IllegalArgumentException ex) { availableDate = null; }
            availableStart = start.getText();
            availableEnd = end.getText();
            attendance = seats.getText();
            if (availability != null) {
                availability = null;
                render.run();
            }
        };
        onText(date.editor(), slotChanged);
        onText(start, slotChanged);
        onText(end, slotChanged);
        onText(seats, slotChanged);
        onText(term, () -> { hallSearch = term.getText(); render.run(); });
        building.addActionListener(e -> { hallBuilding = optional(building); render.run(); });
        facility.addActionListener(e -> { hallEquipment = optional(facility); render.run(); });
        faculty.addActionListener(e -> { hallFaculty = selected(faculty); render.run(); });
        body(t().card(wrap(9, 9, field("Date", date), field("Start (HH:mm)", start), field("End (HH:mm)", end),
                        field("Attendance", seats)), wrap(9, 9, field("Search", term), field("Building", building),
                        field("Faculty", faculty), field("Working equipment", facility)), row(search, clear)));
        body(column(4, resultsHeading, resultsHint));
        body(results);
        render.run();
    }

    private Component hallCard(LectureHall hall, boolean slotChecked) {
        var title = t().label(hall.label(), 18, "#ffffff", true);
        title.setToolTipText(hall.label());
        pad(title, 0, 10, 9, 8);
        title.setVerticalAlignment(SwingConstants.BOTTOM);
        var cover = Theme.photoCard(hallPhoto(hall), title, 83);
        var building = t().label(hall.buildingName(), 14, t().ink, true);
        building.setToolTipText(hall.buildingName());
        var details = t().paragraph(hall.capacity() + " seats" + (hall.floor() == null ? "" : "  ·  Floor " + hall.floor()));
        var actions = wrap(6, 6);
        boolean quickBook = slotChecked && app.canRequest();
        append(actions, button("View space", !quickBook, () -> openHall(hall)));
        if (quickBook) append(actions, button("Book this space", true, () -> bookingForm(hall.id(), null, List.of())));
        var card = t().card(cover, building, row(t().badge(slotChecked ? "Available" : hall.status()), details), actions);
        card.setPreferredSize(new Dimension(268, 238));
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
        var photo = Theme.photoCard(hallPhoto(hall), t().label(hall.label(), 24, "#ffffff", true), 140);
        var detail = column(10, photo, t().paragraph(hall.buildingName() + "  ·  " + hall.capacity() + " seats"),
                t().badge(hall.status()), table(catalog.equipment().stream().filter(e -> e.hallId() == hall.id()).toList(),
                        List.of("Equipment", "Total", "Working"), e -> cells(e.facilityName(), e.quantity(), e.workingQuantity())));
        for (var venue : ManagementPages.objects(campusData, "venues")) {
            if (hall.buildingCode().equals(ManagementPages.value(venue, "buildingCode"))
                    && hall.number().equalsIgnoreCase(ManagementPages.value(venue, "number"))) {
                String source = ManagementPages.value(venue, "source");
                if (source.startsWith("https://")) {
                    var link = t().link("Published university venue details", () -> app.openLink(source));
                    append(detail, link);
                }
            }
        }
        var actions = new ArrayList<JButton>();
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
        var term = text(bookingSearch);
        term.setToolTipText("Hall, purpose, requester");
        body(row(field("Status", status), field("Search bookings", term)));
        var list = column(10);
        body(list);
        app.task(app.authenticated(() -> approvals ? app.services().bookings.all(app.user()) : app.services().bookings.mine(app.user())), records -> {
            Runnable render = () -> {
                bookingFilter = selected(status);
                bookingSearch = term.getText();
                String query = bookingSearch.strip().toLowerCase(Locale.ROOT);
                var filtered = records.stream().filter(b -> bookingFilter.equals("All statuses") || b.status().name().equals(bookingFilter))
                        .filter(b -> contains(query, b.hallLabel(), b.purpose(), b.requesterName(), b.courseCode())).toList();
                var table = table(filtered, List.of("ID", "Space", "Date", "Start", "End", "Purpose", "Status"),
                        b -> cells(b.id(), b.hallLabel(), b.date(), b.start(), b.end(), b.purpose(), b.status()));
                replace(list, table, selection(table, "Booking details", b -> bookingDetails(b, approvals)));
            };
            status.addActionListener(e -> render.run());
            onText(term, () -> render.run());
            render.run();
        });
    }

    private void bookingDetails(Booking booking, boolean approvals) {
        boolean owner = app.user().getAccountId() == booking.requesterId();
        boolean future = LocalDateTime.of(booking.date(), booking.start()).isAfter(now());
        boolean pending = booking.status() == BookingStatus.Pending;
        boolean approved = booking.status() == BookingStatus.Approved;
        var info = column(10, t().badge(booking.status().name()), t().paragraph(booking.purpose()),
                t().paragraph(booking.hallLabel() + "  ·  " + booking.date() + "  ·  " + booking.start() + "–" + booking.end()),
                t().paragraph("Requested by " + booking.requesterName() + "  ·  Attendance " + booking.attendance()),
                t().paragraph("Type: " + booking.type() + "  ·  Course: " + Objects.toString(booking.courseCode(), "—")),
                t().paragraph("Requested: " + booking.requestedAt()),
                t().paragraph("Reviewer: " + Objects.toString(booking.reviewerName(), "—")
                        + "  ·  Decision: " + Objects.toString(booking.decision(), "—")),
                t().paragraph("Review: " + Objects.toString(booking.reviewNote(), "—")));
        var actions = new ArrayList<JButton>();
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
        var date = new DateField(scheduleDate);
        var scope = choice(app.canRequest() ? List.of("Campus schedule", "My approved bookings")
                : List.of("Campus schedule"), scheduleScope);
        var courses = new ArrayList<String>();
        courses.add("All courses");
        catalog.courses().stream().map(CourseUnit::code).forEach(courses::add);
        var course = choice(courses, scheduleCourse);
        var week = wrap(7, 7);
        for (int day = 0; day < 7; day++) {
            LocalDate selected = monday.plusDays(day);
            append(week, button(selected.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)), selected.equals(scheduleDate), () -> {
                scheduleDate = selected;
                reload();
            }));
        }
        body(t().card(wrap(9, 9, button("Previous week", false, () -> shiftWeek(-1)),
                field("Day", date), button("Next week", false, () -> shiftWeek(1)),
                field("Schedule", scope), field("Course", course)), week));
        var results = column(10);
        body(results);
        date.onCommit(() -> {
            try { scheduleDate = date.value(); reload(); }
            catch (IllegalArgumentException e) { app.notifyUser(e.getMessage(), true); }
        });
        scope.addActionListener(e -> { scheduleScope = selected(scope); reload(); });
        course.addActionListener(e -> { scheduleCourse = selected(course); reload(); });
        app.task(app.authenticated(() -> {
            var bookings = app.services().bookings;
            var events = scheduleScope.equals("My approved bookings")
                    ? bookings.mine(app.user()).stream().filter(b -> b.status() == BookingStatus.Approved || b.status() == BookingStatus.Completed)
                        .filter(b -> !b.date().isBefore(monday) && !b.date().isAfter(sunday)).map(Workspace::scheduleEntry).toList()
                    : bookings.schedule(app.user(), monday, sunday);
            return events.stream().filter(e -> scheduleCourse.equals("All courses") || scheduleCourse.equals(e.courseCode())).toList();
        }), events -> {
            replace(results, t().label(scheduleDate.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)), 20, t().ink, true),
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
        var chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setSelectedFile(new java.io.File(name));
        chooser.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(suffix.substring(2).toUpperCase(Locale.ROOT), suffix.substring(2)));
        if (chooser.showSaveDialog(app.stage()) != JFileChooser.APPROVE_OPTION) return;
        var file = chooser.getSelectedFile();
        if (file != null) app.task(app.authenticated(() -> { writer.write(file.toPath()); return null; }),
                ignored -> app.notifyUser("Saved " + file.getName(), false));
    }

    void details(String title, JPanel body, List<JButton> actions) {
        var dialog = app.dialog(title);
        var controls = row();
        for (JButton action : actions) {
            var listeners = action.getActionListeners();
            for (var listener : listeners) action.removeActionListener(listener);
            action.addActionListener(e -> {
                dialog.dispose();
                for (var listener : listeners) listener.actionPerformed(e);
            });
            append(controls, action);
        }
        var close = button("Close", false, dialog::dispose);
        append(controls, close);
        dialog.getRootPane().setDefaultButton(close);
        var panel = column(12, t().title(title), body, controls);
        pad(panel, 17);
        dialog.add(app.scroll(panel));
        app.present(dialog);
    }    static boolean contains(String query, Object... values) {
        if (query.isEmpty()) return true;
        return Arrays.stream(values).map(v -> Objects.toString(v, "").toLowerCase(Locale.ROOT)).anyMatch(v -> v.contains(query));
    }

    static List<String> cells(Object... values) {
        return Arrays.stream(values).map(v -> Objects.toString(v, "—")).toList();
    }

    <T> RecordTable<T> table(List<T> values, List<String> headers, Function<T, List<String>> cells) {
        return new RecordTable<>(t(), values, headers, cells);
    }

    <T> JButton selection(RecordTable<T> table, String text, java.util.function.Consumer<T> action) {
        var button = button(text, false, () -> {
            T selected = table.selected();
            if (selected != null) action.accept(selected);
        });
        table.onSelect(() -> button.setEnabled(table.selected() != null));
        table.onOpen(button::doClick);
        button.setEnabled(table.selected() != null);
        return button;
    }
}
