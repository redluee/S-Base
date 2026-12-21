import { requireModuleUser } from "@/lib/server-api";
import { ProjectClient } from "./client";

export default async function NotesProjectPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireModuleUser("notes");
  const { id } = await params;
  return <ProjectClient id={id} userId={user.id} />;
}
