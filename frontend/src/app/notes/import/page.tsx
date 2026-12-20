import { requireModuleUser } from "@/lib/server-api";
import { NotesImportClient } from "./client";

export default async function NotesImportPage() {
  await requireModuleUser("notes");
  return <NotesImportClient />;
}
