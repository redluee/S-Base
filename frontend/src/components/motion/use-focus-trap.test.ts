import { afterEach, expect, test } from "bun:test";
import { cycleFocus } from "./use-focus-trap";

interface FakeControl {
  name: string;
  offsetParent: object | null;
  closest: (selector: string) => object | null;
  focus: () => void;
}

const realDocument = globalThis.document;
let active: unknown = null;

function control(name: string, { hidden = false, folded = false } = {}): FakeControl {
  const self: FakeControl = {
    name,
    offsetParent: hidden ? null : {},
    closest: (selector) => (folded && selector === "[inert]" ? {} : null),
    focus: () => {
      active = self;
    },
  };
  return self;
}

function press(controls: FakeControl[], from: FakeControl, shiftKey = false): { focus: unknown; prevented: boolean } {
  active = from;
  globalThis.document = {
    get activeElement() {
      return active;
    },
  } as unknown as Document;
  let prevented = false;
  const container = { querySelectorAll: () => controls } as unknown as HTMLElement;
  cycleFocus({ key: "Tab", shiftKey, preventDefault: () => (prevented = true) }, container);
  return { focus: active, prevented };
}

afterEach(() => {
  globalThis.document = realDocument;
});

test("Tab goes round inside the window in both directions", () => {
  const [first, middle, last] = [control("first"), control("middle"), control("last")];
  expect(press([first, middle, last], last)).toEqual({ focus: first, prevented: true });
  expect(press([first, middle, last], first, true)).toEqual({ focus: last, prevented: true });
  expect(press([first, middle, last], middle)).toEqual({ focus: middle, prevented: false });
});

test("controls that are hidden or in a folded part do not count as the last one", () => {
  const [first, last] = [control("first"), control("last")];
  const controls = [first, last, control("hidden", { hidden: true }), control("folded", { folded: true })];
  expect(press(controls, last)).toEqual({ focus: first, prevented: true });
  expect(press(controls, first, true)).toEqual({ focus: last, prevented: true });
});
