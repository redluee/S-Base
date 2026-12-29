import { readdirSync, readFileSync, readlinkSync, realpathSync } from "fs";

const JAVA_COMMAND = /^java/;

function numericEntries(): number[] {
  try {
    return readdirSync("/proc")
      .filter((entry) => /^\d+$/.test(entry))
      .map(Number);
  } catch {
    return [];
  }
}

function isServerProcess(pid: number, serverDir: string): boolean {
  try {
    if (readlinkSync(`/proc/${pid}/cwd`) !== serverDir) return false;
    return JAVA_COMMAND.test(readFileSync(`/proc/${pid}/comm`, "utf-8"));
  } catch {
    return false;
  }
}

export class MinecraftProcesses {
  findPids(serverDir: string): number[] {
    let target: string;
    try {
      target = realpathSync(serverDir);
    } catch {
      return [];
    }
    return numericEntries().filter((pid) => pid !== process.pid && isServerProcess(pid, target));
  }

  kill(pids: number[], signal: NodeJS.Signals) {
    for (const pid of pids) {
      try {
        process.kill(pid, signal);
      } catch {}
    }
  }
}
