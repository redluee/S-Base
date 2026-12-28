import { serverApi } from "@/lib/server-api";
import { WithoutPlaceClient } from "../without-client";

export default async function WithoutPlacePage() {
  const initial = await serverApi.photos.assets({ noPlace: true }).catch(() => undefined);
  return <WithoutPlaceClient initial={initial} />;
}
