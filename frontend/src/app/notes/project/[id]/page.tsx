import { requireModuleUser } from "@/lib/server-api";
import { ProjectClient } from "./client";

export default async function NotesProjectPage({ params }: { params: Promise<{ id: string }> }) {
  await requireModuleUser("notes");
  const { id } = await params;
  return <ProjectClient id={id} />;
}
