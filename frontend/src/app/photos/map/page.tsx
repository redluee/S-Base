import { serverApi } from "@/lib/server-api";
import { MapClient } from "./client";

export default async function MapPage() {
  const places = await serverApi.photos.places().catch(() => null);
  return <MapClient initial={places} />;
}
