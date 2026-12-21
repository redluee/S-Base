"use client";

import { NotesProvider } from "../../client";
import { PersonView } from "../../person-view";

export function PersonClient({ id, userId }: { id: string; userId: number }) {
  return (
    <NotesProvider userId={userId}>
      <PersonView id={id} />
    </NotesProvider>
  );
}
