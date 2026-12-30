"use client";

import Link from "next/link";
import { t } from "@/lib/lang";
import { cn } from "@/lib/utils";
import { Activity, BicepsFlexed, Dumbbell, History, PersonStanding } from "lucide-react";

export type WorkoutPageKey = "workouts" | "body" | "exercises" | "history" | "activity";

export function WorkoutSubnav({ current }: { current: WorkoutPageKey }) {
  const items = [
    { key: "workouts" as const, href: "/workouts", label: t("Workouts"), icon: Dumbbell },
    { key: "body" as const, href: "/workouts/body", label: t("Body"), icon: PersonStanding },
    { key: "exercises" as const, href: "/workouts/exercises", label: t("Exercises"), icon: BicepsFlexed },
    { key: "history" as const, href: "/workouts/history", label: t("History"), icon: History },
    { key: "activity" as const, href: "/workouts/activity", label: t("workout.activity.title"), icon: Activity },
  ];

  return (
    <nav
      aria-label={t("Workouts")}
      className="grid grid-cols-5 rounded-full bg-card p-1 ring-1 ring-white/[0.06] sm:self-start md:self-auto"
    >
      {items.map((item) => {
        const Icon = item.icon;
        const isCurrent = item.key === current;
        return (
          <Link
            key={item.key}
            href={item.href}
            aria-label={item.label}
            title={item.label}
            aria-current={isCurrent ? "page" : undefined}
            className={cn(
              "flex h-12 items-center justify-center rounded-full transition-[background-color,color,scale] duration-150 ease-out outline-none active:scale-[0.97] focus-visible:ring-3 focus-visible:ring-ring/50 sm:h-11 sm:w-16",
              isCurrent ? "bg-white/10 text-foreground" : "text-muted-foreground hover:bg-white/[0.06] hover:text-foreground"
            )}
          >
            <Icon className={cn(item.key === "body" ? "size-6" : "size-5", "shrink-0", isCurrent && "text-brand")} aria-hidden="true" />
          </Link>
        );
      })}
    </nav>
  );
}
