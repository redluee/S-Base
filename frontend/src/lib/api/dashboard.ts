import type { DashboardLayout } from "@backend/shared/dashboard";
import type { DashboardGlances, DashboardPulse } from "@backend/types/dashboard";
import { type Fetcher, request as clientRequest } from "./core";

export const createDashboardApi = (request: Fetcher) => ({
  glances: () => request<DashboardGlances>("/dashboard"),
  pulse: () => request<DashboardPulse>("/pulse/glance"),
  layout: () => request<DashboardLayout>("/dashboard/layout"),
  /** Outlives the page, so a change made just before leaving is not lost. */
  saveLayout: (layout: DashboardLayout) =>
    request<DashboardLayout>("/dashboard/layout", { method: "PUT", body: JSON.stringify(layout), keepalive: true }),
});

export const dashboardApi = createDashboardApi(clientRequest);
