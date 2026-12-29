import { describe, expect, it } from "bun:test";
import { cn } from "./utils";

describe("cn", () => {
  it("keeps a size and a colour of the finance tokens next to each other", () => {
    expect(cn("text-fin-body", "text-fin-muted")).toBe("text-fin-body text-fin-muted");
  });

  it("lets a later finance size, colour or corner win from an earlier one", () => {
    expect(cn("text-sm text-fin-body", "text-fin-meta")).toBe("text-fin-meta");
    expect(cn("text-foreground", "text-fin-danger")).toBe("text-fin-danger");
    expect(cn("rounded-lg", "rounded-fin-field")).toBe("rounded-fin-field");
  });
});
