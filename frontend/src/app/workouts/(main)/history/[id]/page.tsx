import type { PersonalRecord } from "@backend/types/shared";
import { Suspense } from "react";
import { WorkoutHistoryDetail } from "@/app/workouts/(main)/history/workout-history-detail";
import { pageId } from "@/lib/page-id";
import { notFoundOn404, serverApi } from "@/lib/server-api";

/** Records are an extra; the workout opens without them. */
async function loadRecords(sessionId: number): Promise<PersonalRecord[]> {
  try {
    return await serverApi.workouts.sessions.getPRs(sessionId);
  } catch (error) {
    console.error("Could not load the records of a workout", error);
    return [];
  }
}

export default async function HistoryDetailPage({ params }: { params: Promise<{ id: string }> }) {
  const sessionId = pageId((await params).id);
  const [session, records] = await Promise.all([
    notFoundOn404(serverApi.workouts.sessions.get(sessionId)),
    loadRecords(sessionId),
  ]);

  return (
    <div className="mx-auto max-w-4xl px-4 py-6 sm:px-6">
      <Suspense fallback={<div className="h-48 animate-pulse rounded-[1.75rem] bg-card" />}>
        <WorkoutHistoryDetail session={session} records={session.completedAt ? records : []} />
      </Suspense>
    </div>
  );
}
