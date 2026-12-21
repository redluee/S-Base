"use client";

import { NotesProvider } from "../../client";
import { PageView } from "../../page-view";

export function PageClient({ id, userId }: { id: string; userId: number }) {
  return (
    <NotesProvider userId={userId}>
      <PageView id={id} />
    </NotesProvider>
  );
}
