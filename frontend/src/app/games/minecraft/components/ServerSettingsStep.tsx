import { Settings, Swords, Globe, Gauge } from "lucide-react";
import { Input } from "@/components/ui/input";
import { Label, LabelText } from "@/components/ui/label";
import { Switch } from "@/components/ui/switch";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import { JavaMemorySelector } from "@/app/games/minecraft/components/JavaMemorySelector";
import { t } from "@/lib/lang";
import { defaultMotd } from "@backend/shared/minecraft";
import type { ServerSettings } from "./useServerSettings";

interface ServerSettingsStepProps {
  settings: ServerSettings;
  serverName: string;
  javaArgs: string;
  setJavaArgs: (v: string) => void;
  engine: string;
  idPrefix: string;
  showSeed: boolean;
}

export function ServerSettingsStep({ settings, serverName, javaArgs, setJavaArgs, engine, idPrefix, showSeed }: ServerSettingsStepProps) {
  const { activeSettingsTab, setActiveSettingsTab, motd, setMotd, serverPort, setServerPort, maxPlayers, setMaxPlayers, onlineMode, setOnlineMode, whiteList, setWhiteList, gamemode, setGamemode, difficulty, setDifficulty, pvp, setPvp, hardcore, setHardcore, allowFlight, setAllowFlight, enableCommandBlock, setEnableCommandBlock, doFireTick, setDoFireTick, levelName, setLevelName, levelSeed, setLevelSeed, levelType, setLevelType, generateStructures, setGenerateStructures, allowNether, setAllowNether, spawnMonsters, setSpawnMonsters, spawnAnimals, setSpawnAnimals, viewDistance, setViewDistance, simulationDistance, setSimulationDistance } = settings;

  return (
          <div className="space-y-6 animate-in fade-in">
            <div className="flex items-center gap-1.5 p-1 bg-black/40 rounded-xl border border-white/5 overflow-x-auto">
              <button
                type="button"
                onClick={() => setActiveSettingsTab("general")}
                className={`max-sm:min-h-11 px-3 py-1.5 rounded-lg text-xs font-bold transition-colors flex items-center gap-1.5 whitespace-nowrap ${
                  activeSettingsTab === "general" ? "bg-zinc-800 text-brand shadow" : "text-zinc-400 hover:text-zinc-200"
                }`}
              >
                <Settings className="size-3.5" />
                {t("General")}
              </button>
              <button
                type="button"
                onClick={() => setActiveSettingsTab("gameplay")}
                className={`max-sm:min-h-11 px-3 py-1.5 rounded-lg text-xs font-bold transition-colors flex items-center gap-1.5 whitespace-nowrap ${
                  activeSettingsTab === "gameplay" ? "bg-zinc-800 text-brand shadow" : "text-zinc-400 hover:text-zinc-200"
                }`}
              >
                <Swords className="size-3.5" />
                {t("Gameplay")}
              </button>
              <button
                type="button"
                onClick={() => setActiveSettingsTab("world")}
                className={`max-sm:min-h-11 px-3 py-1.5 rounded-lg text-xs font-bold transition-colors flex items-center gap-1.5 whitespace-nowrap ${
                  activeSettingsTab === "world" ? "bg-zinc-800 text-brand shadow" : "text-zinc-400 hover:text-zinc-200"
                }`}
              >
                <Globe className="size-3.5" />
                {t("World & Generation")}
              </button>
              <button
                type="button"
                onClick={() => setActiveSettingsTab("performance")}
                className={`max-sm:min-h-11 px-3 py-1.5 rounded-lg text-xs font-bold transition-colors flex items-center gap-1.5 whitespace-nowrap ${
                  activeSettingsTab === "performance" ? "bg-zinc-800 text-brand shadow" : "text-zinc-400 hover:text-zinc-200"
                }`}
              >
                <Gauge className="size-3.5" />
                {t("Performance")}
              </button>
            </div>
            {activeSettingsTab === "general" && (
              <div className="space-y-4 animate-in fade-in">
                <label className="block space-y-2">
                  <LabelText>{t("Message of the Day (MOTD)")}</LabelText>
                  <Input
                    value={motd}
                    onChange={(e) => setMotd(e.target.value)}
                    maxLength={128}
                    placeholder={defaultMotd(serverName || "Server")}
                  />
                </label>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <label className="block space-y-2">
                    <LabelText>{t("Server Port")}</LabelText>
                    <Input
                      type="number"
                      min={1}
                      max={65535}
                      step={1}
                      inputMode="numeric"
                      value={serverPort}
                      onChange={(e) => setServerPort(e.target.value)}
                    />
                  </label>
                  <label className="block space-y-2">
                    <LabelText>{t("Max Players")}</LabelText>
                    <Input
                      type="number"
                      min={1}
                      max={99999}
                      step={1}
                      inputMode="numeric"
                      value={maxPlayers}
                      onChange={(e) => setMaxPlayers(e.target.value)}
                    />
                  </label>
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-offline-mode`} className="cursor-pointer">{t("Offline mode")}</Label>
                    <p className="text-xs text-zinc-500">{t("Allow cracked clients")}</p>
                  </div>
                  <Switch id={`${idPrefix}-offline-mode`} checked={!onlineMode} onCheckedChange={(v) => setOnlineMode(!v)} />
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-whitelist`} className="cursor-pointer">{t("Whitelist")}</Label>
                    <p className="text-xs text-zinc-500">{t("Whitelist")}</p>
                  </div>
                  <Switch id={`${idPrefix}-whitelist`} checked={whiteList} onCheckedChange={setWhiteList} />
                </div>
              </div>
            )}
            {activeSettingsTab === "gameplay" && (
              <div className="space-y-4 animate-in fade-in">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <label className="block space-y-2">
                    <LabelText>{t("Gamemode")}</LabelText>
                    <Select value={gamemode} onValueChange={(v) => setGamemode(v ?? "survival")}>
                      <SelectTrigger><SelectValue /></SelectTrigger>
                      <SelectContent>
                        <SelectItem value="survival">{t("Survival")}</SelectItem>
                        <SelectItem value="creative">{t("Creative")}</SelectItem>
                        <SelectItem value="adventure">{t("Adventure")}</SelectItem>
                        <SelectItem value="spectator">{t("Spectator")}</SelectItem>
                      </SelectContent>
                    </Select>
                  </label>

                  <label className="block space-y-2">
                    <LabelText>{t("Difficulty")}</LabelText>
                    <Select value={difficulty} onValueChange={(v) => setDifficulty(v ?? "normal")}>
                      <SelectTrigger><SelectValue /></SelectTrigger>
                      <SelectContent>
                        <SelectItem value="peaceful">{t("Peaceful")}</SelectItem>
                        <SelectItem value="easy">{t("Easy")}</SelectItem>
                        <SelectItem value="normal">{t("Normal")}</SelectItem>
                        <SelectItem value="hard">{t("Hard")}</SelectItem>
                      </SelectContent>
                    </Select>
                  </label>
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-pvp`} className="cursor-pointer">{t("PvP Combat")}</Label>
                    <p className="text-xs text-zinc-500">{t("PvP Combat")}</p>
                  </div>
                  <Switch id={`${idPrefix}-pvp`} checked={pvp} onCheckedChange={setPvp} />
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-hardcore`} className="cursor-pointer">{t("Hardcore Mode")}</Label>
                    <p className="text-xs text-zinc-500">{t("One life only, players cannot respawn in survival")}</p>
                  </div>
                  <Switch id={`${idPrefix}-hardcore`} checked={hardcore} onCheckedChange={setHardcore} />
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-allow-flight`} className="cursor-pointer">{t("Allow Flight")}</Label>
                    <p className="text-xs text-zinc-500">{t("Allow Flight")}</p>
                  </div>
                  <Switch id={`${idPrefix}-allow-flight`} checked={allowFlight} onCheckedChange={setAllowFlight} />
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-command-blocks`} className="cursor-pointer">{t("Enable Command Blocks")}</Label>
                    <p className="text-xs text-zinc-500">{t("Enable Command Blocks")}</p>
                  </div>
                  <Switch id={`${idPrefix}-command-blocks`} checked={enableCommandBlock} onCheckedChange={setEnableCommandBlock} />
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-fire-tick`} className="cursor-pointer">{t("Fire tick")}</Label>
                    <p className="text-xs text-zinc-500">{t("Vuur verspreidt zich en dooft uit (doFireTick)")}</p>
                  </div>
                  <Switch id={`${idPrefix}-fire-tick`} checked={doFireTick} onCheckedChange={setDoFireTick} />
                </div>
              </div>
            )}
            {activeSettingsTab === "world" && (
              <div className="space-y-4 animate-in fade-in">
                <div className={showSeed ? "grid grid-cols-1 sm:grid-cols-2 gap-4" : "space-y-2"}>
                  <label className="block space-y-2">
                    <LabelText>{t("World Name")}</LabelText>
                    <Input
                      value={levelName}
                      maxLength={64}
                      onChange={(e) => setLevelName(e.target.value)}
                    />
                  </label>
                  {showSeed && (
                  <label className="block space-y-2">
                    <LabelText>{t("World Seed")}</LabelText>
                    <Input
                      value={levelSeed}
                      maxLength={64}
                      onChange={(e) => setLevelSeed(e.target.value)}
                      placeholder={t("Willekeurig (Random)")}
                    />
                  </label>
                  )}
                </div>

                <label className="block space-y-2">
                  <LabelText>{t("World Type")}</LabelText>
                  <Select value={levelType} onValueChange={(v) => setLevelType(v ?? "minecraft:normal")}>
                    <SelectTrigger><SelectValue /></SelectTrigger>
                    <SelectContent>
                      <SelectItem value="minecraft:normal">{t("Default")} (normal)</SelectItem>
                      <SelectItem value="minecraft:flat">{t("Flat")}</SelectItem>
                      <SelectItem value="minecraft:large_biomes">{t("Large Biomes")}</SelectItem>
                      <SelectItem value="minecraft:amplified">{t("Amplified")}</SelectItem>
                      <SelectItem value="minecraft:single_biome_surface">{t("Single Biome")}</SelectItem>
                    </SelectContent>
                  </Select>
                </label>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-generate-structures`} className="cursor-pointer">{t("Generate Structures")}</Label>
                    <p className="text-xs text-zinc-500">{t("Generate Structures")}</p>
                  </div>
                  <Switch id={`${idPrefix}-generate-structures`} checked={generateStructures} onCheckedChange={setGenerateStructures} />
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-allow-nether`} className="cursor-pointer">{t("Allow Nether")}</Label>
                    <p className="text-xs text-zinc-500">{t("Allow Nether")}</p>
                  </div>
                  <Switch id={`${idPrefix}-allow-nether`} checked={allowNether} onCheckedChange={setAllowNether} />
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-spawn-monsters`} className="cursor-pointer">{t("Spawn Monsters")}</Label>
                    <p className="text-xs text-zinc-500">{t("Spawn Monsters")}</p>
                  </div>
                  <Switch id={`${idPrefix}-spawn-monsters`} checked={spawnMonsters} onCheckedChange={setSpawnMonsters} />
                </div>

                <div className="flex items-center justify-between p-3.5 rounded-xl bg-black/20 border border-white/5">
                  <div>
                    <Label htmlFor={`${idPrefix}-spawn-animals`} className="cursor-pointer">{t("Spawn Animals")}</Label>
                    <p className="text-xs text-zinc-500">{t("Spawn Animals")}</p>
                  </div>
                  <Switch id={`${idPrefix}-spawn-animals`} checked={spawnAnimals} onCheckedChange={setSpawnAnimals} />
                </div>
              </div>
            )}
            {activeSettingsTab === "performance" && (
              <div className="space-y-6 animate-in fade-in">
                <JavaMemorySelector value={javaArgs} onChange={setJavaArgs} engine={engine} />

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 pt-4 border-t border-white/5">
                  <label className="block space-y-2">
                    <LabelText>{t("View Distance (chunks)")}</LabelText>
                    <Input
                      type="number"
                      min={3}
                      max={32}
                      step={1}
                      inputMode="numeric"
                      value={viewDistance}
                      onChange={(e) => setViewDistance(e.target.value)}
                    />
                  </label>
                  <label className="block space-y-2">
                    <LabelText>{t("Simulation Distance (chunks)")}</LabelText>
                    <Input
                      type="number"
                      min={3}
                      max={32}
                      step={1}
                      inputMode="numeric"
                      value={simulationDistance}
                      onChange={(e) => setSimulationDistance(e.target.value)}
                    />
                  </label>
                </div>
              </div>
            )}
          </div>
  );
}
