import type { PhotoAsset } from "@backend/types/photos";

export const PHOTO_STORY_MS = 5000;

export interface Story {
  id: string;
  title: string;
  subtitle: string;
  assets: PhotoAsset[];
  /** Shown as "Bekijk moment" when set. */
  href?: string;
}

export interface StoryState {
  story: number;
  item: number;
  elapsed: number;
  holding: boolean;
  paused: boolean;
  loading: boolean;
  done: boolean;
  /** Direction of the last story change, for the transition. */
  slide: -1 | 0 | 1;
}

export type StoryAction =
  | { type: "tick"; ms: number }
  | { type: "next" | "previous" | "nextStory" | "previousStory" | "togglePause" | "loaded" | "waiting" }
  | { type: "hold"; holding: boolean };

export function itemDuration(asset: PhotoAsset | undefined): number {
  if (asset?.kind === "video" && asset.durationMs) return Math.max(1000, asset.durationMs);
  return PHOTO_STORY_MS;
}

export function initialStory(story = 0): StoryState {
  return { story, item: 0, elapsed: 0, holding: false, paused: false, loading: true, done: false, slide: 0 };
}

export const isRunning = (state: StoryState) => !state.holding && !state.paused && !state.loading && !state.done;

function goTo(state: StoryState, story: number, item: number): StoryState {
  const slide = story === state.story ? 0 : story > state.story ? 1 : -1;
  return { ...state, story, item, elapsed: 0, loading: true, slide };
}

function next(stories: Story[], state: StoryState): StoryState {
  if (state.item + 1 < stories[state.story].assets.length) return goTo(state, state.story, state.item + 1);
  if (state.story + 1 < stories.length) return goTo(state, state.story + 1, 0);
  return { ...state, done: true };
}

export function storyReducer(stories: Story[], state: StoryState, action: StoryAction): StoryState {
  switch (action.type) {
    case "tick": {
      if (!isRunning(state)) return state;
      const elapsed = state.elapsed + action.ms;
      const limit = itemDuration(stories[state.story]?.assets[state.item]);
      return elapsed >= limit ? next(stories, state) : { ...state, elapsed };
    }
    case "next":
      return next(stories, state);
    case "previous":
      if (state.item > 0) return goTo(state, state.story, state.item - 1);
      if (state.story > 0) return goTo(state, state.story - 1, 0);
      return { ...state, elapsed: 0 };
    case "nextStory":
      return state.story + 1 < stories.length ? goTo(state, state.story + 1, 0) : { ...state, done: true };
    case "previousStory":
      return state.story > 0 ? goTo(state, state.story - 1, 0) : state.item > 0 ? goTo(state, 0, 0) : { ...state, elapsed: 0 };
    case "togglePause":
      return { ...state, paused: !state.paused };
    case "hold":
      return { ...state, holding: action.holding };
    case "loaded":
      return state.loading ? { ...state, loading: false } : state;
    case "waiting":
      return { ...state, loading: true };
  }
}
