package web;

import common.Models.User;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import server.BusinessException;
import server.Database;
import server.Service;

/**
 * 200 studentë, 200 thread-e të vërteta, një termin. Çdo garë ka databazën e vet të përkohshme.
 * Me NONE shihet pse duhet mbrojtja: kontrolli dhe shkrimi janë dy hapa, dhe midis tyre hyjnë të tjerët.
 */
public final class Race {
    public static final int STUDENTS = 200;

    public enum Guard { LOCK, INDEX, NONE }

    /** @param start kur e dërgoi kërkesën dhe @param took sa priti për përgjigje, të dyja në milisekonda */
    public record Runner(int number, double start, double took, boolean isWinner) {
    }

    public record Result(Guard guard, int saved, double ms, List<Runner> runners) {
    }

    private static final Semaphore ONE = new Semaphore(1, true);

    private Race() {
    }

    public static Result run(Guard guard, int students) throws IOException, SQLException, InterruptedException {
        if (!ONE.tryAcquire(20, TimeUnit.SECONDS)) {
            throw new BusinessException("Tani po vrapojnë të tjerët. Provo përsëri pas pak.");
        }
        Path folder = Files.createTempDirectory("gara");
        try {
            return run(guard, students, new Database(folder.resolve("gara.db").toString()));
        } finally {
            World.delete(folder);
            ONE.release();
        }
    }

    private static Result run(Guard guard, int students, Database db) throws SQLException, InterruptedException {
        db.query("PRAGMA journal_mode=WAL");
        db.createTables();
        if (guard == Guard.NONE) {
            db.update("DROP INDEX one_active_booking");
        }
        Service service = new Service(db);
        int professor = db.addUser("prof", "!", "PROFESSOR", "Prof");
        int slot = db.addSlot(professor, LocalDateTime.now().plusDays(1));
        List<User> users = new ArrayList<>();
        for (int i = 1; i <= students; i++) {
            users.add(new User(1000 + i, "Studenti " + i, "STUDENT"));
        }
        Runner[] runners = new Runner[students];
        CountDownLatch ready = new CountDownLatch(students);
        CountDownLatch go = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(students);
        long[] zero = new long[1];
        // Thread-i i parë zgjohet shpesh i pari, prandaj numrat ndahen me short: as "ti" nuk ke përparësi.
        List<Integer> places = new ArrayList<>(java.util.stream.IntStream.range(0, students).boxed().toList());
        java.util.Collections.shuffle(places);
        for (int i = 0; i < students; i++) {
            int index = places.get(i);
            Thread.ofPlatform().daemon().start(() -> {
                try {
                    ready.countDown();
                    go.await();
                    long start = System.nanoTime();
                    boolean isWinner = book(guard, service, db, users.get(index), slot);
                    runners[index] = new Runner(index + 1, (start - zero[0]) / 1e6, (System.nanoTime() - start) / 1e6, isWinner);
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                } finally {
                    done.countDown();
                }
            });
        }
        ready.await();
        zero[0] = System.nanoTime();
        go.countDown();
        if (!done.await(60, TimeUnit.SECONDS)) {
            throw new BusinessException("Gara zgjati shumë. Provo përsëri.");
        }
        double ms = (System.nanoTime() - zero[0]) / 1e6;
        int saved = ((Number) db.query("SELECT COUNT(*) FROM bookings").getFirst()[0]).intValue();
        return new Result(guard, saved, ms, List.of(runners));
    }

    private static boolean book(Guard guard, Service service, Database db, User student, int slot) {
        try {
            if (guard == Guard.LOCK) {
                service.book(student, slot);
                return true;
            }
            // Njësoj si në Service, por pa 'synchronized': a është i lirë? Atëherë shkruaje.
            if (!db.query("SELECT 1 FROM bookings WHERE slot_id=? AND status IN ('PENDING','CONFIRMED')", slot).isEmpty()) {
                return false;
            }
            db.insert("INSERT INTO bookings(slot_id,student_id,status,created_at) VALUES(?,?,'PENDING',?)", slot, student.id(), LocalDateTime.now().toString());
            return true;
        } catch (BusinessException | SQLException refused) {
            return false;
        }
    }
}
