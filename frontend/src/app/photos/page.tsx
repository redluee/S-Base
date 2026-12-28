import { serverApi } from "@/lib/server-api";
import { PhotosClient } from "./client";
import { readPosition } from "./timeline/zoom";

export default async function PhotosPage({ searchParams }: { searchParams: Promise<{ zoom?: string; month?: string }> }) {
  const position = readPosition(await searchParams);
  // On failure the client loads the timeline itself and shows the translated error.
  const timeline = position.zoom === "moments" ? await serverApi.photos.timeline().catch(() => null) : null;
  return <PhotosClient initial={timeline} position={position} />;
}
