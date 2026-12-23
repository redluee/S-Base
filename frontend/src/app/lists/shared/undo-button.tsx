"use client";

import { UndoButton as MotionUndoButton } from "@/components/motion/undo-button";
import { t } from "@/lib/lang";
import { useLists } from "../lists-context";

export function UndoButton() {
  const { undo } = useLists();
  return (
    <MotionUndoButton
      visible={undo.visible}
      seconds={undo.seconds}
      onUndo={undo.run}
      label={t("lists.undo")}
      countdown={(left) => t("lists.undo.countdown", { seconds: String(left) })}
    />
  );
}
