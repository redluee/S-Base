import type { DashboardGlances } from "@backend/types/dashboard";
import { cookies } from "next/headers";
import { t } from "@/lib/lang";
import { requireUser, serverApi } from "@/lib/server-api";
import { HIDE_AMOUNTS_COOKIE } from "./amounts-cookie";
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

export default async function DashboardPage() {
  const user = await requireUser();
  const [glances, cookieStore] = await Promise.all([loadGlances(), cookies()]);
  const now = new Date();
  return (
    <DashboardClient
      user={user}
      initialGlances={glances}
      greeting={t(greetingKey(now), { name: displayName(user.username) })}
      date={longDate(now)}
      initialHideAmounts={cookieStore.get(HIDE_AMOUNTS_COOKIE)?.value === "1"}
    />
  );
}
