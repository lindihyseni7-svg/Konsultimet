package server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import common.Models.User;
import java.nio.file.Path;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import web.Race;

class ServiceTest {
    @TempDir Path folder;
    private Database db;
    private Service service;
    private User prof, arta, besnik, dafina;

    @BeforeEach
    void start() throws Exception {
        db = new Database(folder.resolve("test.db").toString());
        db.createTables();
        service = new Service(db);
        prof = user("p", "PROFESSOR");
        arta = user("arta", "STUDENT");
        besnik = user("besnik", "STUDENT");
        dafina = user("dafina", "STUDENT");
    }

    private User user(String name, String role) throws Exception { return new User(db.addUser(name, "!", role, name), name, role); }

    private int slot(int days) throws Exception { return db.addSlot(prof.id(), LocalDateTime.now().plusDays(days)); }

    private String owner(int slot) throws Exception {
        var rows = db.query("SELECT u.full_name FROM bookings b JOIN users u ON u.id=b.student_id WHERE b.slot_id=? AND b.status IN ('PENDING','CONFIRMED')", slot);
        assertTrue(rows.size() < 2);
        return rows.isEmpty() ? "" : (String) rows.getFirst()[0];
    }

    @Test
    void kurLirohetTerminiEMerrIPariNeRadhe() throws Exception {
        int slot = slot(3);
        int booking = service.book(arta, slot);
        assertThrows(BusinessException.class, () -> service.wait(arta, slot, true));
        service.wait(besnik, slot, true);
        service.wait(dafina, slot, true);
        service.cancel(arta, booking);
        assertEquals("besnik", owner(slot));
        service.decide(prof, ((Number) db.query("SELECT MAX(id) FROM bookings").getFirst()[0]).intValue(), false);
        assertEquals("dafina", owner(slot));
        assertTrue(service.waiting(dafina.id()).isEmpty());
    }

    @Test
    void kushEKaArriturKufirinKapercehet() throws Exception {
        int slot = slot(9);
        int booking = service.book(arta, slot);
        service.wait(besnik, slot, true);
        service.wait(dafina, slot, true);
        for (int day = 1; day <= 3; day++) service.book(besnik, slot(day));
        assertThrows(BusinessException.class, () -> service.book(besnik, slot(5)));
        service.cancel(arta, booking);
        assertEquals("dafina", owner(slot));
    }

    @Test
    void zhvendosjaELironTerminiEVjeter() throws Exception {
        int old = slot(3), other = slot(4);
        int booking = service.book(arta, old);
        service.wait(besnik, old, true);
        service.change(arta, booking, other);
        assertEquals("besnik", owner(old));
        assertEquals("arta", owner(other));
        assertThrows(BusinessException.class, () -> service.wait(dafina, slot(6), true));
    }

    @Test
    void nukAnulohetDyOreParaDheAsNgaTeTjeret() throws Exception {
        int soon = db.addSlot(prof.id(), LocalDateTime.now().plusMinutes(90));
        int booking = service.book(arta, soon);
        assertThrows(BusinessException.class, () -> service.cancel(arta, booking));
        assertThrows(BusinessException.class, () -> service.cancel(besnik, booking));
        service.cancel(prof, booking);
    }

    @Test
    void fjalekalimiIVjeterPranohetDheZevendesohet() throws Exception {
        byte[] sha = java.security.MessageDigest.getInstance("SHA-256").digest("old:sekret".getBytes());
        db.addUser("old", java.util.HexFormat.of().formatHex(sha), "STUDENT", "Old");
        assertThrows(BusinessException.class, () -> service.login("old", "gabim"));
        assertEquals("Old", service.login("old", "sekret").name());
        assertFalse(Database.isOld((String) db.query("SELECT password_hash FROM users WHERE username='old'").getFirst()[0]));
        assertEquals("Old", service.login("old", "sekret").name());
        assertThrows(BusinessException.class, () -> service.login("arta", "!"));
    }

    @Test
    void nga200VetemNjeriEMerr() throws Exception {
        for (Race.Guard guard : new Race.Guard[]{Race.Guard.LOCK, Race.Guard.INDEX}) {
            Race.Result result = Race.run(guard, 200);
            assertEquals(1, result.saved(), guard.toString());
            assertEquals(1, result.runners().stream().filter(Race.Runner::isWinner).count());
            System.out.println(guard + " " + Math.round(result.ms()) + " ms");
        }
    }

    /** Pa mbrojtje duhet të prishet, përndryshe gara nuk provon asgjë. */
    @Test
    void paMbrojtjeEMarrinShume() throws Exception {
        Race.Result result = Race.run(Race.Guard.NONE, 200);
        System.out.println("NONE " + Math.round(result.ms()) + " ms, " + result.saved());
        assertTrue(result.saved() > 1, "saved " + result.saved());
    }
}
