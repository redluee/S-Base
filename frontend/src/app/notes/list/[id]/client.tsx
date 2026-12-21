"use client";

import { NotesProvider } from "../../client";
import { ListView } from "../../list-view";

export function ListClient({ id, userId }: { id: string; userId: number }) {
  return (
    <NotesProvider userId={userId}>
      <ListView id={id} />
    </NotesProvider>
  );
}
