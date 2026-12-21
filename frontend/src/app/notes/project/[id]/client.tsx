"use client";

import { NotesProvider } from "../../client";
import { ProjectView } from "../../project-view";

export function ProjectClient({ id, userId }: { id: string; userId: number }) {
  return (
    <NotesProvider userId={userId}>
      <ProjectView id={id} />
    </NotesProvider>
  );
}
