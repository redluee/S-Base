"use client";

import { useEffect, useState } from "react";
import { Sparkles, Trophy } from "lucide-react";
import { api } from "@/lib/api";
import { t } from "@/lib/lang";
import type { PersonalRecord } from "@backend/types/shared";
import { formatPersonalRecord } from "@/app/workouts/session/personal-records";

export function SessionRecordsCard({ sessionId }: { sessionId: number }) {
  const [records, setRecords] = useState<PersonalRecord[]>([]);

  useEffect(() => {
    let cancelled = false;
    api.workouts.sessions
      .getPRs(sessionId)
      .then((prs) => {
        if (!cancelled) setRecords(prs);
      })
      .catch(() => {
        if (!cancelled) setRecords([]);
      });
    return () => {
      cancelled = true;
    };
  }, [sessionId]);

  if (records.length === 0) return null;

  return (
    <div className="bg-card ring-1 ring-white/[0.06] rounded-[1.75rem] p-4 mb-6">
      <h3 className="text-xs font-semibold text-brand uppercase tracking-wider flex items-center gap-1.5 mb-3">
        <Sparkles className="size-3.5" aria-hidden="true" />
        {t("Records set in this workout")}
      </h3>
      <ul className="flex flex-col gap-1.5">
        {records.map((pr, idx) => {
          const { label, value } = formatPersonalRecord(pr);
          return (
            <li
              key={idx}
              className="flex flex-wrap justify-between items-center gap-x-3 gap-y-0.5 px-3 py-2 rounded-lg bg-white/5 ring-1 ring-foreground/10 text-xs sm:text-sm text-foreground"
            >
              <span className="font-medium text-left min-w-0 break-words">{label}</span>
              <span className="font-semibold text-brand text-right tabular-nums inline-flex items-center gap-1.5">
                <Trophy className="size-3.5 shrink-0" aria-hidden="true" />
                {value}
              </span>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
