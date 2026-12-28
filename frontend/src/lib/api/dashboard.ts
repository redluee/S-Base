import type { DashboardGlances } from "@backend/types/dashboard";
import { type Fetcher, request as clientRequest } from "./core";

export const createDashboardApi = (request: Fetcher) => ({
  glances: () => request<DashboardGlances>("/dashboard"),
});

export const dashboardApi = createDashboardApi(clientRequest);
