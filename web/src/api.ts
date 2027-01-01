export type Guard = "LOCK" | "INDEX" | "NONE";
export type Runner = { number: number; start: number; took: number; isWinner: boolean };
export type Race = { guard: Guard; saved: number; ms: number; runners: Runner[] };
export type Person = { id: number; name: string; role: "STUDENT" | "PROFESSOR" };
export type Booking = { id: number; slotId: number; student: string; professor: string; start: string; status: "PENDING" | "CONFIRMED" | "CANCELLED" | "REJECTED" };
export type Slot = { id: number; professorId: number; professor: string; start: string; end: string; isBooked: boolean; waiting: number; isWaiting: boolean; booking?: Booking };
export type View = { me: Person; people: Person[]; slots: Slot[]; bookings: Booking[]; news: { id: number; text: string }[] };

/** Errors come in Albanian, and the page translates them. */
export async function ask<T>(path: string, form?: Record<string, string | number>): Promise<T> {
  let answer: Response; try { answer = await fetch(`/api/${path}`, form ? { method: "POST", body: new URLSearchParams(Object.entries(form).map(([name, value]) => [name, String(value)])) } : {}); } catch { throw new Error("Gabim: serveri nuk përgjigjet."); }
  const body = (await answer.json().catch(() => null)) as (T & { error?: string }) | null; if (!answer.ok || !body) throw new Error(body?.error ?? "Gabim: provo përsëri."); return body;
}
