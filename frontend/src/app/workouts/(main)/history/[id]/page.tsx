import { notFoundOn404, serverApi } from "@/lib/server-api";

import { WorkoutHistoryDetail } from "@/app/workouts/(main)/history/workout-history-detail";
import { Suspense } from "react";
import { pageId } from "@/lib/page-id";

export default async function HistoryDetailPage({
  params,
}: {
  params: Promise<{ id: string }>;
}) {
  const { id } = await params;
  const session = await notFoundOn404(serverApi.workouts.sessions.get(pageId(id)));

  return (
    <div className="max-w-2xl mx-auto px-4 sm:px-6 py-6">
        <Suspense fallback={<div className="animate-pulse h-48 bg-card rounded-[1.75rem]" />}>
          <WorkoutHistoryDetail session={session} />
        </Suspense>
      </div>
  );
}
