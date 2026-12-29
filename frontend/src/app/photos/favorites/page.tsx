import { serverApi } from "@/lib/server-api";
import { FavoritesClient } from "./client";

export default async function FavoritesPage() {
  const page = await serverApi.photos.assets({ favorite: true, limit: 200 }).catch(() => undefined);
  return <FavoritesClient initial={page} />;
}
