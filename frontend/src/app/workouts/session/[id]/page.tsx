import { PageUser } from "@/components/page-user";
import { notFoundOn404, requireModuleUser, serverApi } from "@/lib/server-api";
import { WorkoutSessionLive } from "@/app/workouts/session/workout-session-live";
import { pageId } from "@/lib/page-id";

export default async function SessionPage({
  params,
  searchParams,
}: {
  params: Promise<{ id: string }>;
  searchParams: Promise<{ afronden?: string }>;
}) {
  const user = await requireModuleUser("workout");

  const { id } = await params;
  const { afronden } = await searchParams;

  if (id === "quick") {
    return (
      <div className="min-h-screen flex flex-col">
        <PageUser id={user.id} />
        <main id="main-content" className="flex-1 w-full max-w-2xl mx-auto px-4 sm:px-6 py-6">
          <WorkoutSessionLive />
        </main>
      </div>
    );
  }

  const session = await notFoundOn404(serverApi.workouts.sessions.get(pageId(id)));

  return (
    <div className="min-h-screen flex flex-col">
      <PageUser id={user.id} />
      <main id="main-content" className="flex-1 w-full max-w-2xl mx-auto px-4 sm:px-6 py-6">
        <WorkoutSessionLive key={session.sessionId} session={session} autoFinish={afronden === "1"} />
      </main>
    </div>
  );
}
