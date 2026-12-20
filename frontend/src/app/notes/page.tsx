import { requireModuleUser } from "@/lib/server-api";
import { NotesClient } from "./client";

export default async function NotesPage() {
  const user = await requireModuleUser("notes");
  return <NotesClient userId={user.id} />;
}
