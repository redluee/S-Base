import { describe, expect, it } from "bun:test";
import { t } from "@/lib/lang";
import { displayName, greetingKey, longDate } from "./greeting";
import { commandsFor, filterCommands } from "./shortcuts";
import { signalsFrom } from "./signals";

describe("signalsFrom", () => {
  it("is empty without modules or without anything to report", () => {
    expect(signalsFrom({})).toEqual([]);
    expect(signalsFrom({ todo: { open: 3, overdue: 0, today: 0, tasks: [] }, minecraft: { servers: [] } })).toEqual([]);
  });

  it("puts urgent signals first and uses the singular", () => {
    const signals = signalsFrom({
      todo: { open: 3, overdue: 1, today: 2, tasks: [] },
      cashflow: { openTotal: 10, openCount: 1, overdueCount: 1, paidTotal: 0, korLevel: "ok", months: [] },
      minor: { sprint: null, progress: 0, daysUntilShowAndGrow: 0 },
      minecraft: { servers: [{ slug: "a", name: "A", online: true, players: 2 }] },
    });
    expect(signals.map((signal) => signal.text)).toEqual([
      "1 taak te laat",
      "1 factuur te laat",
      "2 taken voor vandaag",
      "Show & Grow is vandaag",
      "2 spelers online",
    ]);
    expect(signals.map((signal) => signal.urgent)).toEqual([true, true, false, false, false]);
  });

  it("only mentions Show & Grow in its last week", () => {
    const minor = (daysUntilShowAndGrow: number) => signalsFrom({ minor: { sprint: null, progress: 0, daysUntilShowAndGrow } });
    expect(minor(7)).toHaveLength(1);
    expect(minor(8)).toHaveLength(0);
    expect(minor(-1)).toHaveLength(0);
  });
});

describe("greeting", () => {
  it("follows Amsterdam time", () => {
    expect(greetingKey(new Date("2026-01-10T04:30:00Z"))).toBe("dashboard.greeting.night");
    expect(greetingKey(new Date("2026-01-10T05:00:00Z"))).toBe("dashboard.greeting.morning");
    expect(greetingKey(new Date("2026-07-10T10:00:00Z"))).toBe("dashboard.greeting.afternoon");
    expect(greetingKey(new Date("2026-01-10T17:00:00Z"))).toBe("dashboard.greeting.evening");
  });

  it("capitalizes the date and the name", () => {
    expect(longDate(new Date("2026-01-10T12:00:00Z"))).toBe("Zaterdag 10 januari");
    expect(displayName("tester")).toBe("Tester");
  });
});

describe("command menu", () => {
  it("offers only what the user may open, with a label for every page", () => {
    const commands = commandsFor(["recipes", "minecraft:monitor"]);
    expect(new Set(commands.map((command) => command.module.id))).toEqual(new Set(["recipes", "minecraft"]));
    for (const command of commandsFor(["finance", "workout", "cashflow", "recipes", "minor", "resume"])) {
      expect(command.label.startsWith("dashboard.")).toBe(false);
    }
  });

  it("lists modules without a query and matches every word otherwise", () => {
    const commands = commandsFor(["recipes", "cashflow"]);
    expect(filterCommands(commands, " ").map((command) => command.id)).toEqual(["cashflow", "recipes"]);
    expect(filterCommands(commands, "nieuwe fact")[0].href).toBe("/cashflow/invoices/new");
    expect(filterCommands(commands, "factuur nieuwe")[0].href).toBe("/cashflow/invoices/new");
    expect(filterCommands(commands, "bestaat niet")).toEqual([]);
    expect(t("dashboard.search.empty", { query: "x" })).toContain("x");
  });
});

describe("photos on the dashboard", () => {
  it("mentions moments that wait for the user, and only then", () => {
    const photos = (suggestions: number) => signalsFrom({ photos: { assets: 3, suggestions, latest: null } });
    expect(photos(0)).toEqual([]);
    expect(photos(2).map((signal) => signal.text)).toEqual(["2 momenten wachten op jou"]);
  });
});
