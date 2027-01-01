import AxeBuilder from "@axe-core/playwright";
import { expect, test, type Page } from "@playwright/test";

test.beforeEach(({ page }) => { page.on("pageerror", (error) => { throw error; }); page.on("console", (message) => { if (message.type() === "error" && !message.text().includes("status of 4")) throw new Error(message.text()); }); });
/** Colours and little animations first have to finish. */
const clean = async (page: Page) => { await page.waitForTimeout(700); const { violations } = await new AxeBuilder({ page }).analyze(); expect(violations.map(({ id, nodes }) => `${id} ${nodes[0]?.html}`)).toEqual([]); };
const open = async (page: Page) => { await page.goto("/"); await page.getByRole("button", { name: "Open the demo" }).click(); await expect(page).toHaveURL(/demo/); return { student: page.getByRole("region", { name: "Student" }), professor: page.getByRole("region", { name: "Professor" }) }; };

test("200 race for one slot, with and without protection", async ({ page }) => {
  await page.goto("/"); await page.getByRole("button", { name: "Book together with 199 others" }).click(); await expect(page.getByText(/Exactly one got it|The slot is yours/)).toBeVisible({ timeout: 25_000 });
  const race = async (guard: string) => (await (await page.request.post("/api/race", { form: { guard } })).json()) as { saved: number; runners: { isWinner: boolean }[] }; const index = await race("INDEX"); expect(index.saved).toBe(1); expect(index.runners).toHaveLength(200);
  await expect.poll(async () => (await race("NONE")).saved, { timeout: 20_000 }).toBeGreaterThan(1); expect((await page.request.post("/api/race", { form: { guard: "WRONG" } })).status()).toBe(400);
});

test("book, wait in line, decline, and the next one gets the slot", async ({ page }) => {
  const { student, professor } = await open(page), free = student.getByRole("button", { name: /Arben Krasniqi, free/ }).first(); await free.click(); const name = (await free.locator(".sr-only").textContent())!.split(", Prof.")[0]!; await student.getByRole("button", { name: "Book it" }).click(); await expect(professor.getByText(/Arta Gashi asked for slot/)).toBeVisible();
  const here = student.getByRole("button", { name: new RegExp(`^${name}, Prof. Arben`) }), there = professor.getByRole("button", { name: new RegExp(`^${name}, `) }); await student.getByLabel("You are").selectOption({ label: "Jeta Kelmendi" }); await here.click(); await student.getByRole("button", { name: "Get in line" }).click(); await expect(student.getByText(/In line: 1/)).toBeVisible();
  await there.click(); await expect(professor.getByRole("paragraph").filter({ hasText: "Arta Gashi, waiting for a yes" })).toBeVisible(); await clean(page); await professor.getByRole("button", { name: "Decline", exact: true }).click(); await expect(professor.getByRole("paragraph").filter({ hasText: "Jeta Kelmendi, waiting for a yes" })).toBeVisible(); await expect(student.getByText(/became free and is yours now/)).toBeVisible();
  await professor.getByRole("button", { name: "Confirm", exact: true }).click(); await expect(here).toHaveAccessibleName(/confirmed/); const download = page.waitForEvent("download"); await student.getByRole("link", { name: "To my calendar" }).click(); expect((await download).suggestedFilename()).toBe("konsultimi.ics");
  await student.getByRole("button", { name: "Move", exact: true }).click(); await student.getByRole("button", { name: /Drita Berisha, free/ }).first().click(); await expect(there).toHaveAccessibleName(/free/);
});

test("a late answer for one person never lands in the calendar of another", async ({ page }) => {
  const { student } = await open(page); await student.getByRole("button", { name: /Arben Krasniqi, free/ }).first().click(); await page.route(/user=3$/, async (route) => { await new Promise((done) => setTimeout(done, 700)); await route.continue(); });
  await student.getByRole("button", { name: "Book it" }).click(); await page.waitForTimeout(200); await student.getByLabel("You are").selectOption({ label: "Jeta Kelmendi" }); await page.waitForTimeout(1200); await expect(student.getByRole("button", { name: /waiting for a yes/ })).toHaveCount(0);
});

test("an old link works again after the server has forgotten it", async ({ page }) => {
  await page.goto("/demo/abcdef12345"); await expect(page.getByRole("region", { name: "Student" }).getByRole("button", { name: /free/ }).first()).toBeVisible();
});

test("publish and delete a slot, seen on a second device", async ({ page, browser }) => {
  const { professor } = await open(page), phone = await (await browser.newContext({ viewport: { width: 390, height: 844 }, locale: "sq-AL" })).newPage(); await phone.goto(page.url()); await expect(phone.getByRole("heading", { name: "Fakulteti yt i vogël" })).toBeVisible();
  await professor.getByRole("button", { name: /^New slot.*16:00/ }).first().click(); await professor.getByRole("button", { name: "Publish 30 minutes" }).click(); const mine = phone.getByRole("button", { name: /ora 16:00, Prof. Arben Krasniqi, i lirë/ }); await expect(mine).toBeVisible(); await clean(phone);
  await professor.getByRole("button", { name: /16:00, Prof/ }).click(); await professor.getByRole("button", { name: "Delete the slot" }).click(); await expect(mine).toBeHidden();
});

test("the server refuses what a role may not do", async ({ page }) => {
  await open(page); const code = page.url().split("/").at(-1)!, act = async (what: string, form: Record<string, string>) => (await page.request.post(`/api/worlds/${code}/${what}`, { form })).status(); expect(await act("publish", { user: "3", start: "2099-01-01T10:00", minutes: "30" })).toBe(409); expect(await act("book", { user: "1", id: "1" })).toBe(409); expect(await act("book", { user: "x", id: "1" })).toBe(400); expect(await act("wrong", { user: "3" })).toBe(400); await page.goto("/demo/none"); await expect(page.getByText("This demo doesn’t exist")).toBeVisible();
});

for (const width of [1280, 390]) test(`pages are accessible and fit at ${width}, in both languages`, async ({ page }) => {
  await page.setViewportSize({ width, height: 844 }); await page.goto("/"); for (const language of ["Shqip", "English"]) { await page.getByRole("button", { name: language }).click(); await clean(page); expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0); }
  await open(page); await clean(page); expect(await page.evaluate(() => document.documentElement.scrollWidth - innerWidth)).toBeLessThanOrEqual(0);
});
