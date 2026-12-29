import { afterEach, beforeEach, describe, expect, it, spyOn } from "bun:test";
import { type ChatInputCommandInteraction, type Client, MessageFlags } from "discord.js";
import { eq } from "drizzle-orm";
import db from "../../db/client";
import { mc_servers } from "../../db/schema/minecraft";
import { setupTestDb } from "../../test-utils";
import { createDiscordCommands } from "./discord-commands";
import { MinecraftService } from "./index";
import { FIXTURE_DIR } from "./minecraft-test-utils";

const SLUG = "discord-srv";

function fakeInteraction(failing: "deferReply" | "editReply" | null) {
  const sent: unknown[] = [];
  const interaction = {
    deferred: false,
    replied: false,
    deferReply: async () => {
      if (failing === "deferReply") throw new Error("Unknown interaction");
      interaction.deferred = true;
    },
    reply: async (message: unknown) => {
      if (failing === "deferReply") throw new Error("Unknown interaction");
      sent.push(message);
    },
    editReply: async (message: unknown) => {
      if (failing === "editReply") throw new Error("Unknown message");
      sent.push(message);
    },
  };
  return { interaction: interaction as unknown as ChatInputCommandInteraction, sent };
}

describe("Discord commands", () => {
  let minecraft: MinecraftService;
  const commands = (serverSlug: string) =>
    createDiscordCommands({
      minecraft,
      client: {} as Client,
      serverSlug,
      updatePresence: async () => {},
    });

  beforeEach(async () => {
    await setupTestDb();
    minecraft = new MinecraftService();
    spyOn(minecraft.lifecycle, "isRunning").mockReturnValue(false);
    db.insert(mc_servers)
      .values({ slug: SLUG, displayName: "Discord", engine: "vanilla", mcVersion: "1.21.1", serverDir: FIXTURE_DIR })
      .run();
  });

  afterEach(() => {
    minecraft.lifecycle.stopAllTracking();
    db.delete(mc_servers).where(eq(mc_servers.slug, SLUG)).run();
  });

  it("answers a status request for an offline server", async () => {
    const { interaction, sent } = fakeInteraction(null);
    await commands(SLUG).handleStatusCommand(interaction);
    expect(sent).toHaveLength(1);
    expect(JSON.stringify(sent[0])).toContain("Offline");
  });

  it("tells only the asker that the server is unknown", async () => {
    const { interaction, sent } = fakeInteraction(null);
    await commands("nope").handleStatusCommand(interaction);
    expect(sent).toEqual([{ content: expect.stringContaining("niet gevonden"), flags: MessageFlags.Ephemeral }]);
  });

  it.each(["deferReply", "editReply"] as const)("survives a failing %s", async (failing) => {
    const log = spyOn(console, "error").mockImplementation(() => {});
    try {
      const { interaction } = fakeInteraction(failing);
      await commands(SLUG).handleStatusCommand(interaction);
      await commands(SLUG).handleStartCommand(interaction);
      expect(log).toHaveBeenCalled();
    } finally {
      log.mockRestore();
    }
  });
});
