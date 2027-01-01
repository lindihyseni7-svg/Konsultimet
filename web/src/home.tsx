import { useState } from "react";
import { ask, type Guard, type Race } from "./api";
import { Crowd } from "./crowd";
import { cx, OpenDemo } from "./parts";
import { useWords } from "./words";

const code: Record<Guard, string> = {
  LOCK: `public synchronized int book(User student, int slotId) {
    if (isBooked(slotId))
        throw new BusinessException("Termini është i zënë.");
    return db.insert("INSERT INTO bookings …");
}`,
  INDEX: `CREATE UNIQUE INDEX one_active_booking
    ON bookings(slot_id)
    WHERE status IN ('PENDING','CONFIRMED')`,
  NONE: `if (db.query("… WHERE slot_id=?", slot).isEmpty())
    // 199 others are here at the same time
    db.insert("INSERT INTO bookings …");`,
};
export function Home() {
  const { t, said } = useWords(), [guard, setGuard] = useState<Guard>("LOCK"), [race, setRace] = useState<Race | null>(null), [state, setState] = useState<"idle" | "asking" | "running" | "done">("idle"), [problem, setProblem] = useState("");
  const names: Record<Guard, string> = { LOCK: t("Me synchronized", "With synchronized"), INDEX: t("Me indeks unik", "With a unique index"), NONE: t("Pa mbrojtje", "No protection") };
  const begin = async () => { setState("asking"); setProblem(""); try { setRace(await ask<Race>("race", { guard })); setState("running"); } catch (error) { setProblem((error as Error).message); setState("idle"); } };
  const mine = race?.runners[0], place = race && mine ? [...race.runners].sort((a, b) => a.start + a.took - b.start - b.took).findIndex((one) => one.number === 1) + 1 : 0, features: [string, string][] = [
    [t("Lista e pritjes ecën vetë", "The waiting list moves by itself"), t("Kur dikush anulon, terminin e merr i pari në radhë në të njëjtin çast. Kush i ka tashmë tre rezervime, kapërcehet.", "When somebody cancels, the first in line gets the slot in the same moment. Who already has three bookings is skipped.")],
    [t("Të gjithë e shohin menjëherë", "Everybody sees it at once"), t("Çdo ndryshim shkon te shfletuesit e hapur, pa e rifreskuar faqen.", "Every change goes to all open browsers, without loading the page again.")],
    [t("Rregulla të drejta", "Fair rules"), t("Më së shumti tre rezervime aktive. Anulimi dhe zhvendosja lejohen deri dy orë para terminit.", "Three active bookings at most. Cancelling and moving is allowed until two hours before.")],
    [t("Në kalendarin e telefonit", "In the calendar of your phone"), t("Çdo rezervim shkarkohet si skedar .ics.", "Every booking can be saved as an .ics file.")],
  ], questions: [string, string][] = [
    [t("A është gara e vërtetë?", "Is the race real?"), t("Po. Serveri hap 200 thread-e dhe një databazë të re SQLite, i lëshon të gjithë përnjëherë dhe numëron rreshtat që u ruajtën. Animacioni tregon radhën e matur, por më ngadalë.", "Yes. The server starts 200 threads and a new SQLite database, lets all of them go at once, and counts the rows that were saved. The animation shows the measured order, only slower.")],
    [t("Pse ndonjëherë edhe pa mbrojtje fiton vetëm një?", "Why does sometimes only one win without protection?"), t("Sepse gabimi varet nga rasti. Pikërisht kjo e bën të rrezikshëm: në prova punon, e dështon kur ka njerëz.", "Because this bug depends on luck. That is what makes it dangerous: it works when you try it, and fails when people come.")],
    [t("Ku është programi i fakultetit?", "Where is the university program?"), t("Në të njëjtin depo në GitHub. Klienti JavaFX dhe faqja përdorin të njëjtën klasë Service, me të njëjtat rregulla.", "In the same repository on GitHub. The JavaFX client and this page use the same Service class, with the same rules.")],
    [t("A mund ta përdorë një fakultet?", "Can a faculty use it?"), t("Jo ende. Faqja është një demo pa llogari, dhe rezervimet humbin kur serveri niset përsëri. Programi desktop ka hyrje me fjalëkalim.", "Not yet. The website is a demo without accounts, and its bookings are lost when the server starts again. The desktop program has logins with passwords.")],
  ];
  return <>
    <section className="dark-part relative isolate overflow-clip bg-teal text-white"><Crowd race={race} onShown={() => setState("done")} /><div className="wrap pointer-events-none flex min-h-[690px] items-center py-10 max-[900px]:min-h-[1010px] max-[900px]:items-start"><div className="pointer-events-auto max-w-[530px]">
      <h1 className="text-[54px] sm:text-[84px]">{t("200 studentë. Një termin.", "200 students. One free slot.")}</h1><p className="mt-5 text-lg">{t("Të gjithë shtypin në të njëjtin çast. Konsultimet ia jep terminin saktësisht njërit. Provoje me 200 thread-e të vërteta.", "Everybody presses in the same moment. Konsultimet gives the slot to exactly one of them. Try it with 200 real threads.")}</p>
      <fieldset className="mt-6"><legend className="mb-2 font-bold">{t("Si mbrohet termini?", "How is the slot protected?")}</legend><div className="inline-flex flex-wrap gap-1 rounded-xl bg-teal-deep p-1">{(["LOCK", "INDEX", "NONE"] as const).map((one) => <label key={one} className={cx("rounded-lg px-3 py-2 text-[15px] font-semibold has-focus-visible:outline-3 has-focus-visible:outline-sun", guard === one && (one === "NONE" ? "bg-red" : "bg-white text-teal"))}><input type="radio" name="guard" className="sr-only" checked={guard === one} onChange={() => setGuard(one)} />{names[one]}</label>)}</div></fieldset>
      <button type="button" disabled={state === "asking" || state === "running"} onClick={() => void begin()} className="btn mt-5 min-h-14 bg-sun px-7 text-lg text-ink hover:bg-sun-deep">{state === "asking" ? t("Thread-et po vrapojnë", "The threads are running") : state === "done" ? t("Edhe një herë", "Once more") : t("Rezervo bashkë me 199 të tjerë", "Book together with 199 others")}</button>
      <div aria-live="polite" className="mt-5 min-h-24">{problem && <p role="alert" className="font-semibold text-sun">{said(problem)}</p>}{state === "done" && race && mine && <div className="animate-[rise_.4s]"><p className="text-2xl font-bold">{race.saved === 1 ? (mine.isWinner ? t("Termini është i yti!", "The slot is yours!") : t("Saktësisht një e mori.", "Exactly one got it.")) : t(`${race.saved} studentë kanë të njëjtin termin.`, `${race.saved} students have the same slot.`)}</p><p className="mt-1">{t(`Ti ishe i ${place}-ti me përgjigje, pas ${Math.max(1, Math.round(mine.took))} ms. Serveri i mbaroi të 200 kërkesat për ${Math.round(race.ms)} ms.`, `You were number ${place} to get an answer, after ${Math.max(1, Math.round(mine.took))} ms. The server finished all 200 requests in ${Math.round(race.ms)} ms.`)}{race.guard === "NONE" && race.saved === 1 && ` ${t("Këtë herë pati fat. Provo përsëri.", "This time it was luck. Try again.")}`}</p></div>}</div>
    </div></div></section>

    <section aria-labelledby="why" className="bg-paper py-20 md:py-28"><div className="wrap grid grid-cols-[minmax(0,1fr)] gap-12 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.3fr)]"><div><h2 id="why" className="text-4xl md:text-6xl">{t("Dy hapa, dhe midis tyre 199 të tjerë", "Two steps, and 199 others between them")}</h2><p className="mt-6 text-lg">{t("“A është i lirë?” dhe “shkruaje” janë dy hapa. Nëse të tjerët hyjnë midis tyre, të gjithë e shohin të lirë. Prandaj kontrolli dhe shkrimi duhet të bëhen si një hap i vetëm, dhe databaza e ruan rregullin edhe kur programi gabon.", "“Is it free?” and “write it down” are two steps. When others come between them, all of them see a free slot. So both must become one step, and the database keeps the rule even when the program is wrong.")}</p></div>
      <div className="grid min-w-0 grid-cols-[minmax(0,1fr)] gap-5">{(["NONE", "LOCK", "INDEX"] as const).map((one) => <figure key={one}><figcaption className={cx("mb-1.5 font-bold", one === "NONE" && "text-red")}>{names[one]}</figcaption><pre tabIndex={0} className={cx("overflow-x-auto rounded-xl p-4 text-[13.5px] leading-relaxed", one === "NONE" ? "bg-red-pale" : "bg-air")}><code>{code[one]}</code></pre></figure>)}</div></div></section>

    <section aria-labelledby="demo" className="bg-sun py-20 md:py-28"><div className="wrap grid items-end gap-8 lg:grid-cols-2"><h2 id="demo" className="text-4xl md:text-6xl">{t("Student dhe profesor, përkrah njëri-tjetrit", "Student and professor, side by side")}</h2><div><p className="text-lg">{t("Hap një fakultet të vogël vetëm për vete. Rezervo majtas dhe shiko si del djathtas. Mund ta hapësh edhe në telefon.", "Open a small faculty of your own. Book on the left, and watch it appear on the right. You can open it on your phone as well.")}</p><p className="mt-6"><OpenDemo className="bg-teal text-white hover:bg-teal-deep">{t("Hape demon", "Open the demo")}</OpenDemo></p></div></div></section>

    <section aria-labelledby="more" className="py-20 md:py-28"><div className="wrap"><h2 id="more" className="text-4xl md:text-6xl">{t("Pa e pyetur kush është i pari te dera", "No more asking who was first at the door")}</h2><ul className="mt-12 grid gap-x-14 gap-y-10 md:grid-cols-2">{features.map(([name, text]) => <li key={name}><h3 className="text-2xl">{name}</h3><p className="mt-2 max-w-lg text-soft">{text}</p></li>)}</ul></div></section>

    <section aria-labelledby="questions" className="bg-paper py-20 md:py-28"><div className="wrap grid gap-10 lg:grid-cols-[minmax(0,1fr)_minmax(0,1.7fr)]"><h2 id="questions" className="text-4xl md:text-6xl">{t("Pyetje", "Questions")}</h2><div className="border-t border-line">{questions.map(([question, answer]) => <details key={question} className="group border-b border-line"><summary className="flex list-none justify-between gap-6 py-5 text-lg font-bold [&::-webkit-details-marker]:hidden">{question}<span aria-hidden className="text-2xl text-teal-mid transition-transform group-open:rotate-45">+</span></summary><p className="max-w-2xl pb-6 text-soft">{answer}</p></details>)}</div></div></section>
  </>;
}
