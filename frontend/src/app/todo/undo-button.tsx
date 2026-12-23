"use client";

import { UndoButton as MotionUndoButton } from "@/components/motion/undo-button";
import { t } from "@/lib/lang";
import { useUndo } from "./completion/completion-provider";

export function UndoButton() {
  const { visible, seconds, run } = useUndo();
  return (
    <MotionUndoButton
      visible={visible}
      seconds={seconds}
      onUndo={run}
      label={t("todo.undo")}
      countdown={(left) => t("todo.undo.countdown", { seconds: String(left) })}
    />
  );
}
