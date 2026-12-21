import { requireModuleUser } from "@/lib/server-api";
import { ListClient } from "./client";

export default async function NotesListPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireModuleUser("notes");
  const { id } = await params;
  return <ListClient id={id} userId={user.id} />;
}
