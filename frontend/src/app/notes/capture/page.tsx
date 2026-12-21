import { requireModuleUser } from "@/lib/server-api";
import { shareToText, type ShareParams } from "../share-params";
import { CaptureClient } from "./client";

export default async function NotesCapturePage({ searchParams }: { searchParams: Promise<ShareParams> }) {
  const user = await requireModuleUser("notes");
  const params = await searchParams;
  return <CaptureClient userId={user.id} initialText={shareToText(params)} />;
}
