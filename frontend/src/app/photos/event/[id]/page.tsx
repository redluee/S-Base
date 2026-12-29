import { notFoundOn404, serverApi } from "@/lib/server-api";
import { EventClient } from "./client";

export default async function EventPage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  const event = await notFoundOn404(serverApi.photos.event(id));
  return <EventClient key={id} initial={event} />;
}
