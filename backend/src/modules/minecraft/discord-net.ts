import type { Client } from "discord.js";

export const SIGNAL_GREEN = 0x00e3a4;
export const SIGNAL_RED = 0xef4444;

export const startCooldowns = new Map<string, number>();
export const COOLDOWN_SECONDS = 60;
export const emojiCache = new Map<string, string>();

const AVATAR_FALLBACK = "👤";
const MAX_EMOJI_BYTES = 256 * 1024;

export async function getPlayerAvatarEmoji(client: Client, playerName: string): Promise<string> {
  const sanitized = playerName
    .toLowerCase()
    .replace(/[^a-z0-9_]/g, "_")
    .slice(0, 28);
  const emojiName = `mc_${sanitized || "player"}`;

  if (emojiCache.has(emojiName)) {
    return emojiCache.get(emojiName)!;
  }

  try {
    if (!client.application) return AVATAR_FALLBACK;

    const existing = client.application.emojis.cache.find((e) => e.name === emojiName);
    if (existing) {
      const emojiStr = `<:${existing.name}:${existing.id}>`;
      emojiCache.set(emojiName, emojiStr);
      return emojiStr;
    }

    const res = await fetch(`https://mc-heads.net/avatar/${encodeURIComponent(playerName)}/32.png`, {
      signal: AbortSignal.timeout(3000),
    });

    if (res.ok) {
      const buf = Buffer.from(await res.arrayBuffer());
      if (buf.length > 0 && buf.length < MAX_EMOJI_BYTES) {
        const created = await client.application.emojis.create({
          attachment: buf,
          name: emojiName,
        });
        const emojiStr = `<:${created.name}:${created.id}>`;
        emojiCache.set(emojiName, emojiStr);
        return emojiStr;
      }
    }
  } catch (err) {
    console.error(`[Discord Bot] Kon avatar emoji niet aanmaken voor ${playerName}:`, err);
  }

  return AVATAR_FALLBACK;
}
