export type PlayerEvent =
  | { type: "identified"; name: string; uuid: string }
  | { type: "joined"; name: string }
  | { type: "left"; name: string };

const LOG_PREFIX = /^(?:\[[^\]]*\] ?)+(?:: | ?\([^)]*\):? )/;
const IDENTIFIED = /^UUID of player (\S+) is ([0-9a-fA-F-]+)$/;
const JOINED = /^(\S+)(?: \(formerly known as [^)]+\))? joined the game$/;
const LEFT = /^(\S+) left the game$/;

export function parsePlayerEvent(line: string): PlayerEvent | null {
  const message = line.trim().replace(LOG_PREFIX, "");
  const identified = message.match(IDENTIFIED);
  if (identified) return { type: "identified", name: identified[1], uuid: identified[2] };
  const joined = message.match(JOINED);
  if (joined) return { type: "joined", name: joined[1] };
  const left = message.match(LEFT);
  if (left) return { type: "left", name: left[1] };
  return null;
}
