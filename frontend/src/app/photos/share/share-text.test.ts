import { describe, expect, it } from "bun:test";
import { shareMessage, shareUrl, whatsappUrl } from "./share-text";

describe("share text", () => {
  const url = shareUrl("https://example.test", "abc");

  it("builds the guest link", () => {
    expect(url).toBe("https://example.test/m/abc");
  });

  it("only invites to add photos when guests may", () => {
    expect(shareMessage("Rome", url, true)).toContain("zet die van jou erbij");
    expect(shareMessage("Rome", url, false)).not.toContain("erbij");
    expect(shareMessage("Rome", url, false)).toContain(url);
  });

  it("encodes the whole message for WhatsApp", () => {
    expect(whatsappUrl("a & b?")).toBe("https://wa.me/?text=a%20%26%20b%3F");
  });
});
