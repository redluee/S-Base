import type { Metadata } from "next";
import { NavHeader } from "@/components/nav-header";
import { PageUser } from "@/components/page-user";
import { t } from "@/lib/lang";
import { canOpen, MODULES } from "@/lib/modules";
import { requireUser } from "@/lib/server-api";
import { SettingsClient } from "./client";

export const metadata: Metadata = { title: `${t("appearance.settings")} · S-Base` };

export default async function SettingsPage() {
  const user = await requireUser();
  return (
    <div className="flex min-h-screen flex-col">
      <PageUser id={user.id} />
      <NavHeader user={user} />
      <main id="main-content" className="w-full flex-1">
        <SettingsClient modules={MODULES.filter((module) => canOpen(module, user.modules)).map((module) => module.id)} />
      </main>
    </div>
  );
}
