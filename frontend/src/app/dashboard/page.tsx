import { type DashboardLayout, EMPTY_DASHBOARD_LAYOUT } from "@backend/shared/dashboard";
import type { DashboardGlances } from "@backend/types/dashboard";
import { t } from "@/lib/lang";
import { requireUser, serverApi } from "@/lib/server-api";
import { DashboardClient } from "./client";
import { displayName, greetingKey, longDate } from "./greeting";

/** The dashboard is the way into every module, so it must open even when its live data can not be read. */
async function loadGlances(): Promise<DashboardGlances> {
  try {
    return await serverApi.dashboard.glances();
  } catch (error) {
    console.error("[Dashboard] Could not load glances:", error);
    return {};
  }
}

async function loadLayout(): Promise<DashboardLayout> {
  try {
    return await serverApi.dashboard.layout();
  } catch (error) {
    console.error("[Dashboard] Could not load the layout:", error);
    return EMPTY_DASHBOARD_LAYOUT;
  }
}

export default async function DashboardPage() {
  const user = await requireUser();
  const [glances, layout] = await Promise.all([loadGlances(), loadLayout()]);
  const now = new Date();
  return (
    <DashboardClient
      user={user}
      initialGlances={glances}
      greeting={t(greetingKey(now), { name: displayName(user.username) })}
      date={longDate(now)}
      initialLayout={layout}
    />
  );
}
