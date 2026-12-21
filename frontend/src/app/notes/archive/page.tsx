import { requireModuleUser } from "@/lib/server-api";
import { ArchiveClient } from "./client";

export default async function NotesArchivePage() {
  const user = await requireModuleUser("notes");
  return <ArchiveClient userId={user.id} />;
}
