import { requireModuleUser } from "@/lib/server-api";
import { TrashClient } from "./client";

export default async function NotesTrashPage() {
  const user = await requireModuleUser("notes");
  return <TrashClient userId={user.id} />;
}
