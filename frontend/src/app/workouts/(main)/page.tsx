import Link from "next/link";
import { Plus } from "lucide-react";
import { serverApi } from "@/lib/server-api";
import { t } from "@/lib/lang";
import { WorkoutPageHeader } from "@/app/workouts/page-header";
import { QuickStartLink } from "@/app/workouts/quick-start-link";
import { RunningWorkoutCard } from "@/app/workouts/running-workout-card";
import { WorkoutImportModal } from "@/app/workouts/templates/workout-import-modal";
import { WorkoutTemplateList } from "@/app/workouts/templates/workout-template-list";
import { LastWorkoutCard } from "@/app/workouts/last-workout-card";
import { TopRecords } from "@/app/workouts/top-records";

export default async function WorkoutsPage() {
  const [templates, stats, activeSessions, records] = await Promise.all([
    serverApi.workouts.templates.list(),
    serverApi.workouts.stats(),
    serverApi.workouts.sessions.list("active"),
    serverApi.workouts.records(),
  ]);

  const runningSessions = activeSessions ?? [];

  return (
    <div className="max-w-4xl mx-auto px-4 sm:px-6 py-6 flex flex-col gap-8">
      <WorkoutPageHeader title={t("Workouts")} current="workouts" />

      {runningSessions.length > 0 && (
        <div className="flex flex-col gap-3">
          {runningSessions.length > 1 && (
            <p className="text-sm text-muted-foreground">
              {t("You have {count} running workouts. Finish or cancel the ones you no longer need.", {
                count: String(runningSessions.length),
              })}
            </p>
          )}
          {runningSessions.map((session) => (
            <RunningWorkoutCard key={session.sessionId} session={session} />
          ))}
        </div>
      )}

      <QuickStartLink />

      <WorkoutTemplateList
        templates={templates}
        actions={
          <>
            <WorkoutImportModal />
            <Link
              href="/workouts/new"
              aria-label={t("New Template")}
              title={t("New Template")}
              className="max-sm:flex max-sm:size-11 size-12 inline-flex items-center justify-center rounded-full bg-white/[0.06] text-brand hover:bg-white/10 transition-colors outline-none focus-visible:ring-3 focus-visible:ring-ring/50"
            >
              <Plus className="size-5" />
            </Link>
          </>
        }
      />

      <LastWorkoutCard stats={stats} />

      <TopRecords records={records} />
    </div>
  );
}
