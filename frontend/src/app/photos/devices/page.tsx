import { serverApi } from "@/lib/server-api";
import { DevicesClient } from "./client";

export default async function DevicesPage() {
  const [devices, status] = await Promise.all([
    serverApi.photos.devices().catch(() => null),
    serverApi.photos.status().catch(() => null),
  ]);
  return <DevicesClient initialDevices={devices} initialStatus={status} />;
}
