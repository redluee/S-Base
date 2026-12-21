import { requireModuleUser } from "@/lib/server-api";
import { PersonClient } from "./client";

export default async function NotesPersonPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireModuleUser("notes");
  const { id } = await params;
  return <PersonClient id={id} userId={user.id} />;
}
