import { join } from "path";
import { AppError, ValidationError } from "../../utils/errors";
import { replaceWithBytes } from "./replace-file";

const MANIFEST_URL = "https://launchermeta.mojang.com/mc/game/version_manifest_v2.json";
const VERSION_CACHE_MS = 3600000;
const JSON_TIMEOUT_MS = 15_000;
const FILE_TIMEOUT_MS = 90_000;

interface VersionManifest {
  versions?: { id: string; type: string; url: string }[];
}
interface VersionDetail {
  downloads: { server: { url: string } };
}
interface FabricLoader {
  loader: { stable: boolean; version: string };
}
interface FabricInstaller {
  stable: boolean;
  url: string;
}

async function download<T>(url: string, timeoutMs: number, read: (res: Response) => Promise<T>): Promise<T> {
  try {
    const res = await fetch(url, { signal: AbortSignal.timeout(timeoutMs) });
    if (res.ok) return await read(res);
    console.error(`[Minecraft] Download of ${url} answered ${res.status}`);
  } catch (err) {
    console.error(`[Minecraft] Download of ${url} failed:`, err);
  }
  throw new AppError(502, "minecraft.downloadFailed");
}

function getJson<T>(url: string): Promise<T> {
  return download(url, JSON_TIMEOUT_MS, (res) => res.json() as Promise<T>);
}

async function fetchBytes(url: string, destFile: string) {
  await replaceWithBytes(destFile, await download(url, FILE_TIMEOUT_MS, (res) => res.arrayBuffer()));
}

export class MinecraftDownloads {
  private versionCache: string[] | null = null;
  private versionCacheTime = 0;

  async installJar(engine: string, mcVersion: string, destDir: string) {
    if (engine === "vanilla") await this.vanilla(mcVersion, destDir);
    else if (engine === "fabric") await this.fabric(mcVersion, destDir);
  }

  async vanilla(mcVersion: string, destDir: string) {
    const manifest = await getJson<VersionManifest>(MANIFEST_URL);
    const version = manifest.versions?.find((x) => x.id === mcVersion);
    if (!version) throw new ValidationError("minecraft.versionNotFound", { version: mcVersion });
    const detail = await getJson<VersionDetail>(version.url);
    await fetchBytes(detail.downloads.server.url, join(destDir, "server.jar"));
  }

  async fabric(mcVersion: string, destDir: string) {
    const loaders = await getJson<FabricLoader[]>(`https://meta.fabricmc.net/v2/versions/loader/${mcVersion}`);
    if (!Array.isArray(loaders) || loaders.length === 0) {
      throw new ValidationError("minecraft.fabricVersionNotFound", { version: mcVersion });
    }
    const loader = loaders.find((x) => x.loader.stable)?.loader?.version || loaders[0]?.loader?.version;
    if (!loader) throw new AppError(502, "minecraft.fabricLoaderUnavailable");

    const installers = await getJson<FabricInstaller[]>("https://meta.fabricmc.net/v2/versions/installer");
    const installer = installers.find((x) => x.stable)?.url || installers[0]?.url;
    if (!installer) throw new AppError(502, "minecraft.fabricInstallerUnavailable");

    const installerJar = join(destDir, "fabric-installer.jar");
    await fetchBytes(installer, installerJar);

    const proc = Bun.spawn(
      ["java", "-jar", installerJar, "server", "-mcversion", mcVersion, "-loader", loader, "-downloadMinecraft"],
      { cwd: destDir, stdout: "pipe", stderr: "pipe" },
    );
    const [stdout, stderr, exitCode] = await Promise.all([
      new Response(proc.stdout).text(),
      new Response(proc.stderr).text(),
      proc.exited,
    ]);
    if (exitCode !== 0) {
      console.error(`[Minecraft] Fabric installer failed: ${stderr || stdout}`);
      throw new AppError(502, "minecraft.fabricInstallFailed");
    }
  }

  async listVersions(): Promise<string[]> {
    if (Date.now() - this.versionCacheTime < VERSION_CACHE_MS && this.versionCache) return this.versionCache;
    const manifest = await getJson<VersionManifest>(MANIFEST_URL);
    this.versionCache = (manifest.versions || []).filter((x) => x.type === "release").map((x) => x.id);
    this.versionCacheTime = Date.now();
    return this.versionCache;
  }
}
