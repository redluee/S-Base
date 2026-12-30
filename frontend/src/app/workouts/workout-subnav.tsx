"use client";

import Link from "next/link";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Dumbbell, Scale, Calendar, ListChecks, ChartNoAxesColumn } from "lucide-react";

export type WorkoutPageKey = "workouts" | "body" | "exercises" | "history" | "activity";

export function WorkoutSubnav({ current }: { current: WorkoutPageKey }) {
  const items = [
    { key: "workouts" as const, href: "/workouts", label: t("Workouts"), icon: Dumbbell },
    { key: "body" as const, href: "/workouts/body", label: t("Body"), icon: Scale },
    { key: "exercises" as const, href: "/workouts/exercises", label: t("Exercises"), icon: ListChecks },
    { key: "history" as const, href: "/workouts/history", label: t("History"), icon: Calendar },
    { key: "activity" as const, href: "/workouts/activity", label: t("workout.activity.title"), icon: ChartNoAxesColumn },
  ];

  return (
    <nav
      aria-label={t("Workouts")}
      className="flex justify-between rounded-[1.75rem] bg-card p-1 ring-1 ring-white/[0.06] sm:flex sm:self-start md:self-auto"
    >
      {items.map((item) => {
        const Icon = item.icon;
        const isCurrent = item.key === current;
        return (
          <Link
            key={item.key}
            href={item.href}
            aria-current={isCurrent ? "page" : undefined}
            className={cn(
              "min-h-13 min-w-11 px-1 flex flex-col items-center justify-center gap-1 rounded-3xl text-[10px] tracking-tight min-[430px]:text-[11px] min-[430px]:tracking-normal transition-colors outline-none focus-visible:ring-3 focus-visible:ring-ring/50 sm:min-h-11 sm:flex-row sm:gap-1.5 sm:px-3 sm:text-sm",
              isCurrent ? "bg-white/10 text-foreground" : "text-muted-foreground hover:bg-white/[0.06] hover:text-foreground"
            )}
          >
            <Icon className={cn("size-4 shrink-0", isCurrent && "text-brand")} aria-hidden="true" />
            <span>{item.label}</span>
          </Link>
        );
      })}
    </nav>
  );
}
