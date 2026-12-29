import { expect, it } from "bun:test";
import { withRemovedKeys } from "./removed-keys";

it("tells the backend which properties to drop, unless they were added again", () => {
  expect(withRemovedKeys({ motd: "Hi", "my-key": "new" }, ["old-key", "my-key"])).toEqual({
    motd: "Hi",
    "my-key": "new",
    "old-key": null,
  });
});
