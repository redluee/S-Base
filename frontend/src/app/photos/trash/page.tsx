import { serverApi } from "@/lib/server-api";
import { TrashClient } from "./client";

export default async function TrashPage() {
  const initial = await serverApi.photos.trash().catch(() => undefined);
  return <TrashClient initial={initial} />;
}
