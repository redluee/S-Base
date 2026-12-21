"use client";

import { NotesProvider } from "../../client";
import { MeetingView } from "../../meeting-view";

export function MeetingClient({ id, userId }: { id: string; userId: number }) {
  return (
    <NotesProvider userId={userId}>
      <MeetingView id={id} />
    </NotesProvider>
  );
}
