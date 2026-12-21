import { requireModuleUser } from "@/lib/server-api";
import { MeetingClient } from "./client";

export default async function NotesMeetingPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireModuleUser("notes");
  const { id } = await params;
  return <MeetingClient id={id} userId={user.id} />;
}
