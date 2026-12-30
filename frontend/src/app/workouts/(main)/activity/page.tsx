import { WorkoutPageHeader } from "@/app/workouts/page-header";
import { t } from "@/lib/lang";
import { serverApi } from "@/lib/server-api";
import { ActivityClient } from "./client";

export default async function WorkoutActivityPage() {
  const history = await serverApi.workouts.activity();
  return (
    <div className="max-w-4xl mx-auto px-4 sm:px-6 py-6 flex flex-col gap-6">
      <WorkoutPageHeader title={t("workout.activity.title")} current="activity" />
      <ActivityClient history={history} />
    </div>
  );
}
