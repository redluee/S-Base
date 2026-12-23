"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { emptyUndo, expireUndo, popUndo, pushUndo, secondsLeft, type UndoState, undoVisible } from "./undo-stack";

const TICK_MS = 200;

export interface UndoStackApi<E> {
  visible: boolean;
  seconds: number;
  push: (entry: E) => void;
  pop: () => E | null;
}

export function useUndoStack<E>(keyOf: (entry: E) => string | number): UndoStackApi<E> {
  const [state, setState] = useState<UndoState<E>>(emptyUndo);
  const [now, setNow] = useState(0);
  const stateRef = useRef<UndoState<E>>(emptyUndo);
  const keyOfRef = useRef(keyOf);

  useEffect(() => {
    keyOfRef.current = keyOf;
  });

  const commit = useCallback((next: UndoState<E>, at: number) => {
    stateRef.current = next;
    setState(next);
    setNow(at);
  }, []);

  useEffect(() => {
    if (state.deadline === null) return;
    const id = window.setInterval(() => {
      const at = Date.now();
      commit(expireUndo(stateRef.current, at), at);
    }, TICK_MS);
    return () => window.clearInterval(id);
  }, [state.deadline, commit]);

  const push = useCallback(
    (entry: E) => {
      const at = Date.now();
      commit(pushUndo(stateRef.current, entry, at, keyOfRef.current), at);
    },
    [commit],
  );

  const pop = useCallback(() => {
    const at = Date.now();
    const { state: next, entry } = popUndo(stateRef.current, at);
    commit(next, at);
    return entry;
  }, [commit]);

  return { visible: undoVisible(state, now), seconds: secondsLeft(state, now), push, pop };
}
