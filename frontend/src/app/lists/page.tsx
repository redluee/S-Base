import { requireModuleUser, serverApi } from "@/lib/server-api";
import { ListsClient } from "./client";

export default async function ListsPage() {
  const [user, snapshot] = await Promise.all([
    requireModuleUser("lists"),
    serverApi.lists.snapshot().catch(() => null),
  ]);
  return <ListsClient initial={snapshot} userId={user.id} />;
}
