package server;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** SQLite: lidhja, tre metoda të shkurtra (query/update/insert), krijimi i tabelave dhe të dhënat testuese. */
public final class Database {
    private final String url;

    public Database(String file) { url = "jdbc:sqlite:" + file; }

    private Connection connect() throws SQLException {
        Connection c = DriverManager.getConnection(url);
        try (Statement s = c.createStatement()) { s.execute("PRAGMA busy_timeout=20000"); }
        return c;
    }

    /** SELECT: kthen rreshtat si Object[]. */
    public List<Object[]> query(String sql, Object... args) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            try (ResultSet rs = ps.executeQuery()) {
                int n = rs.getMetaData().getColumnCount();
                List<Object[]> rows = new ArrayList<>();
                while (rs.next()) {
                    Object[] row = new Object[n];
                    for (int i = 0; i < n; i++) row[i] = rs.getObject(i + 1);
                    rows.add(row);
                }
                return rows;
            }
        }
    }

    /** UPDATE/DELETE: kthen numrin e rreshtave të ndryshuar. */
    public int update(String sql, Object... args) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            return ps.executeUpdate();
        }
    }

    /** INSERT: kthen ID-në e rreshtit të ri. */
    public int insert(String sql, Object... args) throws SQLException {
        try (Connection c = connect(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
            ps.executeUpdate();
            try (Statement s = c.createStatement(); ResultSet rs = s.executeQuery("SELECT last_insert_rowid()")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static final int ITERATIONS = 120_000;

    /** Fjalëkalimi ruhet vetëm si PBKDF2 me kripë të rastësishme: "pbkdf2$kripa$hash". */
    public static String hash(String password) {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return "pbkdf2$" + HexFormat.of().formatHex(salt) + "$" + HexFormat.of().formatHex(derive(password, salt));
    }

    /** E pranon edhe formën e vjetër SHA-256(username:password); Service e zëvendëson pas hyrjes së parë. */
    public static boolean matches(String username, String password, String stored) {
        if (stored.length() < 64) return false;   // llogari pa fjalëkalim, p.sh. në demo
        String[] parts = stored.split("\\$");
        byte[] real = HexFormat.of().parseHex(parts[parts.length - 1]);
        return MessageDigest.isEqual(real, isOld(stored) ? sha(username + ":" + password) : derive(password, HexFormat.of().parseHex(parts[1])));
    }

    public static boolean isOld(String stored) { return !stored.startsWith("pbkdf2$"); }

    private static byte[] derive(String password, byte[] salt) {
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256)).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] sha(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Tabelat dhe, kur databaza është bosh, të dhënat testuese. */
    public void init() throws SQLException {
        createTables();
        if (query("SELECT 1 FROM users").isEmpty()) seed();
    }

    public void createTables() throws SQLException {
        query("PRAGMA journal_mode=WAL");
        update("CREATE TABLE IF NOT EXISTS users (id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT UNIQUE NOT NULL, "
                + "password_hash TEXT NOT NULL, role TEXT NOT NULL, full_name TEXT NOT NULL)");
        update("CREATE TABLE IF NOT EXISTS slots (id INTEGER PRIMARY KEY AUTOINCREMENT, professor_id INTEGER NOT NULL, "
                + "start_time TEXT NOT NULL, end_time TEXT NOT NULL, deleted INTEGER NOT NULL DEFAULT 0)");
        update("CREATE TABLE IF NOT EXISTS bookings (id INTEGER PRIMARY KEY AUTOINCREMENT, slot_id INTEGER NOT NULL, "
                + "student_id INTEGER NOT NULL, status TEXT NOT NULL, created_at TEXT NOT NULL)");
        // Mbrojtje në databazë: një termin nuk mund të ketë dy rezervime aktive.
        update("CREATE UNIQUE INDEX IF NOT EXISTS one_active_booking ON bookings(slot_id) WHERE status IN ('PENDING','CONFIRMED')");
        update("CREATE TABLE IF NOT EXISTS audit_log (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER, "
                + "action TEXT NOT NULL, details TEXT, timestamp TEXT NOT NULL)");
        update("CREATE TABLE IF NOT EXISTS notifications (id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER NOT NULL, "
                + "message TEXT NOT NULL, is_read INTEGER NOT NULL DEFAULT 0, created_at TEXT NOT NULL)");

        // Lista e pritjes: kush pret për një termin të zënë, sipas radhës.
        update("CREATE TABLE IF NOT EXISTS waiting (id INTEGER PRIMARY KEY AUTOINCREMENT, slot_id INTEGER NOT NULL, "
                + "student_id INTEGER NOT NULL, created_at TEXT NOT NULL, UNIQUE(slot_id, student_id))");
    }

    private void seed() throws SQLException {
        String prof = hash("prof123"), stud = hash("stud123");
        int p1 = addUser("prof1", prof, "PROFESSOR", "Prof. Arben Krasniqi");
        int p2 = addUser("prof2", prof, "PROFESSOR", "Prof. Drita Berisha");
        for (int i = 1; i <= 10; i++) addUser("stud" + i, stud, "STUDENT", "Studenti " + i);
        LocalDate d = LocalDate.now().plusDays(1);
        for (int day = 0; day < 3; day++)
            for (int h : new int[]{10, 11, 12}) {
                addSlot(p1, d.plusDays(day).atTime(h, 0));
                addSlot(p2, d.plusDays(day).atTime(h + 2, 0));
            }
        System.out.println("Databaza u krijua. Përdorues: prof1/prof123, prof2/prof123, stud1..stud10 / stud123");
    }

    public int addUser(String username, String passwordHash, String role, String name) throws SQLException {
        return insert("INSERT INTO users(username,password_hash,role,full_name) VALUES(?,?,?,?)",
                username, passwordHash, role, name);
    }

    public int addSlot(int prof, LocalDateTime start) throws SQLException {
        return insert("INSERT INTO slots(professor_id,start_time,end_time) VALUES(?,?,?)",
                prof, start.toString(), start.plusMinutes(30).toString());
    }
}
