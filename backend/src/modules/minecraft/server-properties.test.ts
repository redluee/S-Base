import { describe, expect, it } from "bun:test";
import { mergeProperties, parseProperties, serverPort } from "./server-properties";

describe("server.properties", () => {
  it("parses keys and values, skipping comments, blanks and lines without =", () => {
    const content =
      "#Minecraft server properties\n  # indented comment\n\nmotd = Hello = world \nlevel-name=world\nbroken\n";
    expect(parseProperties(content)).toEqual({ motd: "Hello = world", "level-name": "world" });
  });

  it("replaces existing keys in place, keeps comments and appends new keys", () => {
    const content = "#comment\ndifficulty=easy\n  pvp = true\nmotd=old";
    expect(mergeProperties(content, { pvp: "false", motd: "new", "max-players": "5" })).toBe(
      "#comment\ndifficulty=easy\npvp=false\nmotd=new\nmax-players=5",
    );
  });

  it("writes only the given keys when there is no file yet", () => {
    expect(mergeProperties("", { motd: "hi" })).toBe("motd=hi");
  });

  it("reads values the way Minecraft escaped them and leaves untouched lines alone", () => {
    const content = "resource-pack=https\\://example.com/pack.zip?a\\=1\nmotd=\\u00A7aHi\\nthere\ndifficulty=easy";
    const props = parseProperties(content);
    expect(props["resource-pack"]).toBe("https://example.com/pack.zip?a=1");
    expect(props.motd).toBe("\\u00A7aHi\\nthere");
    expect(mergeProperties(content, { ...props, difficulty: "hard" })).toBe(content.replace("easy", "hard"));
  });

  it("writes a backslash so that it reads back the same", () => {
    const value = "a \\ b \\u00A7c";
    expect(parseProperties(mergeProperties("", { motd: value })).motd).toBe(value);
  });

  it("removes keys whose new value is null", () => {
    expect(mergeProperties("#c\nmotd=a\nlevel-seed=1", { "level-seed": null, missing: null })).toBe("#c\nmotd=a");
  });

  it("falls back to the default port when none is set", () => {
    expect(serverPort({ "server-port": "25570" })).toBe(25570);
    expect(serverPort({ "server-port": "" })).toBe(25565);
    expect(serverPort({})).toBe(25565);
  });
});
