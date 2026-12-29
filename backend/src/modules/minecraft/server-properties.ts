import { readFile } from "fs/promises";
import { DEFAULT_SERVER_PORT } from "../../shared/minecraft";
import { propertiesPath } from "./server-layout";

const KEEP_LITERAL = "(?!u[0-9a-fA-F]{4}|[nrtf])";
const ESCAPED_CHAR = new RegExp(`\\\\${KEEP_LITERAL}(.)`, "g");
const BACKSLASH = new RegExp(`\\\\${KEEP_LITERAL}`, "g");

const unescapeValue = (value: string) => value.replace(ESCAPED_CHAR, "$1");
const escapeValue = (value: string) => value.replace(BACKSLASH, "\\\\");

function parseLine(line: string): [string, string] | null {
  const trimmed = line.trim();
  if (!trimmed || trimmed.startsWith("#")) return null;
  const idx = trimmed.indexOf("=");
  if (idx < 0) return null;
  return [trimmed.substring(0, idx).trim(), unescapeValue(trimmed.substring(idx + 1).trim())];
}

export function parseProperties(content: string): Record<string, string> {
  const props: Record<string, string> = {};
  for (const line of content.split("\n")) {
    const entry = parseLine(line);
    if (entry) props[entry[0]] = entry[1];
  }
  return props;
}

export function mergeProperties(content: string, props: Record<string, string | null>): string {
  const pending = new Map(Object.entries(props));
  const out: string[] = [];
  for (const line of content ? content.split("\n") : []) {
    const entry = parseLine(line);
    const value = entry ? pending.get(entry[0]) : undefined;
    if (!entry || value === undefined || value === entry[1]) out.push(line);
    else if (value !== null) out.push(`${entry[0]}=${escapeValue(value)}`);
    if (entry) pending.delete(entry[0]);
  }
  for (const [key, value] of pending) if (value !== null) out.push(`${key}=${escapeValue(value)}`);
  return out.join("\n");
}

export function serverPort(props: Record<string, string>): number {
  const port = Number.parseInt(props["server-port"] ?? "", 10);
  return Number.isNaN(port) || port <= 0 ? DEFAULT_SERVER_PORT : port;
}

export async function readPropertiesFile(serverDir: string): Promise<Record<string, string>> {
  try {
    return parseProperties(await readFile(propertiesPath(serverDir), "utf-8"));
  } catch {
    return {};
  }
}
