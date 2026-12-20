import { requireModuleUser } from "@/lib/server-api";
import { CaptureClient } from "./client";

export default async function NotesCapturePage() {
  const user = await requireModuleUser("notes");
  return <CaptureClient userId={user.id} />;
}
