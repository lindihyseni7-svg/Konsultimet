package web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import common.Models.User;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.sql.SQLException;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import server.BusinessException;

import static java.nio.charset.StandardCharsets.UTF_8;

/** E njëjta logjikë si në programin desktop (server.Service), por në shfletues. Pa asnjë librari për web. */
public final class WebServer {
    private static final int MOST_WORLDS = 300;
    private static final Map<String, String> TYPES = Map.of("html", "text/html; charset=utf-8", "js", "text/javascript; charset=utf-8", "css", "text/css; charset=utf-8", "svg", "image/svg+xml", "woff2", "font/woff2", "webp", "image/webp");
    private final Map<String, World> worlds = new ConcurrentHashMap<>();
    private final Map<String, Integer> asked = new ConcurrentHashMap<>();

    private record Problem(String error) {
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "5200"));
        start(port);
        System.out.println("Konsultimet: http://localhost:" + port);
    }

    public static HttpServer start(int port) throws IOException {
        WebServer server = new WebServer();
        HttpServer http = HttpServer.create(new InetSocketAddress(port), 0);
        // Thread-e të zakonshme: SQLite i mban të zëna edhe ato virtuale.
        http.setExecutor(Executors.newCachedThreadPool());
        http.createContext("/", server::handle);
        http.start();
        Thread.ofVirtual().start(server::clean);
        return http;
    }

    private void clean() {
        try {
            while (true) {
                Thread.sleep(60_000);
                asked.clear();
                for (World world : worlds.values()) {
                    try {
                        world.renew(java.time.LocalDate.now());   // pas mesnatës edhe faqet e hapura marrin ditën e re
                    } catch (SQLException problem) {
                        problem.printStackTrace();
                    }
                }
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        }
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            var headers = exchange.getResponseHeaders();
            headers.set("Content-Security-Policy", "default-src 'self'; img-src 'self' data:; style-src 'self' 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'; form-action 'self'");
            headers.set("X-Content-Type-Options", "nosniff");
            headers.set("Referrer-Policy", "no-referrer");
            String path = exchange.getRequestURI().getPath();
            try {
                if (!path.startsWith("/api/")) {
                    file(exchange, path);
                } else {
                    api(exchange, path.substring(5).split("/"));
                }
            } catch (BusinessException problem) {
                answer(exchange, 409, new Problem(problem.getMessage()));
            } catch (IllegalArgumentException | DateTimeException problem) {
                answer(exchange, 400, new Problem("Kërkesë e pavlefshme (parametra të gabuar)."));
            } catch (SQLException problem) {
                problem.printStackTrace();
                answer(exchange, 500, new Problem("Gabim i brendshëm i serverit."));
            }
        } catch (IOException gone) {
            // Shfletuesi iku para se të vinte përgjigjja.
        } catch (RuntimeException problem) {
            problem.printStackTrace();
        }
    }

    /** Nuk ka afat. Vetëm kur bëhen shumë, hiqet ai që nuk është përdorur më së gjati. */
    private synchronized World open(String code) throws IOException, SQLException {
        World world = worlds.get(code);
        if (world != null) {
            return world;
        }
        if (worlds.size() >= MOST_WORLDS) {
            World oldest = worlds.values().stream().filter(one -> one.watchers.isEmpty()).min(java.util.Comparator.comparingLong(one -> one.used)).orElseThrow(() -> new BusinessException("Ka shumë vizitorë tani. Provo përsëri më vonë."));
            worlds.remove(oldest.code);
            oldest.close();
        }
        world = new World(code);
        worlds.put(code, world);
        return world;
    }

    private void api(HttpExchange exchange, String[] path) throws IOException, SQLException {
        boolean isPost = exchange.getRequestMethod().equals("POST");
        Map<String, String> query = form(exchange.getRequestURI().getRawQuery());
        if (path[0].equals("health")) {
            answer(exchange, 200, Map.of("ok", true));
            return;
        }
        if (isPost) {
            slowDown(exchange, path[0].equals("race") ? 30 : path.length == 1 ? 15 : 1);
        }
        if (path[0].equals("race") && isPost) {
            try {
                answer(exchange, 200, Race.run(Race.Guard.valueOf(body(exchange).get("guard")), Race.STUDENTS));
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
            return;
        }
        if (!path[0].equals("worlds")) {
            throw new IllegalArgumentException(path[0]);
        }
        if (path.length == 1 && isPost) {
            answer(exchange, 200, Map.of("code", open(World.newCode()).code));
            return;
        }
        if (path.length < 2 || !path[1].matches("[0-9a-z]{10,12}")) {
            throw new BusinessException("Kjo demo nuk ekziston. Hap një të re.");
        }
        World world = worlds.get(path[1]);
        if (world == null) {
            // Serveri është rindezur: i njëjti link hap përsëri një fakultet, me terminë të rinj.
            slowDown(exchange, 5);
            world = open(path[1]);
        }
        world.used = System.currentTimeMillis();
        if (path.length == 2) {
            answer(exchange, 200, world.view(Integer.parseInt(query.get("user"))));
        } else if (path[2].equals("events")) {
            events(exchange, world);
        } else if (path[2].equals("calendar")) {
            exchange.getResponseHeaders().set("Content-Disposition", "attachment; filename=konsultimi.ics");
            send(exchange, 200, "text/calendar; charset=utf-8", world.calendar(Integer.parseInt(query.get("user")), Integer.parseInt(query.get("booking"))).getBytes(UTF_8));
        } else if (isPost) {
            act(world, path[2], body(exchange));
            answer(exchange, 200, Map.of("ok", true));
        } else {
            throw new IllegalArgumentException(path[2]);
        }
    }

    /** Të njëjtat rregulla të roleve si te ClientHandler. */
    private static void act(World world, String action, Map<String, String> form) throws SQLException {
        User user = world.user(Integer.parseInt(form.get("user")));
        int id = Integer.parseInt(form.getOrDefault("id", "0"));
        boolean isProfessor = user.role().equals("PROFESSOR");
        if (!action.equals("cancel") && isProfessor != List.of("publish", "delete", "confirm", "reject").contains(action)) {
            world.service.audit(user.id(), "UNAUTHORIZED", action);
            throw new BusinessException("Nuk keni autorizim për këtë veprim.");
        }
        switch (action) {
            case "book" -> world.service.book(user, id);
            case "cancel" -> world.service.cancel(user, id);
            case "change" -> world.service.change(user, id, Integer.parseInt(form.get("to")));
            case "wait" -> world.service.wait(user, id, true);
            case "leave" -> world.service.wait(user, id, false);
            case "publish" -> world.service.publish(user, LocalDateTime.parse(form.get("start")), Integer.parseInt(form.get("minutes")));
            case "delete" -> world.service.deleteSlot(user, id);
            case "confirm" -> world.service.decide(user, id, true);
            case "reject" -> world.service.decide(user, id, false);
            default -> throw new IllegalArgumentException(action);
        }
    }

    /** Lidhja mbetet e hapur dhe çdo ndryshim i kalendarit shkruhet në të. */
    private static void events(HttpExchange exchange, World world) throws IOException {
        BlockingQueue<Long> news = new LinkedBlockingQueue<>();
        if (world.watchers.size() >= 30) {
            throw new BusinessException("Kjo demo është e hapur në shumë dritare.");
        }
        world.watchers.add(news);
        try {
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
            exchange.getResponseHeaders().set("Cache-Control", "no-cache");
            exchange.getResponseHeaders().set("X-Accel-Buffering", "no");
            exchange.sendResponseHeaders(200, 0);
            OutputStream out = exchange.getResponseBody();
            Long version = world.service.version();
            while (true) {
                out.write((version == null ? ": ende këtu\n\n" : "data: " + version + "\n\n").getBytes(UTF_8));
                out.flush();
                version = news.poll(15, TimeUnit.SECONDS);
            }
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } finally {
            world.watchers.remove(news);
        }
    }

    /** Në minutë: 600 kërkesa të vogla, 40 demo ose 20 gara për një adresë. */
    private void slowDown(HttpExchange exchange, int weight) {
        // Pas një proxy-t, adresën e fundit e shkruan vetë proxy-ja; të tjerat mund t'i shkruajë kushdo.
        String[] from = exchange.getRequestHeaders().getOrDefault("X-Forwarded-For", List.of(exchange.getRemoteAddress().getAddress().getHostAddress())).getLast().split(",");
        if (asked.merge(from[from.length - 1].strip(), weight, Integer::sum) > 600) {
            throw new BusinessException("Shumë kërkesa njëherësh. Prit një minutë.");
        }
    }

    private static Map<String, String> body(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readNBytes(2001);
        if (bytes.length > 2000) {
            throw new IllegalArgumentException("too long");
        }
        return form(new String(bytes, UTF_8));
    }

    private static Map<String, String> form(String text) {
        Map<String, String> form = new HashMap<>();
        for (String pair : text == null ? new String[0] : text.split("&")) {
            int at = pair.indexOf('=');
            if (at > 0) {
                form.put(URLDecoder.decode(pair.substring(0, at), UTF_8), URLDecoder.decode(pair.substring(at + 1), UTF_8));
            }
        }
        return form;
    }

    private static void answer(HttpExchange exchange, int status, Object value) throws IOException {
        send(exchange, status, "application/json; charset=utf-8", Json.write(value).getBytes(UTF_8));
    }

    private static void send(HttpExchange exchange, int status, String type, byte[] bytes) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    private static void file(HttpExchange exchange, String path) throws IOException {
        String name = path.contains(".") ? path.substring(1) : "index.html";
        try (InputStream file = name.contains("..") ? null : WebServer.class.getResourceAsStream("/site/" + name)) {
            if (file == null) {
                answer(exchange, 404, new Problem("Këtu nuk ka asgjë."));
                return;
            }
            byte[] bytes = file.readAllBytes();
            exchange.getResponseHeaders().set("Content-Type", TYPES.getOrDefault(name.substring(name.lastIndexOf('.') + 1), "application/octet-stream"));
            exchange.getResponseHeaders().set("Cache-Control", name.startsWith("assets/") ? "public, max-age=31536000, immutable" : "no-cache");
            boolean isHead = exchange.getRequestMethod().equals("HEAD");
            exchange.sendResponseHeaders(200, isHead ? -1 : bytes.length);
            if (!isHead) {
                exchange.getResponseBody().write(bytes);
            }
        }
    }
}
