"use client";

import { NotesProvider } from "../../client";
import { TopicView } from "../../topic-view";

export function TopicClient({ id, userId }: { id: string; userId: number }) {
  return (
    <NotesProvider userId={userId}>
      <TopicView id={id} />
    </NotesProvider>
  );
}
