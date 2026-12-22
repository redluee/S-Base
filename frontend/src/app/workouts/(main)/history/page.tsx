import { serverApi } from "@/lib/server-api";

import Link from "next/link";
import { Button } from "@/components/ui/button";
import { WorkoutPageHeader } from "@/app/workouts/page-header";
import { QuickStartLink } from "@/app/workouts/quick-start-link";
import { t } from "@/lib/lang";
import { WorkoutSummaryCard } from "@/app/workouts/workout-summary-card";
import { historyDateLabel } from "@/app/workouts/workout-time";

export default async function WorkoutHistoryPage({
  searchParams,
}: {
  searchParams: Promise<{ q?: string }>;
}) {
  const { q } = await searchParams;
  const sessions = await serverApi.workouts.sessions.list("completed", q);

  return (
    <div className="max-w-4xl mx-auto px-4 sm:px-6 py-6">
        <div className="flex flex-col gap-6 mb-6">
          <WorkoutPageHeader title={t("History")} current="history" />
          <QuickStartLink compact />
        </div>

        {q && (
          <div className="flex items-center gap-2 mb-4 text-sm text-muted-foreground">
            <span>
              {t('Search results for "{q}"', { q })}
            </span>
            <Link
              href="/workouts/history"
              className="text-xs text-brand hover:text-brand-hover underline"
            >
              {t("Clear")}
            </Link>
          </div>
        )}

        {sessions.length === 0 ? (
          <div className="flex flex-col items-center justify-center py-16 sm:py-20 text-center bg-card rounded-[1.75rem] ring-1 ring-white/[0.06] p-6">
            <p className="text-sm text-muted-foreground mb-4">
              {q ? t('No sessions found for "{q}".', { q }) : t("No completed sessions yet.")}
            </p>
            {q && (
              <Button
                render={<Link href="/workouts/history" />}
                size="sm"
                variant="outline"
                className="cursor-pointer"
              >
                {t("Clear search")}
              </Button>
            )}
          </div>
        ) : (
          <div className="flex flex-col gap-3">
            {sessions.map((session) => (
              <WorkoutSummaryCard
                key={session.sessionId}
                session={session}
                dateLabel={historyDateLabel(session.startedAt)}
              />
            ))}
          </div>
        )}
      </div>
  );
}
