import { requireModuleUser } from "@/lib/server-api";
import { CaptureClient } from "./client";

export default async function NotesCapturePage() {
  await requireModuleUser("notes");
  return <CaptureClient />;
}
