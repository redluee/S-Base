"use client";

import { useState, type Dispatch, type SetStateAction } from "react";

/**
 * `useState` for data that comes from the server through props: when the page is refreshed, the new data
 * replaces the local copy, or is merged into it. For lists and details, not for form fields that hold unsaved input.
 */
export function useServerState<T>(
  data: T,
  merge?: (current: T, next: T) => T,
): [T, Dispatch<SetStateAction<T>>] {
  const [state, setState] = useState(data);
  const [source, setSource] = useState(data);
  if (!Object.is(source, data)) {
    setSource(data);
    setState(merge ? merge(state, data) : data);
  }
  return [state, setState];
}
