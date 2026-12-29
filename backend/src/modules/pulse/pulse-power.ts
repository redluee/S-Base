import { existsSync } from "fs";

export type PowerAction = "reboot" | "powerOff";
export type PowerControl = Record<PowerAction, () => Promise<void>>;

const SHUTDOWN_SCRIPT = "/home/gsd/shutdown_server.sh";

export async function runFirstSuccessful(commands: string[][]) {
  for (const cmd of commands) {
    try {
      const proc = Bun.spawn(cmd, { stdout: "ignore", stderr: "pipe" });
      const code = await proc.exited;
      if (code === 0) return;
      const stderr = await new Response(proc.stderr).text();
      console.error(`[Pulse] "${cmd.join(" ")}" exited with code ${code}: ${stderr.trim()}`);
    } catch (err) {
      console.error(`[Pulse] Failed to execute "${cmd.join(" ")}":`, err);
    }
  }
  throw new Error("None of the power commands succeeded");
}

export const systemPower: PowerControl = {
  reboot: () =>
    runFirstSuccessful([
      ["systemctl", "reboot"],
      ["sudo", "-n", "systemctl", "reboot"],
    ]),
  powerOff: () =>
    runFirstSuccessful([
      ...(existsSync(SHUTDOWN_SCRIPT) ? [[SHUTDOWN_SCRIPT]] : []),
      ["sudo", "-n", "shutdown", "-h", "now"],
      ["systemctl", "poweroff"],
    ]),
};

export const inertPower: PowerControl = {
  reboot: async () => {},
  powerOff: async () => {},
};
