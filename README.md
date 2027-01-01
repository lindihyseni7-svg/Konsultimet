# Konsultimet

200 students. One free slot. Everybody presses in the same moment, and exactly one gets it.

<a href="https://konsultimet.onrender.com"><img src="docs/live.svg" alt="Open the live site" width="330"></a>

*The free server sleeps when nobody uses it, so the first page can need up to a minute to load. After that it is fast. No account needed.*

![200 little students run to one door, after a real race on the server](docs/race.webp)

Konsultimet manages the consultation hours of professors. It began as a desktop program for a course about distributed systems at the University of Prishtina (Java sockets, JavaFX, SQLite). Now the same rules also run as a website, in Albanian and in English.

## Try the race

On the start page you book together with 199 others. The server really starts 200 threads against a new database, and you choose how the slot is protected:

| | What happens |
| --- | --- |
| `synchronized` | One thread after the other may check and write. Exactly one gets the slot. |
| Unique index | Everybody tries, and the database refuses the second row. Exactly one gets the slot, and it is faster. |
| No protection | Check and write are two steps, and others come between them. Several students get the same slot. |

The times and the winners come from the run. Without protection the result is different each time, and sometimes it even looks right. That is what makes this bug dangerous.

## The calendar

![A student on the left, a professor on the right, in the same moment](docs/demo.webp)

- **Live.** When somebody books, publishes or cancels, all open browsers show it at once.
- **Waiting list.** A slot that becomes free goes to the first in line, in the same step. Who already has three bookings is skipped.
- **Rules.** At most three active bookings. Students cancel or move until two hours before. Slots of one professor can’t overlap.
- **Answers.** Professors confirm or decline, and both sides get a notice. Bookings can be saved as `.ics`.

Each visitor of the demo gets a small faculty with an own database. The link works on a second device. Its calendar moves with the date: past days leave, and there are always slots for the next five working days.

## How it works

```
src/server/Service.java     all rules, used by both programs
src/server/Database.java    SQLite, tables, passwords
src/server/ServerMain.java  the desktop server: sockets and serialized objects
src/client/                 the desktop client (JavaFX)
src/loadtest/LoadTest.java  the test of the course: 3 clients, 10 parallel requests, broken input
src/web/Race.java           200 threads, one slot
src/web/World.java          one little faculty for one visitor
src/web/WebServer.java      the website, on the HTTP server that Java brings along
web/                        the pages: React, TypeScript, Vite
```

A slot is protected twice: every method that changes bookings is `synchronized`, and the index `one_active_booking` in the database refuses a second active booking even if the program is wrong.

**Security.** Passwords of the desktop program are stored with PBKDF2 and a random salt. Older SHA-256 entries are replaced at the next login. The socket server accepts only the classes of its own protocol, because reading any serialized object would be dangerous. Roles are checked on the server.

## Run it

You need Java 21, Maven and Node 22.

```bash
cd web && npm ci && npm run build && cd .. && mvn package
```

```bash
java -jar target/konsultimet.jar
```

Then open http://localhost:5200. Or with Docker: `docker build -t konsultimet . && docker run -p 5200:5200 konsultimet`.

The desktop program on Windows: put JavaFX into `JAVAFX_HOME`, a JDK into `JAVA_HOME`, and start `start.bat`. The accounts for trying it are `prof1` / `prof123` and `stud1` / `stud123`.

## Tests

- `mvn test`: the waiting list, the rules, old passwords, 200 threads with both protections, and that the race **without** protection really fails.
- `npm run e2e` in `web`: two devices, booking, lines, roles, axe and phone size in both languages.
- `loadtest.LoadTest` against the desktop server. All of this runs in CI.

## Put it online

`render.yaml` describes a free web service on Render, without an external database and without settings.

## What it can’t do

- The website is a demo without accounts. Everybody with the link can act as any person in that little faculty.
- Its bookings are kept only while the server runs. After a restart the same link opens a fresh calendar.
- The desktop protocol isn’t encrypted. Use it only in a network that you trust.
- `synchronized` protects one server. With several servers only the index in the database would help.
- On a free server the first visit takes up to a minute, and a race is slower.

## License

[MIT License](LICENSE). Created by [Arlind Hyseni](https://arlindhyseni.online).
