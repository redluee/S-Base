import { WorkoutPageHeader } from "@/app/workouts/page-header";
import { ExerciseList } from "@/app/workouts/(main)/exercises/exercise-list";
import { t } from "@/lib/lang";
import { serverApi } from "@/lib/server-api";

export default async function ExercisesPage({
  searchParams,
}: {
  searchParams: Promise<{ q?: string; category?: string; equipment?: string }>;
}) {
  const { q, category, equipment } = await searchParams;
  const exercises = await serverApi.workouts.exercises.list();

  return (
    <div className="max-w-4xl mx-auto px-4 sm:px-6 py-6">
        <div className="mb-6">
          <WorkoutPageHeader title={t("Exercises")} current="exercises" />
        </div>

        <ExerciseList
          exercises={exercises}
          initialQuery={q}
          initialCategory={category}
          initialEquipment={equipment}
        />
      </div>
  );
}
