import { describe, expect, it } from "bun:test";
import { isImageUrl } from "./constants";

describe("isImageUrl", () => {
  it("goes by the kind of file, also for uploads", () => {
    expect(isImageUrl("/api/uploads/minor_a.PNG")).toBe(true);
    expect(isImageUrl("/api/uploads/minor_a.heic")).toBe(true);
    expect(isImageUrl("https://example.com/a.webp?size=2")).toBe(true);
    expect(isImageUrl("data:image/png;base64,AAAA")).toBe(true);
    expect(isImageUrl("/api/uploads/minor_a.pdf")).toBe(false);
    expect(isImageUrl("https://example.com/page")).toBe(false);
    expect(isImageUrl(null)).toBe(false);
  });
});
