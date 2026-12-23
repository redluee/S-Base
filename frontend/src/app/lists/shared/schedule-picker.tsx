"use client";

import { GROUP_SCHEDULES, type GroupSchedule } from "@backend/shared/lists";
import { t } from "@/lib/lang";
import { Chip } from "@/components/motion/chip";

interface Props {
  value: GroupSchedule;
  onChange: (value: GroupSchedule) => void;
  label?: string;
}

export function scheduleLabel(schedule: GroupSchedule): string {
  return t(`lists.schedule.${schedule}`);
}

export function SchedulePicker({ value, onChange, label = t("lists.schedule.label") }: Props) {
  return (
    <div role="group" aria-label={label} className="-mx-1 flex gap-1 overflow-x-auto px-1 py-1.5">
      {GROUP_SCHEDULES.map((schedule) => (
        <Chip key={schedule} active={value === schedule} onClick={() => onChange(schedule)}>
          {scheduleLabel(schedule)}
        </Chip>
      ))}
    </div>
  );
}
