import { PlaceClient } from "../place-client";

export default async function PlacePage({ params }: { params: Promise<{ id: string }> }) {
  const { id } = await params;
  return <PlaceClient key={id} id={id} />;
}
