"use client";

import { IconPicker as MotionIconPicker, PalettePicker as MotionPalettePicker } from "@/components/motion/palette-picker";
import type { TodoColor, TodoIcon } from "@backend/shared/todo";
import { t } from "@/lib/lang";

export function PalettePicker({ value, onChange }: { value: TodoColor; onChange: (color: TodoColor) => void }) {
  return (
    <MotionPalettePicker
      value={value}
      onChange={onChange}
      label={t("todo.manage.color")}
      colorLabel={(color) => t(`todo.color.${color}`)}
    />
  );
}

export function IconPicker({ value, color, onChange }: { value: TodoIcon; color: string; onChange: (icon: TodoIcon) => void }) {
  return (
    <MotionIconPicker
      value={value}
      color={color}
      onChange={onChange}
      label={t("todo.manage.icon")}
      iconLabel={(icon) => t(`todo.icon.${icon}`)}
    />
  );
}
