import { describe, expect, it } from "bun:test";
import { propertiesToSettings, settingsToProperties, templateSettings } from "./useServerSettings";

const base = {
  motd: "",
  serverPort: "",
  maxPlayers: "",
  onlineMode: true,
  whiteList: false,
  gamemode: "survival",
  difficulty: "normal",
  pvp: true,
  hardcore: false,
  allowFlight: false,
  enableCommandBlock: false,
  doFireTick: true,
  levelName: "",
  levelSeed: "1234",
  levelType: "minecraft:normal",
  generateStructures: true,
  allowNether: true,
  spawnMonsters: true,
  spawnAnimals: true,
  viewDistance: "",
  simulationDistance: "",
};

describe("settingsToProperties", () => {
  it("fills blanks with the server defaults and writes booleans as strings", () => {
    const props = settingsToProperties(base, "Hangout", { includeSeed: true });
    expect(props).toMatchObject({
      motd: "A Minecraft Server: Hangout",
      "server-port": "25565",
      "max-players": "20",
      "level-name": "world",
      "level-seed": "1234",
      "online-mode": "true",
      hardcore: "false",
    });
  });

  it("leaves the seed out for templates", () => {
    expect(settingsToProperties(base, "T", { includeSeed: false })).not.toHaveProperty("level-seed");
  });
});

describe("propertiesToSettings", () => {
  it("is the inverse of settingsToProperties", () => {
    const filled = {
      ...base,
      motd: "Hi",
      serverPort: "25570",
      maxPlayers: "7",
      levelName: "nether-world",
      viewDistance: "12",
      simulationDistance: "8",
      onlineMode: false,
      whiteList: true,
      hardcore: true,
      pvp: false,
    };
    expect(propertiesToSettings(settingsToProperties(filled, "T", { includeSeed: true }))).toEqual(filled);
  });

  it("only returns what the template sets and reads the old fire tick key", () => {
    expect(propertiesToSettings({ difficulty: "hard", doFireTick: "false", motd: "" })).toEqual({
      difficulty: "hard",
      doFireTick: false,
    });
  });
});

describe("templateSettings", () => {
  const template = settingsToProperties({ ...base, serverPort: "25570" }, "Survival basis", { includeSeed: false });

  it("does not give the server a message with the name of the template", () => {
    expect(templateSettings("Survival basis", template)).toMatchObject({ motd: "", serverPort: "25570" });
    expect(templateSettings("Survival basis", { ...template, motd: "Welkom!" }).motd).toBe("Welkom!");
  });

  it("starts from the defaults for what the template does not set", () => {
    expect(templateSettings("Leeg", {})).toEqual(templateSettings("Leeg", { "max-players": "20" }));
  });
});
