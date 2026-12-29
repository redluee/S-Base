export type PlayerEvent =
  | { type: "identified"; name: string; uuid: string }
  | { type: "joined"; displayName: string }
  | { type: "left"; displayName: string };

const LOG_PREFIX = /^(?:\[[^\]]*\] ?)+(?:: | ?\([^)]*\):? )/;
const IDENTIFIED = /^UUID of player (\S+) is ([0-9a-fA-F-]+)$/;
const JOINED = /^(.+?)(?: \(formerly known as [^)]+\))? joined the game$/;
const LEFT = /^(.+) left the game$/;
const CHAT = /^(?:\[(?:Not Secure|Server|Rcon)\] |[<*])/;

export function parsePlayerEvent(line: string): PlayerEvent | null {
  const message = line.trim().replace(LOG_PREFIX, "");
  const identified = message.match(IDENTIFIED);
  if (identified) return { type: "identified", name: identified[1], uuid: identified[2] };
  if (CHAT.test(message)) return null;
  const joined = message.match(JOINED);
  if (joined) return { type: "joined", displayName: joined[1] };
  const left = message.match(LEFT);
  if (left) return { type: "left", displayName: left[1] };
  return null;
}

export function playerInDisplayName(displayName: string, names: string[]): string | undefined {
  if (names.includes(displayName)) return displayName;
  const words = displayName.split(/[^A-Za-z0-9_]+/);
  const found = names.filter((name) => words.includes(name));
  return found.length === 1 ? found[0] : undefined;
}
