import { describe, expect, test } from "bun:test";
import type { PhotoAsset } from "@backend/types/photos";
import { initialStory, itemDuration, type Story, type StoryAction, storyReducer } from "./story-machine";

const asset = (id: string, extra: Partial<PhotoAsset> = {}) =>
  ({ id, kind: "image", durationMs: null, ...extra }) as PhotoAsset;
const story = (id: string, assets: PhotoAsset[]): Story => ({ id, title: id, subtitle: "", assets });
const stories = [story("a", [asset("1"), asset("2")]), story("b", [asset("3", { kind: "video", durationMs: 12_000 })])];

const run = (...actions: StoryAction[]) =>
  actions.reduce((state, action) => storyReducer(stories, state, action), initialStory());

describe("story player", () => {
  test("advances after five seconds once loaded", () => {
    expect(run({ type: "tick", ms: 6000 }).item).toBe(0);
    const state = run({ type: "loaded" }, { type: "tick", ms: 4999 }, { type: "tick", ms: 1 });
    expect([state.story, state.item, state.elapsed, state.loading]).toEqual([0, 1, 0, true]);
  });

  test("does not advance while held or paused", () => {
    expect(run({ type: "loaded" }, { type: "hold", holding: true }, { type: "tick", ms: 9000 }).elapsed).toBe(0);
    expect(run({ type: "loaded" }, { type: "togglePause" }, { type: "tick", ms: 9000 }).item).toBe(0);
  });

  test("moves across stories in both directions and ends", () => {
    const second = run({ type: "next" }, { type: "next" });
    expect([second.story, second.item, second.slide]).toEqual([1, 0, 1]);
    const back = storyReducer(stories, second, { type: "previous" });
    expect([back.story, back.item, back.slide]).toEqual([0, 0, -1]);
    expect(run({ type: "nextStory" }, { type: "next" }).done).toBe(true);
    expect(run({ type: "nextStory" }, { type: "nextStory" }).done).toBe(true);
  });

  test("restarts the first photo when going back at the start", () => {
    expect(run({ type: "loaded" }, { type: "tick", ms: 100 }, { type: "previous" }).elapsed).toBe(0);
  });

  test("videos last their own length", () => {
    expect(itemDuration(stories[1].assets[0])).toBe(12_000);
    expect(itemDuration(stories[0].assets[0])).toBe(5000);
  });
});
