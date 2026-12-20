import { requireModuleUser } from "@/lib/server-api";
import { NotesClient } from "./client";
import { isScreen } from "./screen-state";

export default async function NotesPage({ searchParams }: { searchParams: Promise<{ screen?: string }> }) {
  const user = await requireModuleUser("notes");
  const { screen } = await searchParams;
  return <NotesClient userId={user.id} initialScreen={isScreen(screen) ? screen : "timeline"} />;
}
