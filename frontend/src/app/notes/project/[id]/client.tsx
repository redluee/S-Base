"use client";

import { NotesProvider } from "../../client";
import { ProjectView } from "../../project-view";

export function ProjectClient({ id }: { id: string }) {
  return (
    <NotesProvider>
      <ProjectView id={id} />
    </NotesProvider>
  );
}
