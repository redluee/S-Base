import { requireModuleUser } from "@/lib/server-api";
import { TopicClient } from "./client";

export default async function NotesTopicPage({ params }: { params: Promise<{ id: string }> }) {
  const user = await requireModuleUser("notes");
  const { id } = await params;
  return <TopicClient id={id} userId={user.id} />;
}
