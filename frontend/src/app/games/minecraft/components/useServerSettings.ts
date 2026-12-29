import { useState } from "react";
import { DEFAULT_SERVER_PORT, defaultMotd } from "@backend/shared/minecraft";

export type ServerSettings = ReturnType<typeof useServerSettings>;

const DEFAULT_SETTINGS = {
  motd: "",
  serverPort: String(DEFAULT_SERVER_PORT),
  maxPlayers: "20",
  onlineMode: true,
  whiteList: false,
  gamemode: "survival",
  difficulty: "normal",
  pvp: true,
  hardcore: false,
  allowFlight: false,
  enableCommandBlock: false,
  doFireTick: true,
  levelName: "world",
  levelSeed: "",
  levelType: "minecraft:normal",
  generateStructures: true,
  allowNether: true,
  spawnMonsters: true,
  spawnAnimals: true,
  viewDistance: "10",
  simulationDistance: "10",
};

type SettingsValues = typeof DEFAULT_SETTINGS;

const flag = (value: boolean) => (value ? "true" : "false");

export function settingsToProperties(
  s: SettingsValues,
  serverName: string,
  { includeSeed }: { includeSeed: boolean },
): Record<string, string> {
  return {
    motd: s.motd || defaultMotd(serverName),
    "server-port": s.serverPort || String(DEFAULT_SERVER_PORT),
    "max-players": s.maxPlayers || "20",
    "online-mode": flag(s.onlineMode),
    "white-list": flag(s.whiteList),
    gamemode: s.gamemode,
    difficulty: s.difficulty,
    pvp: flag(s.pvp),
    hardcore: flag(s.hardcore),
    "allow-flight": flag(s.allowFlight),
    "enable-command-block": flag(s.enableCommandBlock),
    "do-fire-tick": flag(s.doFireTick),
    "level-name": s.levelName || "world",
    ...(includeSeed ? { "level-seed": s.levelSeed } : {}),
    "level-type": s.levelType,
    "generate-structures": flag(s.generateStructures),
    "allow-nether": flag(s.allowNether),
    "spawn-monsters": flag(s.spawnMonsters),
    "spawn-animals": flag(s.spawnAnimals),
    "view-distance": s.viewDistance || "10",
    "simulation-distance": s.simulationDistance || "10",
  };
}

const TEXT_KEYS = {
  motd: "motd",
  serverPort: "server-port",
  maxPlayers: "max-players",
  gamemode: "gamemode",
  difficulty: "difficulty",
  levelName: "level-name",
  levelSeed: "level-seed",
  levelType: "level-type",
  viewDistance: "view-distance",
  simulationDistance: "simulation-distance",
} as const;

const FLAG_KEYS = {
  onlineMode: "online-mode",
  whiteList: "white-list",
  pvp: "pvp",
  hardcore: "hardcore",
  allowFlight: "allow-flight",
  enableCommandBlock: "enable-command-block",
  doFireTick: "do-fire-tick",
  generateStructures: "generate-structures",
  allowNether: "allow-nether",
  spawnMonsters: "spawn-monsters",
  spawnAnimals: "spawn-animals",
} as const;

export function propertiesToSettings(props: Record<string, string>): Partial<SettingsValues> {
  const known = props["do-fire-tick"] === undefined && props.doFireTick ? { ...props, "do-fire-tick": props.doFireTick } : props;
  const present = (keys: Record<string, string>, read: (value: string) => string | boolean) =>
    Object.entries(keys).flatMap(([setting, key]) => (known[key] ? [[setting, read(known[key])]] : []));
  return Object.fromEntries([
    ...present(TEXT_KEYS, (value) => value),
    ...present(FLAG_KEYS, (value) => value !== "false"),
  ]);
}

/** The form for a server made from a template. A message that only names the template is left out: the server has its own name. */
export function templateSettings(templateName: string, props: Record<string, string>): SettingsValues {
  const settings = { ...DEFAULT_SETTINGS, ...propertiesToSettings(props) };
  return settings.motd === defaultMotd(templateName) ? { ...settings, motd: "" } : settings;
}

export function useServerSettings() {
  const [activeSettingsTab, setActiveSettingsTab] = useState<"general" | "gameplay" | "world" | "performance">("general");
  const [values, setValues] = useState(DEFAULT_SETTINGS);
  const setter =
    <K extends keyof SettingsValues>(key: K) =>
    (value: SettingsValues[K]) =>
      setValues((prev) => ({ ...prev, [key]: value }));

  return {
    ...values,
    activeSettingsTab,
    setActiveSettingsTab,
    startFromTemplate: (templateName: string, props: Record<string, string>) =>
      setValues(templateSettings(templateName, props)),
    reset: () => setValues(DEFAULT_SETTINGS),
    setMotd: setter("motd"),
    setServerPort: setter("serverPort"),
    setMaxPlayers: setter("maxPlayers"),
    setOnlineMode: setter("onlineMode"),
    setWhiteList: setter("whiteList"),
    setGamemode: setter("gamemode"),
    setDifficulty: setter("difficulty"),
    setPvp: setter("pvp"),
    setHardcore: setter("hardcore"),
    setAllowFlight: setter("allowFlight"),
    setEnableCommandBlock: setter("enableCommandBlock"),
    setDoFireTick: setter("doFireTick"),
    setLevelName: setter("levelName"),
    setLevelSeed: setter("levelSeed"),
    setLevelType: setter("levelType"),
    setGenerateStructures: setter("generateStructures"),
    setAllowNether: setter("allowNether"),
    setSpawnMonsters: setter("spawnMonsters"),
    setSpawnAnimals: setter("spawnAnimals"),
    setViewDistance: setter("viewDistance"),
    setSimulationDistance: setter("simulationDistance"),
  };
}
