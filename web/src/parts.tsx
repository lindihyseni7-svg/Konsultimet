import { useState, useSyncExternalStore, type ComponentProps, type ReactNode } from "react";
import { ask } from "./api";
import { setLanguage, useWords } from "./words";

export const cx = (...all: (string | false | null | undefined)[]) => all.filter(Boolean).join(" ");
const listen = (tell: () => void) => { addEventListener("popstate", tell); return () => removeEventListener("popstate", tell); };
export const usePath = () => useSyncExternalStore(listen, () => location.pathname);
export function go(path: string) { history.pushState(null, "", path); dispatchEvent(new PopStateEvent("popstate")); scrollTo(0, 0); }
export const Link = ({ href, ...rest }: ComponentProps<"a"> & { href: string }) => <a href={href} {...rest} onClick={(event) => { if (event.ctrlKey || event.metaKey || event.shiftKey) return; event.preventDefault(); go(href); }} />;
export const Logo = () => <span className="inline-flex items-center gap-2.5 text-[22px] font-bold tracking-tight"><svg viewBox="5 9 22 15" className="h-6" aria-hidden><path d="M6 10h20v4a2.500 2.500 0 0 0 0 5v4H6v-4a2.500 2.500 0 0 0 0-5z" className="fill-sun" /><path d="M12 16.500l3 3 5-6" fill="none" stroke="#0c4650" strokeWidth="2.600" /></svg>Konsultimet</span>;
const github = "https://github.com/lindihyseni7-svg/konsultimet";
/** Opens an own little faculty and goes there. */
export function OpenDemo({ className, children }: { className?: string; children: ReactNode }) {
  const { said, t } = useWords(), [state, setState] = useState<"" | "busy" | (string & {})>("");
  const open = async () => { setState("busy"); try { const { code } = await ask<{ code: string }>("worlds", {}); setState(""); go(`/demo/${code}`); } catch (error) { setState((error as Error).message); } };
  return <span className="inline-grid gap-2"><button type="button" disabled={state === "busy"} onClick={() => void open()} className={cx("btn", className)}>{state === "busy" ? t("Po hapet", "Opening") : children}</button>{state && state !== "busy" && <span role="alert" className="font-semibold">{said(state)}</span>}</span>;
}
export function Frame({ children }: { children: ReactNode }) {
  const { language, t } = useWords();
  return <>
    <a href="#main" className="sr-only z-50 bg-ink px-4 py-2 text-white focus:not-sr-only focus:fixed">{t("Te përmbajtja", "Skip to the content")}</a>
    <header className="dark-part relative z-20 bg-teal text-white"><div className="wrap flex h-16 items-center gap-6"><Link href="/" aria-label="Konsultimet"><Logo /></Link><div className="ml-auto flex items-center gap-5"><a href={github} className="font-semibold underline-offset-4 hover:underline max-sm:hidden">GitHub</a><div role="group" aria-label={t("Gjuha", "Language")} className="flex rounded-lg bg-teal-deep p-1 text-sm font-bold">{(["sq", "en"] as const).map((one) => <button key={one} type="button" aria-pressed={language === one} onClick={() => setLanguage(one)} className={cx("h-8 rounded-md px-3", language === one && "bg-white text-teal")}>{one === "sq" ? "Shqip" : "English"}</button>)}</div></div></div></header>
    <main id="main" tabIndex={-1} className="min-h-[calc(100svh-64px)] outline-none">{children}</main>
    <footer className="dark-part bg-teal-deep py-10 text-[#c5dcde]"><div className="wrap flex flex-wrap items-end justify-between gap-6"><p className="max-w-xl">{t("Ndërtuar nga Arlind Hyseni, student i shkencave kompjuterike në Prishtinë. Filloi si projekt i fakultetit për sisteme të shpërndara.", "Built by Arlind Hyseni, a computer science student in Prishtina. It began as a university project about distributed systems.")}</p><nav aria-label={t("Më shumë", "More")} className="flex gap-6 font-bold"><a href={github} className="hover:text-white">{t("Kodi në GitHub", "Code on GitHub")}</a><a href="https://arlindhyseni.online" className="hover:text-white">Portfolio</a></nav></div></footer>
  </>;
}
