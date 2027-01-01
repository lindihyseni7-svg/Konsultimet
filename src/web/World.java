package web;

import common.Models.Booking;
import common.Models.Slot;
import common.Models.User;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.LinkedBlockingQueue;
import server.BusinessException;
import server.Database;
import server.Service;

/** Një fakultet i vogël vetëm për një vizitor: databaza e vet, dy profesorë, dhjetë studentë. Fshihet pas dy orësh. */
public final class World {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String[] NAMES = {"Arta Gashi", "Besnik Hoxha", "Dafina Krasniqi", "Erion Berisha", "Flaka Morina", "Genti Shala", "Hana Bytyqi", "Ilir Thaçi", "Jeta Kelmendi", "Liridon Rexha"};
    public final String code = Long.toString(RANDOM.nextLong(1L << 50, 1L << 60), 36);
    public final Service service;
    public final List<BlockingQueue<Long>> watchers = new CopyOnWriteArrayList<>();
    public volatile long used = System.currentTimeMillis();
    private final Path folder;
    private final Database db;

    public World() throws IOException, SQLException {
        folder = Files.createTempDirectory("konsultimet");
        db = new Database(folder.resolve("bota.db").toString());
        db.query("PRAGMA journal_mode=WAL");
        db.createTables();
        service = new Service(db);
        // Në botën e demos nuk hyhet me fjalëkalim, prandaj "!" nuk përputhet me asnjë.
        int arben = db.addUser("prof1", "!", "PROFESSOR", "Prof. Arben Krasniqi");
        int drita = db.addUser("prof2", "!", "PROFESSOR", "Prof. Drita Berisha");
        List<User> students = new ArrayList<>();
        for (int i = 0; i < NAMES.length; i++) {
            students.add(new User(db.addUser("stud" + (i + 1), "!", "STUDENT", NAMES[i]), NAMES[i], "STUDENT"));
        }
        LocalDate day = LocalDate.now();
        int turn = 1;
        for (int open = 0; open < 5; ) {
            day = day.plusDays(1);
            if (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
                continue;
            }
            for (int hour : open % 2 == 0 ? new int[]{10, 11, 13} : new int[]{9, 12, 14}) {
                int slot = db.addSlot(open % 2 == 0 ? arben : drita, day.atTime(hour, 0));
                if ((hour + open) % 3 == 1) {
                    int booking = service.book(students.get(turn++ % 9 + 1), slot);
                    if (turn % 2 == 0) {
                        service.decide(user(open % 2 == 0 ? arben : drita), booking, true);
                    }
                }
            }
            db.addSlot(open % 2 == 0 ? drita : arben, day.atTime(15, 0));
            open++;
        }
        db.update("UPDATE notifications SET is_read=1");
        service.onChange(() -> watchers.forEach(one -> one.add(service.version())));
    }

    public User user(int id) throws SQLException {
        List<Object[]> rows = db.query("SELECT full_name, role FROM users WHERE id=?", id);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("user");
        }
        return new User(id, (String) rows.getFirst()[0], (String) rows.getFirst()[1]);
    }

    /** Gjithçka që një njeri sheh në ekran. */
    public Map<String, Object> view(int id) throws SQLException {
        User me = user(id);
        List<Object> people = new ArrayList<>();
        for (Object[] row : db.query("SELECT id, full_name, role FROM users ORDER BY id")) {
            people.add(new User(((Number) row[0]).intValue(), (String) row[1], (String) row[2]));
        }
        List<Booking> bookings = service.bookings(me);
        Map<Integer, Object[]> waiting = new LinkedHashMap<>();
        service.waiting(id).forEach(row -> waiting.put(((Number) row[0]).intValue(), row));
        List<Object> slots = new ArrayList<>();
        for (Slot slot : service.slots(null)) {
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("id", slot.id());
            one.put("professorId", slot.professorId());
            one.put("professor", slot.professor());
            one.put("start", slot.start());
            one.put("end", slot.end());
            one.put("isBooked", slot.booked());
            Object[] row = waiting.get(slot.id());
            one.put("waiting", row == null ? 0 : row[1]);
            one.put("isWaiting", row != null && ((Number) row[2]).intValue() == 1);
            // Kush e ka terminin e sheh vetëm ai vetë dhe profesori i tij.
            bookings.stream().filter(b -> b.slotId() == slot.id() && (b.status().equals("PENDING") || b.status().equals("CONFIRMED"))).findFirst().ifPresent(b -> one.put("booking", b));
            slots.add(one);
        }
        List<Object> news = new ArrayList<>();
        for (Object[] row : db.query("SELECT id, message FROM notifications WHERE user_id=? ORDER BY id DESC LIMIT 6", id)) {
            news.add(Map.of("id", row[0], "text", row[1]));
        }
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("me", me);
        view.put("people", people);
        view.put("slots", slots);
        view.put("bookings", bookings);
        view.put("news", news);
        return view;
    }

    /** Një rezervim si skedar .ics, për kalendarin e telefonit. */
    public String calendar(int userId, int bookingId) throws SQLException {
        Booking booking = service.bookings(user(userId)).stream().filter(one -> one.id() == bookingId).findFirst().orElseThrow(() -> new BusinessException("Rezervimi nuk ekziston."));
        Object end = db.query("SELECT end_time FROM slots WHERE id=?", booking.slotId()).getFirst()[0];
        var format = java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(java.time.ZoneOffset.UTC);
        var zone = java.time.ZoneId.systemDefault();
        return String.join("\r\n", "BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Konsultimet//AL", "BEGIN:VEVENT", "UID:" + code + "-" + booking.id() + "@konsultimet", "DTSTAMP:" + format.format(java.time.Instant.now()), "DTSTART:" + format.format(booking.start().atZone(zone)), "DTEND:" + format.format(java.time.LocalDateTime.parse((String) end).atZone(zone)), "SUMMARY:Konsultim: " + booking.professor() + " - " + booking.student(), "END:VEVENT", "END:VCALENDAR", "");
    }

    public void close() {
        delete(folder);
    }

    static void delete(Path folder) {
        File[] files = folder.toFile().listFiles();
        for (File file : files == null ? new File[0] : files) {
            file.delete();
        }
        folder.toFile().delete();
    }
}
