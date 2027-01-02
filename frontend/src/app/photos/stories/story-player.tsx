"use client";

import { ChevronLeft, ChevronRight } from "lucide-react";
import { useRouter } from "next/navigation";
import { useCallback, useEffect, useReducer, useRef, useState } from "react";
import { createPortal } from "react-dom";
import { apiErrorMessage } from "@/lib/api/core";
import { photoFileUrl, photosApi } from "@/lib/api/photos";
import { useScrollLock } from "@/components/motion/scroll-lock";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { useCloseOnBack, useFocusTrap, useFullscreen, useKeyDown, useMounted } from "../shared/overlay-hooks";
import { showToast } from "../shared/toast";
import { StoryBottom, StoryTop } from "./story-chrome";
import { initialStory, isRunning, itemDuration, type Story, type StoryAction, type StoryState, storyReducer } from "./story-machine";
import { StoryMedia } from "./story-media";
import { useStoryGestures } from "./use-story-gestures";

export interface StoryPlayerProps {
  stories: Story[];
  initialIndex?: number;
  onClose: () => void;
  onFavorite?: (id: string, favorite: boolean) => void;
}

export function StoryPlayer(props: StoryPlayerProps) {
  const mounted = useMounted();
  const stories = props.stories.filter((story) => story.assets.length > 0);
  if (!mounted || stories.length === 0) return null;
  return createPortal(<Player {...props} stories={stories} />, document.body);
}

function Player({ stories, initialIndex = 0, onClose, onFavorite }: StoryPlayerProps) {
  const router = useRouter();
  const ref = useRef<HTMLDivElement>(null);
  const [state, dispatch] = useReducer(
    (current: StoryState, action: StoryAction) => storyReducer(stories, current, action),
    Math.min(initialIndex, stories.length - 1),
    initialStory,
  );
  const [muted, setMuted] = useState(true);
  const [favorites, setFavorites] = useState<Record<string, boolean>>({});
  const close = useCloseOnBack(true, onClose);
  useScrollLock(true);
  useFocusTrap(ref, true);
  useFullscreen(ref, close);

  const story = stories[state.story];
  const asset = story.assets[state.item];
  const favorite = favorites[asset.id] ?? asset.favorite;
  const running = isRunning(state);
  const onReady = useCallback(() => dispatch({ type: "loaded" }), []);
  const onWaiting = useCallback(() => dispatch({ type: "waiting" }), []);

  useEffect(() => {
    if (!running) return;
    let last = performance.now();
    let frame = requestAnimationFrame(function step(now) {
      dispatch({ type: "tick", ms: Math.min(100, Math.max(0, now - last)) });
      last = now;
      frame = requestAnimationFrame(step);
    });
    return () => cancelAnimationFrame(frame);
  }, [running]);

  const closeRef = useRef(close);
  useEffect(() => {
    closeRef.current = close;
  });
  useEffect(() => {
    if (state.done) closeRef.current();
  }, [state.done]);

  useEffect(() => {
    const upcoming = [...story.assets.slice(state.item + 1, state.item + 3), stories[state.story + 1]?.assets[0]];
    for (const item of upcoming) {
      if (item?.status === "ready") new window.Image().src = photoFileUrl(item.id, "screen");
    }
  }, [stories, story, state.story, state.item]);

  const gestures = useStoryGestures({
    onTap: (side) => dispatch({ type: side === "left" ? "previous" : "next" }),
    onHold: (holding) => dispatch({ type: "hold", holding }),
    onSwipe: (swipe) => (swipe === "close" ? close() : dispatch({ type: swipe === "next" ? "nextStory" : "previousStory" })),
  });

  useKeyDown((event) => {
    const button = (event.target as HTMLElement).closest("button,a");
    if (event.key === "Escape") close();
    else if (event.key === "ArrowLeft") dispatch({ type: "previous" });
    else if (event.key === "ArrowRight") dispatch({ type: "next" });
    else if (event.key === "ArrowUp") dispatch({ type: "previousStory" });
    else if (event.key === "ArrowDown") dispatch({ type: "nextStory" });
    else if (event.key === " " && !button) dispatch({ type: "togglePause" });
    else return;
    event.preventDefault();
  });

  const toggleFavorite = async () => {
    const id = asset.id;
    const value = !favorite;
    const apply = (next: boolean) => {
      setFavorites((current) => ({ ...current, [id]: next }));
      onFavorite?.(id, next);
    };
    apply(value);
    try {
      await photosApi.updateAsset(id, { favorite: value });
    } catch (error) {
      apply(!value);
      showToast(apiErrorMessage(error, "photos.actionFailed"));
    }
  };

  const chrome = cn("transition-opacity motion-reduce:transition-none", state.holding && "pointer-events-none opacity-0");
  return (
    <div
      ref={ref}
      role="dialog"
      aria-modal="true"
      aria-label={`${story.title}, ${story.subtitle}`}
      tabIndex={-1}
      data-theme="dark"
      className="fixed inset-0 z-[60] flex h-dvh w-full items-center justify-center gap-4 overflow-hidden bg-black text-white outline-none select-none"
    >
      <span
        aria-hidden="true"
        className="absolute inset-0 hidden scale-110 bg-cover bg-center opacity-30 blur-3xl md:block"
        style={{ backgroundImage: `url(${photoFileUrl(asset.id, "thumb")})` }}
      />
      <SideArrow label={t("photos.previous")} side="left" onClick={() => dispatch({ type: "previous" })} />
      <div
        key={story.id}
        className={cn(
          "relative h-full w-full touch-none overflow-hidden bg-black md:h-[calc(100dvh-2rem)] md:w-[min(75dvh,calc(100vw-10rem))] md:rounded-2xl",
          state.slide !== 0 && "animate-in fade-in duration-300 motion-reduce:animate-none",
          state.slide > 0 && "slide-in-from-right-1/3",
          state.slide < 0 && "slide-in-from-left-1/3",
        )}
      >
        <div
          {...gestures.handlers}
          onContextMenu={(event) => event.preventDefault()}
          className="absolute inset-0 [-webkit-touch-callout:none]"
          style={{ transform: `translate(${gestures.drag.x * 0.5}px, ${gestures.drag.y * 0.5}px)` }}
        >
          <StoryMedia key={asset.id} asset={asset} muted={muted} playing={running || (state.loading && !state.paused && !state.holding)} onReady={onReady} onWaiting={onWaiting} />
        </div>
        <div className={chrome}>
          <StoryTop
            title={story.title}
            subtitle={story.subtitle}
            count={story.assets.length}
            index={state.item}
            progress={Math.min(1, state.elapsed / itemDuration(asset))}
            paused={state.paused}
            muted={muted}
            hasSound={asset.kind === "video"}
            onPause={() => dispatch({ type: "togglePause" })}
            onMute={() => setMuted(!muted)}
            onClose={close}
          />
          <StoryBottom
            favorite={favorite}
            onFavorite={() => void toggleFavorite()}
            onView={story.href ? () => router.replace(story.href!) : undefined}
          />
        </div>
      </div>
      <SideArrow label={t("photos.next")} side="right" onClick={() => dispatch({ type: "next" })} />
    </div>
  );
}

function SideArrow({ side, label, onClick }: { side: "left" | "right"; label: string; onClick: () => void }) {
  const Icon = side === "left" ? ChevronLeft : ChevronRight;
  return (
    <button
      type="button"
      aria-label={label}
      onClick={onClick}
      className={cn(
        "relative hidden size-12 shrink-0 cursor-pointer place-items-center rounded-full bg-zinc-800/85 md:grid",
        side === "left" ? "order-first" : "order-last",
      )}
    >
      <Icon className="size-6" />
    </button>
  );
}
