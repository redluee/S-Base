import { WorkoutSubnav, type WorkoutPageKey } from "@/app/workouts/workout-subnav";

export function WorkoutPageHeader({ title, current }: { title: string; current: WorkoutPageKey }) {
  return (
    <div className="flex flex-col md:flex-row md:items-center justify-between gap-4 min-w-0">
      <h1 className="font-display text-3xl text-foreground">{title}</h1>
      <WorkoutSubnav current={current} />
    </div>
  );
}
