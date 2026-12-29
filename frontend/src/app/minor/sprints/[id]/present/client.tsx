"use client";

import { useRouter } from "next/navigation";
import type { MinorSprintFull, MinorStoryType } from "@/lib/api";
import { SprintPresentation, type StoryChanges } from "@/app/minor/presentation/sprint-presentation";
import { useServerState } from "@/lib/use-server-state";

interface SprintPresentClientProps {
  initialSprint: MinorSprintFull;
  initialStoryTypes: MinorStoryType[];
}

export function SprintPresentClient({ initialSprint, initialStoryTypes }: SprintPresentClientProps) {
  const router = useRouter();
  const [sprint, setSprint] = useServerState<MinorSprintFull>(initialSprint);
  const storyTypes = initialStoryTypes ?? [];

  function handleStoryChanged(storyId: number, changes: StoryChanges) {
    setSprint((prev) => ({
      ...prev,
      stories: prev.stories.map((s) => (s.id === storyId ? { ...s, ...changes(s) } : s)),
    }));
  }

  function handleClose() {
    router.push(`/minor/sprints/${sprint.id}`);
  }

  return (
    <SprintPresentation
      sprint={sprint}
      storyTypes={storyTypes}
      onClose={handleClose}
      onStoryChanged={handleStoryChanged}
    />
  );
}
