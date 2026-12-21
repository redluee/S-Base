import { requireModuleUser } from "@/lib/server-api";
import { PageClient } from "./client";

export default async function NotesPageRoute({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireModuleUser("notes");
  const { id } = await params;
  return <PageClient id={id} userId={user.id} />;
}
