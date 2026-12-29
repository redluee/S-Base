import { serverApi } from "@/lib/server-api";
import { PeopleClient } from "./client";

export default async function PeoplePage() {
  const [people, status] = await Promise.all([
    serverApi.photos.people().catch(() => null),
    serverApi.photos.status().catch(() => null),
  ]);
  return <PeopleClient initial={people} status={status} />;
}
